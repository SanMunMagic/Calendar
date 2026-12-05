$ErrorActionPreference = "Stop"
$GradleVersion = "9.9.3"
$BootstrapRoot = Join-Path $HOME ".gradle\vistahive-calendar-poc"
$GradleHome = Join-Path $BootstrapRoot "gradle-$GradleVersion"
$GradleExe = Join-Path $GradleHome "bin\gradle.bat"

if (-not (Test-Path $GradleExe)) {
    New-Item -ItemType Directory -Force -Path $BootstrapRoot | Out-Null
    $ZipPath = Join-Path $BootstrapRoot "gradle-$GradleVersion-bin.zip"
    $Url = "https://services.gradle.org/distributions/gradle-$GradleVersion-bin.zip"
    Write-Host "Downloading Gradle $GradleVersion from $Url"
    Invoke-WebRequest -Uri $Url -OutFile $ZipPath
    Write-Host "Extracting Gradle..."
    Expand-Archive -Path $ZipPath -DestinationPath $BootstrapRoot -Force
    Remove-Item $ZipPath -Force
}

Write-Host "Generating the standard Gradle Wrapper files in this project..."
Push-Location $PSScriptRoot
try {
    & $GradleExe wrapper --gradle-version $GradleVersion --distribution-type bin --no-validate-url
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle wrapper generation failed with exit code $LASTEXITCODE"
    }
}
finally {
    Pop-Location
}

Write-Host "Done. The project now has gradlew.bat and gradle/wrapper/gradle-wrapper.jar."
Write-Host "Next run: .\gradlew.bat test assembleDebug"
