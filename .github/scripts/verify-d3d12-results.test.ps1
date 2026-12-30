[CmdletBinding()]
param([Parameter(Mandatory)][string]$ScratchRoot)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$source = '0' * 40
. (Join-Path $PSScriptRoot 'verify-d3d12-results.ps1') -Source $source
$base = [IO.Path]::GetFullPath($ScratchRoot)
if (!(Test-Path -LiteralPath $base -PathType Container)) { throw 'Synthetic scratch base must exist.' }
$fixture = Join-Path $base ("arc-d3d12-receipt-synthetic-" + [Guid]::NewGuid().ToString('N'))
[IO.Directory]::CreateDirectory($fixture) | Out-Null
$common = 'backend/render/arc-d3d-common/build/test-results/desktopTest/TEST-arc.d3d.D3dLibraryCacheTest.xml'
$ownership = 'backend/render/arc-d3d-common/build/test-results/desktopTest/TEST-arc.d3d.D3dRenderOwnershipTest.xml'
$closeOwnership = 'backend/render/arc-d3d-common/build/test-results/desktopTest/TEST-arc.d3d.D3dCloseOwnershipTest.xml'
$ffm = 'backend/render/arc-d3d12/build/test-results/desktopTest/TEST-arc.d3d12.RayFeatureBindingTest.xml'
$driver = 'backend/render/arc-d3d12/build/test-results/desktopTest/TEST-arc.d3d12.ReadyDriverTest.xml'
$ready = 'backend/render/arc-d3d12/build/test-results/desktopTest/TEST-arc.d3d12.ReadyBindingTest.xml'
$readyFixture = 'backend/render/arc-d3d12/build/native-tests/readyBridgeTest.exe'
$upload = 'backend/render/arc-d3d12/build/test-results/desktopTest/TEST-arc.d3d12.UploadBindingTest.xml'
$uploadFixture = 'backend/render/arc-d3d12/build/native-tests/uploadBridgeTest.exe'
$owner = 'backend/render/arc-d3d12/build/test-results/desktopTest/TEST-arc.d3d12.BridgeLifecycleTest.xml'
$dll = 'backend/render/arc-d3d12/build/generated/native/windows-x64/arc-d3d12.dll'
$nativeFixture = 'backend/render/arc-d3d12/build/native-tests/rayFeatureBridgeTest.exe'
$reports = 'build/verification/windows-d3d12'

