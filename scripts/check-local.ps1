[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [string[]] $Dependencies,

    [string] $JavaHome = $env:JAVA_HOME,

    [switch] $NpcLoopback
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$jdkBin = if ($JavaHome) { Join-Path $JavaHome 'bin' } else { $null }
function Tool([string] $name) {
    if (!$jdkBin) { return (Get-Command $name -CommandType Application).Source }
    $candidate = Join-Path $jdkBin $name
    if (Test-Path -LiteralPath $candidate) { return $candidate }
    return (Get-Item -LiteralPath "$candidate.exe").FullName
}
$java = Tool java
$javac = Tool javac
$jar = Tool jar
$cpFiles = @(
    foreach ($dep in $Dependencies) {
        $path = Get-Item -LiteralPath $dep
        if ($path.PSIsContainer) {
            Get-ChildItem -LiteralPath $path.FullName -Recurse -File -Filter '*.jar' | ForEach-Object FullName
        } elseif ($path.Extension -eq '.jar') {
            $path.FullName
        } else {
            throw "Expected a jar or a directory of jars: $dep"
        }
    }
) | Sort-Object -Unique
if (!$cpFiles) { throw 'No dependencies found. Pass the Purpur API and its dependency jars.' }
$sep = [IO.Path]::PathSeparator
$cp = $cpFiles -join $sep

$run = Join-Path $root ('target/local-qa/' + [Guid]::NewGuid().ToString('N'))
$classes = Join-Path $run 'classes'
$tests = Join-Path $run 'tests'
$resources = Join-Path $root 'src/main/resources'
New-Item -ItemType Directory -Force $classes, $tests | Out-Null
$mainFiles = @(Get-ChildItem (Join-Path $root 'src/main/java') -Recurse -File -Filter '*.java' | ForEach-Object FullName)
$testFiles = @(Get-ChildItem (Join-Path $root 'src/test/java') -Recurse -File -Filter '*Check.java' | Sort-Object FullName)
if (!$testFiles) { throw 'No checks found.' }

& $javac -encoding UTF-8 --release 21 -proc:none -cp $cp -d $classes @mainFiles
if ($LASTEXITCODE -ne 0) { throw 'Plugin compilation failed.' }
$testSources = @($testFiles | ForEach-Object FullName)
& $javac -encoding UTF-8 --release 21 -proc:none -cp ($classes + $sep + $cp) -d $tests @testSources
if ($LASTEXITCODE -ne 0) { throw 'Check compilation failed.' }
foreach ($file in $testFiles) {
    $checkArgs = @()
    if ($NpcLoopback -and $file.BaseName -eq 'NpcDialogueCheck') { $checkArgs = @('--loopback') }
    & $java -ea -cp ($tests + $sep + $classes + $sep + $cp) ("com.novisvet.kolbidjon." + $file.BaseName) @checkArgs
    if ($LASTEXITCODE -ne 0) { throw ("Check failed: " + $file.BaseName) }
}

$package = Join-Path $run 'KolbidjonPlugin-local-test.jar'
& $jar --create --file $package -C $classes . -C $resources .
if ($LASTEXITCODE -ne 0) { throw 'Packaging failed.' }
Write-Host "Local test build: $package"
Get-FileHash -LiteralPath $package
