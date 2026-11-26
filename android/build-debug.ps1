param(
    [switch]$Verify,
    [switch]$Offline
)

$ErrorActionPreference = 'Stop'
$taskBuildFile = Join-Path $PSScriptRoot 'androidApp/build.gradle.kts'
$taskBuildText = [System.IO.File]::ReadAllText($taskBuildFile)
$taskVersionMatch = [regex]::Match($taskBuildText, 'versionName = "(\d+)\.(\d+)\.(\d+)"')
$taskCodeMatch = [regex]::Match($taskBuildText, 'versionCode = (\d+)')
if (!$taskVersionMatch.Success -or !$taskCodeMatch.Success) {
    throw 'Could not read the current Android version.'
}

$taskNextMinor = [int]$taskVersionMatch.Groups[2].Value + 1
$taskNextVersion = '{0}.{1}.0' -f $taskVersionMatch.Groups[1].Value, $taskNextMinor
$taskNextCode = [int]$taskCodeMatch.Groups[1].Value + 1
$taskBuildText = $taskBuildText.Replace($taskVersionMatch.Value, "versionName = `"$taskNextVersion`"")
$taskBuildText = $taskBuildText.Replace($taskCodeMatch.Value, "versionCode = $taskNextCode")
[System.IO.File]::WriteAllText($taskBuildFile, $taskBuildText, [System.Text.UTF8Encoding]::new($false))

# Each invocation reserves a new minor version, including a failed attempt; old APKs keep their versioned names.
$taskGradleArguments = @('--no-daemon', '-Pkotlin.compiler.execution.strategy=in-process')
if ($Offline) { $taskGradleArguments += '--offline' }
if ($Verify) {
    $taskGradleArguments += @('ktlintCheck', ':shared:jvmTest', ':androidApp:testDebugUnitTest', ':androidApp:lintDebug')
}
$taskGradleArguments += ':androidApp:assembleDebug'

Push-Location -LiteralPath $PSScriptRoot
try {
    & (Join-Path $PSScriptRoot 'gradlew.bat') @taskGradleArguments
    if ($LASTEXITCODE -ne 0) { throw "Android build failed with exit code $LASTEXITCODE." }
    $taskMetadata = Get-Content -LiteralPath 'androidApp/build/outputs/apk/debug/output-metadata.json' -Raw | ConvertFrom-Json
    if ($taskMetadata.elements[0].versionName -ne $taskNextVersion) { throw 'APK version does not match this build.' }
    $taskOutputDirectory = Join-Path $PSScriptRoot 'build/outputs'
    New-Item -ItemType Directory -Force -Path $taskOutputDirectory | Out-Null
    $taskApk = Join-Path $taskOutputDirectory "kronaby-unofficial-$taskNextVersion-debug.apk"
    $taskSourceApk = Join-Path 'androidApp/build/outputs/apk/debug' $taskMetadata.elements[0].outputFile
    Copy-Item -LiteralPath $taskSourceApk -Destination $taskApk
    Write-Output "Built Kronaby Unofficial $taskNextVersion (versionCode $taskNextCode): $taskApk"
} finally {
    Pop-Location
}
