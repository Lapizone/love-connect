<#
.SYNOPSIS
  1-command GitHub Release publisher for Love Connect automatic in-app updates ($0).
  Runs unit tests, builds the slim arm64-v8a APK signed with your local keystore, generates
  update-manifest.json with SHA-256 + byte size, and publishes both assets to GitHub Releases.
  Both phones automatically detect the new GitHub Release on launch and every 12 hours!

.EXAMPLE
  .\scripts\publish_github_release.ps1 -Notes "Added meme GIF search, keyboard GIFs, and 12h clock."
.EXAMPLE
  .\scripts\publish_github_release.ps1 -SkipBuild -Notes "Re-upload latest verified build."
#>
param(
    [string]$Repo = "Lapizone/love-connect",
    [string]$Notes = "Bug fixes and improvements.",
    [switch]$Mandatory,
    [switch]$SkipBuild,
    [switch]$SkipTests,
    [string]$ApkPath = "$PSScriptRoot\..\LoveConnect-Phone-arm64.apk"
)

$ErrorActionPreference = "Stop"

# Auto-locate JDK 17+ if default PATH resolves to an older JVM (e.g. JRE 8)
if (-not $env:JAVA_HOME -or -not (Test-Path (Join-Path $env:JAVA_HOME "bin\javac.exe"))) {
    $jdkCandidates = @(
        "$env:LOCALAPPDATA\Programs\EclipseAdoptium\jdk-17",
        "$env:LOCALAPPDATA\Programs\EclipseAdoptium\jdk-21",
        "C:\Program Files\Android\Android Studio\jbr",
        "C:\Program Files\Eclipse Adoptium\jdk-17*",
        "C:\Program Files\Java\jdk-17*"
    )
    $foundJdk = $jdkCandidates | ForEach-Object { Get-Item $_ -ErrorAction SilentlyContinue } | Select-Object -First 1 -ExpandProperty FullName
    if ($foundJdk) {
        $env:JAVA_HOME = $foundJdk
        $env:PATH = "$foundJdk\bin;$env:PATH"
    }
}

$repoRoot = Resolve-Path "$PSScriptRoot\.."
$gradleFile = Join-Path $repoRoot "app\build.gradle.kts"
$gradleText = Get-Content $gradleFile -Raw

$vcMatch = [regex]::Match($gradleText, 'versionCode\s*=\s*(\d+)')
$vnMatch = [regex]::Match($gradleText, 'versionName\s*=\s*"([^"]+)"')
if (-not $vcMatch.Success -or -not $vnMatch.Success) {
    throw "Could not read versionCode / versionName from app/build.gradle.kts"
}
$versionCode = [int]$vcMatch.Groups[1].Value
$versionName = $vnMatch.Groups[1].Value
$tag = "v$versionName"

Write-Host "Preparing GitHub Release $tag (build $versionCode) for $Repo..." -ForegroundColor Cyan

Push-Location $repoRoot
try {
    if (-not $SkipTests) {
        Write-Host "Running all 4 core unit test suites..." -ForegroundColor Yellow
        .\gradlew.bat :core:common:test :core:designsystem:testDebugUnitTest :core:crypto:testDebugUnitTest :core:network:testDebugUnitTest
        if ($LASTEXITCODE -ne 0) { throw "Unit tests failed. Release aborted." }
    }

    if (-not $SkipBuild) {
        Write-Host "Building slim arm64-v8a APK (-PphoneAbiOnly=true)..." -ForegroundColor Yellow
        .\gradlew.bat :app:assembleDebug -PphoneAbiOnly=true
        if ($LASTEXITCODE -ne 0) { throw "APK build failed. Release aborted." }
        Copy-Item "app\build\outputs\apk\debug\app-debug.apk" $ApkPath -Force
    }

    if (-not (Test-Path $ApkPath)) {
        throw "APK not found at $ApkPath"
    }

    $apkFile = Get-Item $ApkPath
    $apkFileName = $apkFile.Name
    $sha256 = (Get-FileHash -Path $apkFile.FullName -Algorithm SHA256).Hash.ToLowerInvariant()
    $sizeBytes = $apkFile.Length
    $downloadUrl = "https://github.com/$Repo/releases/download/$tag/$apkFileName"

    $manifest = [ordered]@{
        available    = $true
        versionCode  = $versionCode
        versionName  = $versionName
        releaseNotes = $Notes
        apkUrl       = $downloadUrl
        driveFileId  = ""
        sha256       = $sha256
        sizeBytes    = $sizeBytes
        mandatory    = [bool]$Mandatory
        publishedAt  = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
    }

    $manifestPath = Join-Path $repoRoot "update-manifest.json"
    $utf8NoBom = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::WriteAllText($manifestPath, ($manifest | ConvertTo-Json -Depth 4), $utf8NoBom)

    Write-Host "APK: $($apkFile.FullName) ($sizeBytes bytes)" -ForegroundColor Cyan
    Write-Host "SHA-256: $sha256" -ForegroundColor Cyan

    $ghExe = (Get-Command gh -ErrorAction SilentlyContinue).Source
    if (-not $ghExe -and (Test-Path "C:\Program Files\GitHub CLI\gh.exe")) {
        $ghExe = "C:\Program Files\GitHub CLI\gh.exe"
    }
    if (-not $ghExe) {
        throw "GitHub CLI (gh) not found. Install it with: winget install --id GitHub.cli"
    }

    $releaseBody = @"
$Notes

SHA-256: $sha256
<!-- versionCode: $versionCode -->
"@

    # Check if release tag already exists without tripping PowerShell 5.1 $ErrorActionPreference=Stop on native stderr
    $prevEap = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    $null = & $ghExe release view $tag --repo $Repo 2>&1
    $releaseExists = ($LASTEXITCODE -eq 0)
    $ErrorActionPreference = $prevEap

    if ($releaseExists) {
        Write-Host "Updating existing release $tag..." -ForegroundColor Yellow
        & $ghExe release edit $tag --repo $Repo --title "Love Connect $tag" --notes $releaseBody
        if ($LASTEXITCODE -ne 0) { throw "GitHub Release edit failed." }
        & $ghExe release upload $tag $apkFile.FullName $manifestPath --repo $Repo --clobber
    } else {
        Write-Host "Creating GitHub Release $tag..." -ForegroundColor Yellow
        & $ghExe release create $tag $apkFile.FullName $manifestPath --repo $Repo --title "Love Connect $tag" --notes $releaseBody
    }
    if ($LASTEXITCODE -ne 0) { throw "GitHub Release upload failed." }

    Write-Host "Published $tag live to https://github.com/$Repo/releases/tag/$tag" -ForegroundColor Green
    Write-Host "Both phones will detect $tag (build $versionCode) automatically on next launch or check." -ForegroundColor Green
} finally {
    Remove-Item (Join-Path $repoRoot "update-manifest.json") -ErrorAction SilentlyContinue
    Pop-Location
}
