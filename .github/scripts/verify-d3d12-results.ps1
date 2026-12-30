[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidatePattern('^[0-9a-f]{40}$')][string]$Source
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
function Sha([string]$Path) {
    (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash.ToLowerInvariant()
}

function Read-TestReport([string]$Path, [string]$Root) {
    $settings = [Xml.XmlReaderSettings]::new()
    $settings.DtdProcessing = [Xml.DtdProcessing]::Prohibit
    $settings.XmlResolver = $null
    $reader = [Xml.XmlReader]::Create($Path, $settings)
    try {
        $document = [Xml.XmlDocument]::new()
        $document.XmlResolver = $null
        $document.Load($reader)
        foreach ($case in $document.SelectNodes('//testcase')) {
            $class = $case.GetAttribute('classname')
            $suite = $case.ParentNode.GetAttribute('name')
            $name = $case.GetAttribute('name')
            $shortClass = ($class -split '\.')[-1]
            $desktop = $suite -ceq "$shortClass[desktop]" -and $name -cmatch '^[A-Za-z0-9_]+\(\)\[desktop\]$'
            if ($desktop) { $name = $name.Substring(0, $name.Length - '()[desktop]'.Length) }
            $output = @($case.SelectNodes('system-out') | ForEach-Object { $_.InnerText }) +
                @($case.ParentNode.SelectNodes('system-out') | ForEach-Object { $_.InnerText })
            [pscustomobject]@{
                class = $class
                name = $name
                desktop = $desktop
                denied = $case.SelectNodes('skipped|failure|error').Count -ne 0
                output = $output -join [Environment]::NewLine
                report = [IO.Path]::GetRelativePath($root, $Path).Replace('\','/')
            }
        }
    } finally { $reader.Dispose() }
}

function Read-PeTable([string]$Dump, [string]$Title, [string]$Columns, [string]$Row, [int]$Count) {
    $escaped = [regex]::Escape($Title)
    $headers = [regex]::Matches($Dump, "(?m)^$escaped(?:[ \t].*)?\r?$")
    if ($headers.Count -ne 1) { throw "Missing or duplicate actual PE table: $Title" }
    $header = $headers[0]
    $base = [regex]::Match($header.Value, "^$escaped -- Ordinal Base ([0-9]{1,5})\r?$")
    if (!$base.Success) { throw "Unexpected actual PE table header: $Title" }
    $ordinalBase = [int]$base.Groups[1].Value
    if ($ordinalBase -lt 1 -or $ordinalBase + $Count -gt 65536) { throw 'Invalid PE ordinal base.' }
    $lines = $Dump.Substring($header.Index) -split '\r?\n'
    if ($lines.Count -lt 3 -or $lines[1] -cnotmatch $Columns) { throw "Unexpected actual PE table columns: $Title" }
    $entries = [Collections.Generic.List[object]]::new()
    $indices = [Collections.Generic.HashSet[int]]::new()
    for ($i = 2; $i -lt $lines.Count -and ![string]::IsNullOrWhiteSpace($lines[$i]); $i++) {
        $match = [regex]::Match($lines[$i], $Row)
        if (!$match.Success -or $entries.Count -ge $Count) { throw "Malformed or excessive actual PE row: $Title" }
        $index = [int]$match.Groups[1].Value
        $ordinal = [int]$match.Groups[2].Value
        if ($index -ge $Count -or $ordinal -ne ($index + $ordinalBase) -or !$indices.Add($index)) {
            throw "Invalid or duplicate PE ordinal: $Title"
        }
        $entries.Add($match)
    }
    if ($entries.Count -ne $Count -or $i -ge $lines.Count) { throw "Incomplete actual PE table: $Title" }
    return [pscustomobject]@{ ordinalBase = $ordinalBase; entries = $entries.ToArray() }
}

function Read-NamedPeExports([string]$Dump) {
    $numbers = [regex]::Matches($Dump, '(?m)^Number in:[ \t]*\r?\n[ \t]+Export Address Table[ \t]+([0-9a-fA-F]{8})[ \t]*\r?\n[ \t]+\[Name Pointer/Ordinal\] Table[ \t]+([0-9a-fA-F]{8})[ \t]*\r?$')
    if ($numbers.Count -ne 1) { throw 'Missing or duplicate actual PE export table counts.' }
    $addresses = [Convert]::ToUInt32($numbers[0].Groups[1].Value,16)
    $names = [Convert]::ToUInt32($numbers[0].Groups[2].Value,16)
    if ($addresses -ne $names -or $names -lt 1 -or $names -gt 4096) { throw 'Invalid actual PE export table counts.' }

    # The reviewed UCRT64 objdump names both the ordinal index and its adjusted base, followed by the RVA or hint.
    # Parse only the two actual table bodies; unrelated addresses, symbols or text elsewhere cannot stand in for exports.
    $prefix = '^[ \t]*\[[ \t]*([0-9]{1,5})\][ \t]+\+base\[[ \t]*([0-9]{1,5})\][ \t]+'
    $addressTable = Read-PeTable $Dump 'Export Address Table' '^[ \t]*Ordinal[ \t]+Address[ \t]+Type[ \t]*$' ($prefix + '([0-9a-fA-F]{8})[ \t]+Export RVA[ \t]*$') $addresses
    $nameTable = Read-PeTable $Dump '[Ordinal/Name Pointer] Table' '^[ \t]*Ordinal[ \t]+Hint[ \t]+Name[ \t]*$' ($prefix + '([0-9a-fA-F]{4})[ \t]+([A-Za-z_][A-Za-z0-9_@$?]*)[ \t]*$') $names
    if ($addressTable.ordinalBase -ne $nameTable.ordinalBase) { throw 'Inconsistent actual PE ordinal bases.' }
    foreach ($entry in $addressTable.entries) {
        if ([Convert]::ToUInt32($entry.Groups[3].Value,16) -eq 0) { throw 'Null actual PE export RVA.' }
    }
    $exports = [Collections.Generic.List[string]]::new()
    $seen = [Collections.Generic.HashSet[string]]::new([StringComparer]::Ordinal)
    $hints = [Collections.Generic.HashSet[int]]::new()
    foreach ($entry in $nameTable.entries) {
        $hint = [Convert]::ToInt32($entry.Groups[3].Value,16)
        $name = $entry.Groups[4].Value
        if ($hint -ge $names -or !$hints.Add($hint) -or !$seen.Add($name)) { throw 'Invalid or duplicate actual PE export name or hint.' }
        $exports.Add($name)
    }
    return $exports.ToArray()
}

function Read-D3d12Qualification([string]$Root, [string]$Source) {
    $evidence = Join-Path $root 'build\verification\windows-d3d12'
    # Exact current positive test identities; a test task/report merely existing is not a pass.
    $expected = [ordered]@{
        'arc-d3d-common' = [ordered]@{
            'arc.d3d.D3dLibraryCacheTest' = @('oneSuccessfulLoadPerBackend','retriesFailedLoad',
                'concurrentLoadIsDeduplicated','retriesAfterRecursiveLoad')
            'arc.d3d.D3dRenderOwnershipTest' = @('rejectsVirtualInitAndRetries',
                'rejectsVirtualContext')
            'arc.d3d.D3dCloseOwnershipTest' = @('rejectsForeignCloseAndRetries','preservesOwnerAfterFailedOpen')
        }
        'arc-d3d12' = [ordered]@{
            'arc.d3d12.RayFeatureBindingTest' = @('preservesZeroAndCapabilityBits','rejectsFailureAndNoOutput','rejectsInvalidExports')
            'arc.d3d12.ReadyDriverTest' = @('initializesDefaultDriver','initializesOptInDriver','initializesUploadDriver','initializesBothDrivers')
            'arc.d3d12.ReadyBindingTest' = @('selectsReadyRoute','checksReadyStatusAndOutput','rejectsInvalidReadyExports','actualReadyNoOwner')
            'arc.d3d12.UploadBindingTest' = @('borrowsExactDirectCapacity','rejectsBeforeNativeAccess','propagatesUploadStatus',
                'rejectsInvalidUploadExports','actualUploadNoOwner')
            'arc.d3d12.BridgeLifecycleTest' = @('rejectsClosedAndForeignOwner')
        }
    }

    $qualified = [Collections.Generic.List[object]]::new()
    $loadedHash = $null
    $uploadHash = $null
    foreach ($module in $expected.Keys) {
        $directory = Join-Path $root "backend/render/$module/build/test-results/desktopTest"
        if (!(Test-Path -LiteralPath $directory -PathType Container)) { throw "Missing actual test results: $module" }
        $reports = @(Get-ChildItem -LiteralPath $directory -Filter 'TEST-*.xml' -File -Recurse)
        if (!$reports.Count) { throw "No actual test XML reports: $module" }
        $cases = @(foreach ($report in $reports) { Read-TestReport $report.FullName $root })
        foreach ($class in $expected[$module].Keys) {
            foreach ($method in $expected[$module][$class]) {
                $rows = @($cases | Where-Object { $_.class -ceq $class -and $_.name -ceq $method })
                if ($rows.Count -ne 1 -or !$rows[0].desktop -or $rows[0].denied) { throw "Missing, duplicated, skipped or failed actual test: $class.$method" }
                $row = $rows[0]
                $qualified.Add([ordered]@{ class = $class; method = $method; report = $row.report; sha256 = Sha (Join-Path $root $row.report) })
                if ($class -ceq 'arc.d3d12.BridgeLifecycleTest') {
                    $markers = [regex]::Matches($row.output, '(?m)^D3D12_PANAMA_LOADED_RESOURCE_SHA256=([a-f0-9]{64})\r?$')
                    if ($markers.Count -ne 1) { throw 'The Windows loaded-library test did not report completed native owner controls.' }
                    $loadedHash = $markers[0].Groups[1].Value
                }
                if ($class -ceq 'arc.d3d12.UploadBindingTest' -and $method -ceq 'actualUploadNoOwner') {
                    $markers = [regex]::Matches($row.output, '(?m)^D3D12_PANAMA_UPLOAD_LOADED_RESOURCE_SHA256=([a-f0-9]{64})\r?$')
                    if ($markers.Count -ne 1) { throw 'The Windows loaded upload test did not report completed native upload controls.' }
                    $uploadHash = $markers[0].Groups[1].Value
                }
            }
        }
    }
    if ($qualified.Count -ne 25) { throw 'Incomplete D3D12 and common required test evidence.' }

    $dll = Join-Path $root 'backend/render/arc-d3d12/build/generated/native/windows-x64/arc-d3d12.dll'
    if (!(Test-Path -LiteralPath $dll -PathType Leaf) -or (Get-Item -LiteralPath $dll).Length -le 0) { throw 'Missing actual D3D12 DLL.' }
    $hash = Sha $dll
    if ($loadedHash -cne $hash) { throw 'The successfully tested packaged D3D12 resource differs from the actual generated DLL.' }
    if ($uploadHash -cne $hash) { throw 'The successfully tested D3D12 upload resource differs from the actual generated DLL.' }

    $nativeFixture = Join-Path $root 'backend/render/arc-d3d12/build/native-tests/rayFeatureBridgeTest.exe'
    if (!(Test-Path -LiteralPath $nativeFixture -PathType Leaf) -or (Get-Item -LiteralPath $nativeFixture).Length -le 0) {
        throw 'Missing actual compiled ray feature native fixture.'
    }

    $readyFixture = Join-Path $root 'backend/render/arc-d3d12/build/native-tests/readyBridgeTest.exe'
    if (!(Test-Path -LiteralPath $readyFixture -PathType Leaf) -or (Get-Item -LiteralPath $readyFixture).Length -le 0) {
        throw 'Missing actual compiled readiness native fixture.'
    }

    $uploadFixture = Join-Path $root 'backend/render/arc-d3d12/build/native-tests/uploadBridgeTest.exe'
    if (!(Test-Path -LiteralPath $uploadFixture -PathType Leaf) -or (Get-Item -LiteralPath $uploadFixture).Length -le 0) {
        throw 'Missing actual compiled upload native fixture.'
    }

    $formatPath = Join-Path $evidence 'dll-format.txt'
    $exportPath = Join-Path $evidence 'dll-exports.txt'
    $format = Get-Content -LiteralPath $formatPath -Raw
    if ($format -notmatch 'file format\s+pei-x86-64\b') { throw 'The D3D12 output is not Windows x64 PE.' }
    $dump = Get-Content -LiteralPath $exportPath -Raw
    $exports = @(Read-NamedPeExports $dump)
    if ($exports -cnotcontains 'arc_d3d12_ray_features_v1' -or $exports -ccontains 'Java_arc_d3d12_Native_rayFeatures') {
        throw 'The exact versioned FFM ray export or obsolete JNI exclusion is incorrect.'
    }
    if ($exports -cnotcontains 'arc_d3d12_ready_v1') { throw 'Missing versioned D3D12 readiness export.' }
    if ($exports -cnotcontains 'arc_d3d12_write_v1') { throw 'Missing versioned D3D12 upload export.' }
    $remainingJni = @('createDevice','close','begin','present','capture','clear','program','buffer','write','copy','ready','read',
        'readInto','texture','draw','kernel','dispatch','storageImage','acceleration','rayProgram','trace','release')
    foreach ($method in $remainingJni) {
        if ($exports -cnotcontains "Java_arc_d3d12_Native_$method") { throw "Missing unchanged D3D12 JNI export: $method" }
    }
    if ($exports.Count -ne ($remainingJni.Count + 3)) { throw 'Unexpected additional D3D12 PE export.' }

    $files = [ordered]@{}
    foreach ($name in @('jdk21.txt','jdk25.txt','compiler.txt','dll-format.txt','dll-exports.txt')) {
        $path = Join-Path $evidence $name
        if (!(Test-Path -LiteralPath $path -PathType Leaf) -or (Get-Item -LiteralPath $path).Length -le 0) { throw "Missing evidence $name" }
        $files[$name] = Sha $path
    }
    $receipt = [ordered]@{
        source = $Source
        scope = 'Windows x64 actual D3D12 no-GPU JVM/native verification; real hardware witness not run'
        hardwareWitness = $false
        requiredTests = $qualified.ToArray()
        dll = [ordered]@{
            path = [IO.Path]::GetRelativePath($root,$dll).Replace('\','/')
            bytes = (Get-Item -LiteralPath $dll).Length
            sha256 = $hash
            loadedResourceSha256 = $loadedHash
            uploadLoadedResourceSha256 = $uploadHash
            requiredFfmExport = 'arc_d3d12_ray_features_v1'
            requiredReadyExport = 'arc_d3d12_ready_v1'
            requiredUploadExport = 'arc_d3d12_write_v1'
            oldRayJniAbsent = $true
            remainingJni = $remainingJni
        }
        nativeFixture = [ordered]@{
            path = [IO.Path]::GetRelativePath($root,$nativeFixture).Replace('\','/')
            bytes = (Get-Item -LiteralPath $nativeFixture).Length
            sha256 = Sha $nativeFixture
        }
        readyFixture = [ordered]@{
            path = [IO.Path]::GetRelativePath($root,$readyFixture).Replace('\','/')
            bytes = (Get-Item -LiteralPath $readyFixture).Length
            sha256 = Sha $readyFixture
        }
        uploadFixture = [ordered]@{
            path = [IO.Path]::GetRelativePath($root,$uploadFixture).Replace('\','/')
            bytes = (Get-Item -LiteralPath $uploadFixture).Length
            sha256 = Sha $uploadFixture
        }
        files = $files
    }
    return $receipt
}

# Dot-sourcing exposes the read-only verifier for disposable synthetic controls, without writing a receipt.
if ($MyInvocation.InvocationName -eq '.') { return }
$root = [IO.Path]::GetFullPath((Split-Path -Parent (Split-Path -Parent $PSScriptRoot)))
$actual = (git -C $root rev-parse HEAD).Trim()
if ($LASTEXITCODE -ne 0 -or $actual -cne $Source) { throw 'D3D12 qualification source differs from the checked commit.' }
$receipt = Read-D3d12Qualification $root $Source
$receiptPath = Join-Path $root 'build/verification/windows-d3d12/qualification.json'
if (Test-Path -LiteralPath $receiptPath) { throw 'Refusing to overwrite an existing D3D12 receipt.' }
$receipt | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath $receiptPath -Encoding utf8
Write-Host "Required actual tests: $($receipt.requiredTests.Count); D3D12 PE/resource SHA-256: $($receipt.dll.sha256); hardware witness not run."
