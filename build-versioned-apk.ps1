param()

$ErrorActionPreference = "Stop"

$projectRoot = $PSScriptRoot
$releaseDirectory = Join-Path $projectRoot "releases"
$debugOutputDirectory = Join-Path $projectRoot "app\build\outputs\apk\debug"
$sourceApk = Join-Path $debugOutputDirectory "app-debug.apk"
$wrapperJar = Join-Path $projectRoot "gradle\wrapper\gradle-wrapper.jar"

New-Item -ItemType Directory -Path $releaseDirectory -Force | Out-Null

# Preserve versioned APKs that were created in Gradle's disposable output folder.
if (Test-Path -LiteralPath $debugOutputDirectory) {
    Get-ChildItem -LiteralPath $debugOutputDirectory -File -Filter "wakppuball-v*-debug.apk" |
        ForEach-Object {
            $preservedApk = Join-Path $releaseDirectory $_.Name
            if (-not (Test-Path -LiteralPath $preservedApk)) {
                Copy-Item -LiteralPath $_.FullName -Destination $preservedApk
            }
        }
}

$versions = @(
    Get-ChildItem -LiteralPath $releaseDirectory -File -Filter "wakppuball-v*-debug.apk" |
        ForEach-Object {
            if ($_.Name -match '^wakppuball-v(\d+)-debug\.apk$') {
                [int]$Matches[1]
            }
        }
)
$nextVersion = if ($versions.Count -eq 0) { 1 } else { ($versions | Measure-Object -Maximum).Maximum + 1 }
$destinationApk = Join-Path $releaseDirectory "wakppuball-v$nextVersion-debug.apk"

if (Test-Path -LiteralPath $destinationApk) {
    throw "Refusing to overwrite existing APK: $destinationApk"
}

$javaCandidates = @()
if ($env:JAVA_HOME) {
    $javaCandidates += Join-Path $env:JAVA_HOME "bin\java.exe"
}
$javaCandidates += "C:\Program Files\Android\Android Studio\jbr\bin\java.exe"
$javaExecutable = $javaCandidates | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1

if (-not $javaExecutable) {
    throw "Java 17 was not found. Set JAVA_HOME or install the Android Studio JBR."
}

Push-Location $projectRoot
try {
    & $javaExecutable -classpath $wrapperJar org.gradle.wrapper.GradleWrapperMain :app:assembleDebug
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle build failed with exit code $LASTEXITCODE."
    }
} finally {
    Pop-Location
}

if (-not (Test-Path -LiteralPath $sourceApk)) {
    throw "Built APK was not found: $sourceApk"
}

Copy-Item -LiteralPath $sourceApk -Destination $destinationApk
$apk = Get-Item -LiteralPath $destinationApk
$hash = Get-FileHash -LiteralPath $destinationApk -Algorithm SHA256

Write-Output "Created: $($apk.FullName)"
Write-Output "Size: $($apk.Length) bytes"
Write-Output "SHA256: $($hash.Hash)"
