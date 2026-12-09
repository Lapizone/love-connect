@echo off
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0publish_github_release.ps1" %*
