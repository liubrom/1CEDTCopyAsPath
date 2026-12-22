param(
    [Parameter(Mandatory)][string]$EdtHome,
    [Parameter(Mandatory)][string]$JdkHome
)

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$bin = Join-Path $root 'plugin/bundles/ru.cursor.edt.copypath.ui/bin'
if (-not (Test-Path $bin)) {
    throw 'Build the plugin with _work/build-plugin.ps1 first.'
}
$jdkBin = Join-Path (Resolve-Path $JdkHome).Path 'bin'
$bundleList = Join-Path (Resolve-Path $EdtHome).Path 'configuration/org.eclipse.equinox.simpleconfigurator/bundles.info'
$paths = @($bin)
foreach ($line in Get-Content -LiteralPath $bundleList) {
    if ($line.StartsWith('#')) { continue }
    $fields = $line.Split(',')
    if ($fields.Length -gt 2 -and $fields[2].StartsWith('file:/')) {
        $path = ([Uri]$fields[2]).LocalPath
        if (Test-Path $path) { $paths += $path }
    }
}

# The EDT model has transitive dependencies on many installed bundles.
# Java argument files avoid Windows command-line length limits.
$cp = ($paths -join ';').Replace('\','/')
$out = Join-Path $root "_work/stage/regression-$([Guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory -Force $out | Out-Null
$outUnix = $out.Replace('\','/')
$source = (Join-Path $PSScriptRoot 'NavigatorPathRegression.java').Replace('\','/')
$fixture = "$outUnix/fixture"
$compileArgs = Join-Path $out 'javac-args.txt'
$runArgs = Join-Path $out 'java-args.txt'

@"
-encoding
UTF-8
-cp
"$cp"
-d
"$outUnix"
"$source"
"@ | Set-Content -LiteralPath $compileArgs -Encoding UTF8
@"
-cp
"$outUnix;$cp"
ru.cursor.edt.copypath.ui.internal.path.NavigatorPathRegression
"$fixture"
"@ | Set-Content -LiteralPath $runArgs -Encoding UTF8

& "$jdkBin/javac.exe" "@$compileArgs"
if ($LASTEXITCODE) { throw 'Regression test compilation failed.' }
& "$jdkBin/java.exe" "@$runArgs"
if ($LASTEXITCODE) { throw 'Regression test failed.' }
