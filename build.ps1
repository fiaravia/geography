$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
$tools = "$sdk\build-tools\36.1.0"
$platform = "$sdk\platforms\android-36\android.jar"
$java = if ($env:JAVA_HOME) { "$env:JAVA_HOME\bin\" } else { '' }

function Invoke-Tool {
    $program, $rest = $args
    & $program @rest
    if ($LASTEXITCODE) { throw "$program failed" }
}

if (Test-Path build) { Remove-Item build -Recurse }
New-Item build\classes -ItemType Directory | Out-Null

Invoke-Tool "$tools\aapt2" compile --dir app\res -o build\res.zip
Invoke-Tool "$tools\aapt2" link build\res.zip -I $platform --manifest app\AndroidManifest.xml `
    --java build\gen --proguard build\rules.txt -o build\unaligned.apk
Add-Content build\rules.txt '-repackageclasses', '-allowaccessmodification'

$sources = (Get-ChildItem app\src, build\gen -Recurse -Filter *.java).FullName
Invoke-Tool "${java}javac" --release 17 -encoding UTF-8 '-Xlint:all' -cp $platform -d build\classes $sources

Invoke-Tool "${java}javac" --release 17 -encoding UTF-8 -cp "build\classes;$platform" -d build\check tools\Check.java
Invoke-Tool "${java}java" '-Dstdout.encoding=UTF-8' -cp "build\check;build\classes;$platform" `
    io.github.fiaravia.geography.Check

$classes = (Get-ChildItem build\classes -Recurse -Filter *.class).FullName
Invoke-Tool "${java}java" -cp "$tools\lib\d8.jar" com.android.tools.r8.R8 --release --min-api 29 `
    --lib $platform --pg-conf build\rules.txt --output build $classes

Push-Location build
Invoke-Tool "$tools\aapt" add unaligned.apk classes.dex | Out-Null
Pop-Location

# aapt2 can add the assets too, but it writes folders with a backslash, and then Android does not find them.
Push-Location app
$assets = Get-ChildItem assets -Recurse -File -Name | ForEach-Object { 'assets/' + $_.Replace('\', '/') }
Invoke-Tool "$tools\aapt" add ..\build\unaligned.apk $assets | Out-Null
Pop-Location

Invoke-Tool "$tools\zipalign" 4 build\unaligned.apk build\geography-unsigned.apk

Invoke-Tool "${java}java" --enable-native-access=ALL-UNNAMED -jar "$tools\lib\apksigner.jar" sign `
    --ks "$env:USERPROFILE\.android\debug.keystore" --ks-pass pass:android `
    --v1-signing-enabled false --v4-signing-enabled false --out build\geography-test.apk build\geography-unsigned.apk

"build\geography-test.apk: {0:N0} KB" -f ((Get-Item build\geography-test.apk).Length / 1KB)
