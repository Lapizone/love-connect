<#
.SYNOPSIS
  Zero-cost ($0) 1-command release publisher for Love Connect automatic in-app updates.
  Computes SHA-256 + byte size of LoveConnect-Phone-arm64.apk and publishes /app_releases/latest
  to Firebase RTDB so BOTH phones automatically get notified and can 1-tap update in place!

.EXAMPLE
  $env:FIREBASE_SERVICE_ACCOUNT_JSON = "C:\path\to\firebase-adminsdk.json"
  .\scripts\publish_update.ps1 -VersionCode 3 -VersionName "1.1.0" -ApkUrl "https://github.com/YOU/love-connect-releases/releases/download/v1.1.0/LoveConnect-Phone-arm64.apk" -Notes "New theme presets & faster photo sync"
.EXAMPLE
  .\scripts\publish_update.ps1 -VersionCode 3 -VersionName "1.1.0" -DriveFileId "YOUR_SHARED_DRIVE_FILE_ID" -Notes "Private 5 TB Family Drive update"
#>
param(
    [Parameter(Mandatory = $true)][int]$VersionCode,
    [Parameter(Mandatory = $true)][string]$VersionName,
    [string]$ApkPath = "$PSScriptRoot\..\LoveConnect-Phone-arm64.apk",
    [string]$ApkUrl = "",
    [string]$DriveFileId = "",
    [string]$Notes = "Bug fixes and improvements",
    [switch]$Mandatory,
    [string]$ServiceAccountJson = $env:FIREBASE_SERVICE_ACCOUNT_JSON,
    [string]$RtdbBaseUrl = $env:FIREBASE_RTDB_URL
)

$ErrorActionPreference = "Stop"

if ([string]::IsNullOrWhiteSpace($RtdbBaseUrl) -or -not $RtdbBaseUrl.StartsWith("https://")) {
    throw "Set `$env:FIREBASE_RTDB_URL or pass -RtdbBaseUrl pointing to your Firebase RTDB https:// URL."
}

if ($VersionCode -le 0) { throw "-VersionCode must be greater than 0." }
if (-not (Test-Path $ApkPath)) { throw "APK not found at $ApkPath. Build LoveConnect-Phone-arm64.apk first." }
if ([string]::IsNullOrWhiteSpace($ApkUrl) -and [string]::IsNullOrWhiteSpace($DriveFileId)) {
    throw "Provide either -ApkUrl (https://...) or -DriveFileId (Google Drive file ID)."
}
if (-not [string]::IsNullOrWhiteSpace($ApkUrl) -and -not $ApkUrl.StartsWith("https://")) {
    throw "-ApkUrl must start with https://"
}
if (-not [string]::IsNullOrWhiteSpace($DriveFileId) -and $DriveFileId -notmatch '^[A-Za-z0-9_-]{10,128}$') {
    throw "-DriveFileId has an invalid Google Drive file ID format."
}
if ([string]::IsNullOrWhiteSpace($ServiceAccountJson) -or -not (Test-Path $ServiceAccountJson)) {
    throw "Set `$env:FIREBASE_SERVICE_ACCOUNT_JSON or pass -ServiceAccountJson pointing to your Firebase Admin SDK JSON."
}

$apkFile = Get-Item $ApkPath
$sha256 = (Get-FileHash -Path $apkFile.FullName -Algorithm SHA256).Hash.ToLowerInvariant()
$sizeBytes = $apkFile.Length

Write-Host "APK: $($apkFile.FullName)" -ForegroundColor Cyan
Write-Host "Size: $sizeBytes bytes | SHA-256: $sha256" -ForegroundColor Cyan

$nodeScript = @'
const fs = require("fs");
const crypto = require("crypto");

async function main() {
  const sa = JSON.parse(fs.readFileSync(process.env.LC_SA_JSON, "utf8"));
  const now = Math.floor(Date.now() / 1000);
  const b64u = (obj) => Buffer.from(JSON.stringify(obj)).toString("base64url");
  const header = b64u({ alg: "RS256", typ: "JWT" });
  const claim = b64u({
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/firebase.database https://www.googleapis.com/auth/userinfo.email",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600,
  });
  const sig = crypto.createSign("RSA-SHA256").update(`${header}.${claim}`).sign(sa.private_key, "base64url");
  const tokenResp = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: `${header}.${claim}.${sig}`,
    }),
  });
  if (!tokenResp.ok) throw new Error(`OAuth token failed: ${tokenResp.status}`);
  const { access_token } = await tokenResp.json();

  const payload = {
    versionCode: Number(process.env.LC_VER_CODE),
    versionName: process.env.LC_VER_NAME,
    releaseNotes: process.env.LC_REL_NOTES,
    apkUrl: process.env.LC_APK_URL,
    driveFileId: process.env.LC_DRIVE_ID,
    sha256: process.env.LC_APK_SHA,
    sizeBytes: Number(process.env.LC_APK_SIZE),
    mandatory: process.env.LC_IS_MANDATORY === "true",
    publishedAt: Date.now(),
  };

  const url = `${process.env.LC_RTDB_URL.replace(/\/+$/, "")}/app_releases/latest.json`;
  const putResp = await fetch(url, {
    method: "PUT",
    headers: {
      Authorization: `Bearer ${access_token}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify(payload),
  });
  if (!putResp.ok) throw new Error(`RTDB publish failed: ${putResp.status}`);
  console.log("Published live to /app_releases/latest:", JSON.stringify(payload, null, 2));
}
main().catch((e) => { console.error(e.message || e); process.exit(1); });
'@

try {
    $env:LC_SA_JSON = $ServiceAccountJson
    $env:LC_VER_CODE = "$VersionCode"
    $env:LC_VER_NAME = $VersionName
    $env:LC_REL_NOTES = $Notes
    $env:LC_APK_URL = $ApkUrl
    $env:LC_DRIVE_ID = $DriveFileId
    $env:LC_APK_SHA = $sha256
    $env:LC_APK_SIZE = "$sizeBytes"
    $env:LC_IS_MANDATORY = if ($Mandatory) { "true" } else { "false" }
    $env:LC_RTDB_URL = $RtdbBaseUrl

    $nodeScript | node
    if ($LASTEXITCODE -ne 0) { throw "Publish failed." }
    Write-Host "Done! Both phones will detect v$VersionName (build $VersionCode) automatically." -ForegroundColor Green
} finally {
    Remove-Item Env:LC_SA_JSON, Env:LC_VER_CODE, Env:LC_VER_NAME, Env:LC_REL_NOTES, Env:LC_APK_URL, Env:LC_DRIVE_ID, Env:LC_APK_SHA, Env:LC_APK_SIZE, Env:LC_IS_MANDATORY, Env:LC_RTDB_URL -ErrorAction SilentlyContinue
}