function Write-FixtureText([string]$Relative, [string]$Text) {
    $path = [IO.Path]::GetFullPath((Join-Path $fixture $Relative))
    if (!$path.StartsWith($fixture + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) {
        throw 'Synthetic fixture escaped its designated directory.'
    }
    [IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($path)) | Out-Null
    [IO.File]::WriteAllText($path, $Text, [Text.UTF8Encoding]::new($false))
}

function Suite([string]$Class, [string[]]$Names, [string]$Output = '') {
    $shortClass = ($Class -split '\.')[-1]
    $rows = @($Names | ForEach-Object { '<testcase classname="' + $Class + '" name="' + $_ + '()[desktop]"/>' })
    '<testsuite name="' + $shortClass + '[desktop]">' + ($rows -join [Environment]::NewLine) + '<system-out>' + $Output + '</system-out></testsuite>'
}

function Write-PositiveFixture {
    Write-FixtureText $common (Suite 'arc.d3d.D3dLibraryCacheTest' @('oneSuccessfulLoadPerBackend','retriesFailedLoad',
        'concurrentLoadIsDeduplicated','retriesAfterRecursiveLoad'))
    Write-FixtureText $ownership (Suite 'arc.d3d.D3dRenderOwnershipTest' @('rejectsVirtualInitAndRetries',
        'rejectsVirtualContext'))
    Write-FixtureText $closeOwnership (Suite 'arc.d3d.D3dCloseOwnershipTest' @('rejectsForeignCloseAndRetries','preservesOwnerAfterFailedOpen'))
    Write-FixtureText $ffm (Suite 'arc.d3d12.RayFeatureBindingTest' @('preservesZeroAndCapabilityBits','rejectsFailureAndNoOutput',
        'rejectsInvalidExports'))
    Write-FixtureText $driver (Suite 'arc.d3d12.ReadyDriverTest' @('initializesDefaultDriver','initializesOptInDriver','initializesUploadDriver','initializesBothDrivers'))
    Write-FixtureText $ready (Suite 'arc.d3d12.ReadyBindingTest' @('selectsReadyRoute','checksReadyStatusAndOutput','rejectsInvalidReadyExports','actualReadyNoOwner'))
    Write-FixtureText $readyFixture 'synthetic-only readiness fixture'
    # Synthetic bytes and synthetic objdump text exercise only the acceptance logic; no actual native proof is created.
    Write-FixtureText $dll 'synthetic-only, not a PE DLL'
    Write-FixtureText $nativeFixture 'synthetic-only, not a native executable'
    $hash = Sha (Join-Path $fixture $dll)
    Write-FixtureText $owner (Suite 'arc.d3d12.BridgeLifecycleTest' @('rejectsClosedAndForeignOwner') ("D3D12_PANAMA_LOADED_RESOURCE_SHA256=" + $hash))
    Write-FixtureText $upload (Suite 'arc.d3d12.UploadBindingTest' @('borrowsExactDirectCapacity','rejectsBeforeNativeAccess',
        'propagatesUploadStatus','rejectsInvalidUploadExports','actualUploadNoOwner') ("D3D12_PANAMA_UPLOAD_LOADED_RESOURCE_SHA256=" + $hash))
    Write-FixtureText $uploadFixture 'synthetic-only upload fixture'

    Write-FixtureText "$reports/dll-format.txt" 'fixture.dll: file format pei-x86-64'
    $names = @('createDevice','close','begin','present','capture','clear','program','buffer','write','copy','ready','read',
        'readInto','texture','draw','kernel','dispatch','storageImage','acceleration','rayProgram','trace','release') |
        ForEach-Object { "Java_arc_d3d12_Native_$_" }
    $names = @($names) + @('arc_d3d12_ray_features_v1','arc_d3d12_ready_v1','arc_d3d12_write_v1')
    $count = $names.Count.ToString('x8')
    $addressRows = @(0..($names.Count - 1) | ForEach-Object {
        "    [$_] +base[$($_ + 1)] $((0x1000 + $_ * 16).ToString('x8')) Export RVA"
    })
    $nameRows = @(0..($names.Count - 1) | ForEach-Object {
        "    [$_] +base[$($_ + 1)] $($_.ToString('x4')) $($names[$_])"
    })
    $exports = @('Number in:', "    Export Address Table $count", "    [Name Pointer/Ordinal] Table $count", '',
        'Export Address Table -- Ordinal Base 1', '    Ordinal Address Type') + $addressRows + @('',
        '[Ordinal/Name Pointer] Table -- Ordinal Base 1', '    Ordinal Hint Name') + $nameRows + @('',
        'The Function Table (interpreted .pdata section contents)')
    Write-FixtureText "$reports/dll-exports.txt" ($exports -join [Environment]::NewLine)
    foreach ($name in @('jdk21.txt','jdk25.txt','compiler.txt')) { Write-FixtureText "$reports/$name" 'synthetic toolchain marker' }
}

function Mutate([string]$Relative, [string]$Old, [string]$New) {
    $prior = [IO.File]::ReadAllText((Join-Path $fixture $Relative))
    if (!$prior.Contains($Old)) { throw 'Synthetic mutation target is absent.' }
    Write-FixtureText $Relative ($prior.Replace($Old,$New))
}

function Reject([string]$Label, [string]$Reason, [scriptblock]$Mutation) {
    Write-PositiveFixture
    & $Mutation
    $denied = $false
    try { Read-D3d12Qualification $fixture $source | Out-Null }
    catch {
        if (!$_.Exception.Message.Contains($Reason)) { throw "Wrong rejection for $Label : $($_.Exception.Message)" }
        $denied = $true
    }
    if (!$denied) { throw "False acceptance: $Label" }
}

Write-PositiveFixture
$accepted = Read-D3d12Qualification $fixture $source
if ($accepted.requiredTests.Count -ne 25 -or $accepted.dll.sha256 -cne $accepted.dll.loadedResourceSha256 -or $accepted.hardwareWitness) {
    throw 'The complete synthetic fixture was not accepted correctly.'
}
if ($accepted.dll.requiredReadyExport -cne 'arc_d3d12_ready_v1' -or $accepted.dll.remainingJni -cnotcontains 'ready' -or
    $accepted.readyFixture.sha256 -cne (Sha (Join-Path $fixture $readyFixture))) {
    throw 'Missing readiness receipt evidence.'
}
if ($accepted.dll.requiredUploadExport -cne 'arc_d3d12_write_v1' -or $accepted.dll.remainingJni -cnotcontains 'write' -or
    $accepted.dll.uploadLoadedResourceSha256 -cne $accepted.dll.sha256 -or
    $accepted.uploadFixture.sha256 -cne (Sha (Join-Path $fixture $uploadFixture))) {
    throw 'Missing upload receipt evidence.'
}
Reject 'missing application platform-owner test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $ownership 'rejectsVirtualInitAndRetries()[desktop]' 'unrelated()[desktop]'
}
Reject 'missing context platform-owner test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $ownership 'rejectsVirtualContext()[desktop]' 'unrelated()[desktop]'
}
Reject 'missing application close-owner test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $closeOwnership 'rejectsForeignCloseAndRetries()[desktop]' 'unrelated()[desktop]'
}
Reject 'missing recreate close-owner test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $closeOwnership 'preservesOwnerAfterFailedOpen()[desktop]' 'unrelated()[desktop]'
}
Reject 'missing default driver test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $driver 'initializesDefaultDriver()[desktop]' 'unrelated()[desktop]'
}
Reject 'missing opt-in driver test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $driver 'initializesOptInDriver()[desktop]' 'unrelated()[desktop]'
}
Reject 'missing upload driver test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $driver 'initializesUploadDriver()[desktop]' 'unrelated()[desktop]'
}
Reject 'missing combined driver test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $driver 'initializesBothDrivers()[desktop]' 'unrelated()[desktop]'
}
Reject 'missing upload capacity test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $upload 'borrowsExactDirectCapacity()[desktop]' 'unrelated()[desktop]'
}
Reject 'missing upload validation test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $upload 'rejectsBeforeNativeAccess()[desktop]' 'unrelated()[desktop]'
}
Reject 'missing upload status test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $upload 'propagatesUploadStatus()[desktop]' 'unrelated()[desktop]'
}
Reject 'missing upload export test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $upload 'rejectsInvalidUploadExports()[desktop]' 'unrelated()[desktop]'
}
Reject 'missing actual loaded upload test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $upload 'actualUploadNoOwner()[desktop]' 'unrelated()[desktop]'
}
Reject 'missing upload resource marker' 'did not report completed native upload controls' {
    Mutate $upload 'D3D12_PANAMA_UPLOAD_LOADED_RESOURCE_SHA256=' 'SYNTHETIC_IGNORED='
}
Reject 'different upload resource marker' 'upload resource differs from the actual generated DLL' {
    Mutate $upload (Sha (Join-Path $fixture $dll)) ('f' * 64)
}
Reject 'missing upload fixture' 'Missing actual compiled upload native fixture' {
    Write-FixtureText $uploadFixture ''
}
Reject 'missing JNI upload' 'Missing unchanged D3D12 JNI export: write' {
    Mutate "$reports/dll-exports.txt" 'Java_arc_d3d12_Native_write' 'Java_arc_d3d12_Native_writeOld'
}
Reject 'wrong upload ABI' 'Missing versioned D3D12 upload export' {
    Mutate "$reports/dll-exports.txt" 'arc_d3d12_write_v1' 'arc_d3d12_write_v2'
}
Reject 'missing readiness test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $ready 'checksReadyStatusAndOutput()[desktop]' 'unrelated()[desktop]'
}
Reject 'skipped readiness test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $ready 'name="selectsReadyRoute()[desktop]"/>' 'name="selectsReadyRoute()[desktop]"><skipped/></testcase>'
}
Reject 'missing invalid readiness export test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $ready 'rejectsInvalidReadyExports()[desktop]' 'unrelated()[desktop]'
}
Reject 'missing actual readiness test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $ready 'actualReadyNoOwner()[desktop]' 'unrelated()[desktop]'
}
Reject 'missing readiness fixture' 'Missing actual compiled readiness native fixture' {
    Write-FixtureText $readyFixture ''
}
Reject 'missing JNI ready' 'Missing unchanged D3D12 JNI export: ready' {
    Mutate "$reports/dll-exports.txt" 'Java_arc_d3d12_Native_ready' 'Java_arc_d3d12_Native_readyOld'
}
Reject 'wrong readiness ABI' 'Missing versioned D3D12 readiness export' {
    Mutate "$reports/dll-exports.txt" 'arc_d3d12_ready_v1' 'arc_d3d12_ready_v2'
}
Reject 'missing FFM test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $ffm '<testcase classname="arc.d3d12.RayFeatureBindingTest" name="rejectsInvalidExports()[desktop]"/>' ''
}
Reject 'skipped FFM test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $ffm 'name="rejectsInvalidExports()[desktop]"/>' 'name="rejectsInvalidExports()[desktop]"><skipped/></testcase>'
}
Reject 'duplicate FFM test' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $ffm '<system-out>' '<testcase classname="arc.d3d12.RayFeatureBindingTest" name="rejectsInvalidExports()[desktop]"/><system-out>'
}
Reject 'wrong KMP suite' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $ffm 'RayFeatureBindingTest[desktop]' 'RayFeatureBindingTest[wasmJs]'
}
Reject 'wrong KMP test target' 'Missing, duplicated, skipped or failed actual test' {
    Mutate $ffm 'rejectsInvalidExports()[desktop]' 'rejectsInvalidExports()[jvm]'
}
Reject 'missing loaded resource marker' 'did not report completed native owner controls' {
    Mutate $owner 'D3D12_PANAMA_LOADED_RESOURCE_SHA256=' 'SYNTHETIC_IGNORED='
}
Reject 'different actual DLL bytes' 'differs from the actual generated DLL' {
    Write-FixtureText $dll 'different synthetic-only bytes'
}
Reject 'old JNI route still exported' 'obsolete JNI exclusion' {
    Mutate "$reports/dll-exports.txt" 'arc_d3d12_ray_features_v1' 'Java_arc_d3d12_Native_rayFeatures'
}
Reject 'missing Panama export' 'obsolete JNI exclusion' {
    Mutate "$reports/dll-exports.txt" 'arc_d3d12_ray_features_v1' 'unrelated_synthetic_export'
}
Reject 'missing retained JNI export' 'Missing unchanged D3D12 JNI export' {
    Mutate "$reports/dll-exports.txt" 'Java_arc_d3d12_Native_storageImage' 'wrong_synthetic_export'
}
Reject 'wrong adjusted PE ordinal' 'Invalid or duplicate PE ordinal' {
    Mutate "$reports/dll-exports.txt" '[22] +base[23] 0016 arc_d3d12_ray_features_v1' '[22] +base[24] 0016 arc_d3d12_ray_features_v1'
}
Reject 'duplicate PE ordinal' 'Invalid or duplicate PE ordinal' {
    Mutate "$reports/dll-exports.txt" '[22] +base[23] 0016 arc_d3d12_ray_features_v1' '[21] +base[22] 0016 arc_d3d12_ray_features_v1'
}
Reject 'duplicate PE name' 'Invalid or duplicate actual PE export name or hint' {
    Mutate "$reports/dll-exports.txt" 'arc_d3d12_ray_features_v1' 'Java_arc_d3d12_Native_createDevice'
}
Reject 'duplicate PE hint' 'Invalid or duplicate actual PE export name or hint' {
    Mutate "$reports/dll-exports.txt" '0016 arc_d3d12_ray_features_v1' '0015 arc_d3d12_ray_features_v1'
}
Reject 'null direct PE export' 'Null actual PE export RVA' {
    Mutate "$reports/dll-exports.txt" '00001000 Export RVA' '00000000 Export RVA'
}
Reject 'forwarded not direct PE export' 'Malformed or excessive actual PE row' {
    Mutate "$reports/dll-exports.txt" '00001000 Export RVA' '00001000 Forwarder RVA -- unrelated.fixture'
}
Reject 'mismatched PE export count' 'Invalid actual PE export table counts' {
    Mutate "$reports/dll-exports.txt" '[Name Pointer/Ordinal] Table 00000019' '[Name Pointer/Ordinal] Table 00000018'
}
Reject 'duplicate actual export table' 'Missing or duplicate actual PE table' {
    Mutate "$reports/dll-exports.txt" 'The Function Table (interpreted .pdata section contents)' '[Ordinal/Name Pointer] Table -- Ordinal Base 1'
}
Reject 'missing export inside actual table cannot be forged outside' 'obsolete JNI exclusion' {
    Mutate "$reports/dll-exports.txt" 'arc_d3d12_ray_features_v1' 'unrelated_synthetic_export'
    Mutate "$reports/dll-exports.txt" 'The Function Table (interpreted .pdata section contents)' ('The Function Table (interpreted .pdata section contents)' +
        [Environment]::NewLine + '    [22] +base[23] 0016 arc_d3d12_ray_features_v1')
}
Reject 'missing compiled native fixture' 'Missing actual compiled ray feature native fixture' {
    Write-FixtureText $nativeFixture ''
}
Reject 'wrong PE architecture' 'not Windows x64 PE' {
    Write-FixtureText "$reports/dll-format.txt" 'fixture.dll: file format pei-i386'
}
if (Test-Path -LiteralPath (Join-Path $fixture "$reports/qualification.json")) { throw 'Synthetic controls must not write a real qualification receipt.' }
Write-Host 'D3D12 receipt acceptance: 1 synthetic positive / 46 synthetic rejection controls passed; no actual qualification receipt written.'
