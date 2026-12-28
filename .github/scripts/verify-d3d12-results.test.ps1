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
$ffm = 'backend/render/arc-d3d12/build/test-results/desktopTest/TEST-arc.d3d12.RayFeatureBindingTest.xml'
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
    Write-FixtureText $ffm (Suite 'arc.d3d12.RayFeatureBindingTest' @('preservesZeroAndCapabilityBits','rejectsFailureAndNoOutput',
        'rejectsInvalidExports'))
    # Synthetic bytes and synthetic objdump text exercise only the acceptance logic; no actual native proof is created.
    Write-FixtureText $dll 'synthetic-only, not a PE DLL'
    Write-FixtureText $nativeFixture 'synthetic-only, not a native executable'
    $hash = Sha (Join-Path $fixture $dll)
    Write-FixtureText $owner (Suite 'arc.d3d12.BridgeLifecycleTest' @('rejectsClosedAndForeignOwner') ("D3D12_PANAMA_LOADED_RESOURCE_SHA256=" + $hash))
    Write-FixtureText "$reports/dll-format.txt" 'fixture.dll: file format pei-x86-64'
    $names = @('createDevice','close','begin','present','capture','clear','program','buffer','write','copy','ready','read',
        'readInto','texture','draw','kernel','dispatch','storageImage','acceleration','rayProgram','trace','release') |
        ForEach-Object { "Java_arc_d3d12_Native_$_" }
    $names = @($names) + @('arc_d3d12_ray_features_v1')
    $exports = '[Ordinal/Name Pointer] Table' + [Environment]::NewLine +
        ((0..($names.Count - 1) | ForEach-Object { "    [ $_] $($names[$_])" }) -join [Environment]::NewLine)
    Write-FixtureText "$reports/dll-exports.txt" $exports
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
if ($accepted.requiredTests.Count -ne 8 -or $accepted.dll.sha256 -cne $accepted.dll.loadedResourceSha256 -or $accepted.hardwareWitness) {
    throw 'The complete synthetic fixture was not accepted correctly.'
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
    Mutate "$reports/dll-exports.txt" 'arc_d3d12_ray_features_v1' ("arc_d3d12_ray_features_v1" + [Environment]::NewLine +
        '    [ 99] Java_arc_d3d12_Native_rayFeatures')
}
Reject 'missing Panama export' 'obsolete JNI exclusion' {
    Mutate "$reports/dll-exports.txt" 'arc_d3d12_ray_features_v1' 'unrelated_synthetic_export'
}
Reject 'missing retained JNI export' 'Missing unchanged D3D12 JNI export' {
    Mutate "$reports/dll-exports.txt" 'Java_arc_d3d12_Native_storageImage' 'wrong_synthetic_export'
}
Reject 'missing compiled native fixture' 'Missing actual compiled ray feature native fixture' {
    Write-FixtureText $nativeFixture ''
}
Reject 'wrong PE architecture' 'not Windows x64 PE' {
    Write-FixtureText "$reports/dll-format.txt" 'fixture.dll: file format pei-i386'
}
if (Test-Path -LiteralPath (Join-Path $fixture "$reports/qualification.json")) { throw 'Synthetic controls must not write a real qualification receipt.' }
Write-Host 'D3D12 receipt acceptance: 1 synthetic positive / 12 synthetic rejection controls passed; no actual qualification receipt written.'
