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

function Read-D3d12Qualification([string]$Root, [string]$Source) {
    $evidence = Join-Path $root 'build\verification\windows-d3d12'
    # Exact current positive test identities; a test task/report merely existing is not a pass.
    $expected = [ordered]@{
        'arc-d3d-common' = [ordered]@{
            'arc.d3d.D3dLibraryCacheTest' = @('oneSuccessfulLoadPerBackend','retriesFailedLoad',
                'concurrentLoadIsDeduplicated','retriesAfterRecursiveLoad')
        }
        'arc-d3d12' = [ordered]@{
            'arc.d3d12.RayFeatureBindingTest' = @('preservesZeroAndCapabilityBits','rejectsFailureAndNoOutput','rejectsInvalidExports')
            'arc.d3d12.BridgeLifecycleTest' = @('rejectsClosedAndForeignOwner')
        }
    }

    $qualified = [Collections.Generic.List[object]]::new()
    $loadedHash = $null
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
            }
        }
    }
    if ($qualified.Count -ne 8) { throw 'Incomplete D3D12 and common required test evidence.' }

    $dll = Join-Path $root 'backend/render/arc-d3d12/build/generated/native/windows-x64/arc-d3d12.dll'
    if (!(Test-Path -LiteralPath $dll -PathType Leaf) -or (Get-Item -LiteralPath $dll).Length -le 0) { throw 'Missing actual D3D12 DLL.' }
    $hash = Sha $dll
    if ($loadedHash -cne $hash) { throw 'The successfully tested packaged D3D12 resource differs from the actual generated DLL.' }

    $nativeFixture = Join-Path $root 'backend/render/arc-d3d12/build/native-tests/rayFeatureBridgeTest.exe'
    if (!(Test-Path -LiteralPath $nativeFixture -PathType Leaf) -or (Get-Item -LiteralPath $nativeFixture).Length -le 0) {
        throw 'Missing actual compiled ray feature native fixture.'
    }

    $formatPath = Join-Path $evidence 'dll-format.txt'
    $exportPath = Join-Path $evidence 'dll-exports.txt'
    $format = Get-Content -LiteralPath $formatPath -Raw
    if ($format -notmatch 'file format\s+pei-x86-64\b') { throw 'The D3D12 output is not Windows x64 PE.' }
    $dump = Get-Content -LiteralPath $exportPath -Raw
    if ($dump -notmatch '\[Ordinal/Name Pointer\] Table') { throw 'Missing actual PE export table in objdump evidence.' }
    $exports = @([regex]::Matches($dump, '(?m)^\s*\[\s*\d+\]\s+([A-Za-z_][A-Za-z0-9_@$?]*)\s*$') |
        ForEach-Object { $_.Groups[1].Value })
    if ($exports -cnotcontains 'arc_d3d12_ray_features_v1' -or $exports -ccontains 'Java_arc_d3d12_Native_rayFeatures') {
        throw 'The exact versioned FFM ray export or obsolete JNI exclusion is incorrect.'
    }
    $remainingJni = @('createDevice','close','begin','present','capture','clear','program','buffer','write','copy','ready','read',
        'readInto','texture','draw','kernel','dispatch','storageImage','acceleration','rayProgram','trace','release')
    foreach ($method in $remainingJni) {
        if ($exports -cnotcontains "Java_arc_d3d12_Native_$method") { throw "Missing unchanged D3D12 JNI export: $method" }
    }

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
            requiredFfmExport = 'arc_d3d12_ray_features_v1'
            oldRayJniAbsent = $true
            remainingJni = $remainingJni
        }
        nativeFixture = [ordered]@{
            path = [IO.Path]::GetRelativePath($root,$nativeFixture).Replace('\','/')
            bytes = (Get-Item -LiteralPath $nativeFixture).Length
            sha256 = Sha $nativeFixture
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
