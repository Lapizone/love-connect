@echo off
setlocal
set "SDK=%LOCALAPPDATA%\Android\Sdk"
set "EMU=%SDK%\emulator\emulator.exe"
set "ADB=%SDK%\platform-tools\adb.exe"

echo Launching Love Connect dual Android 15 emulators side-by-side...
start "Love Connect - Partner A" "%EMU%" -avd partner_a -port 5554 -memory 1536 -no-boot-anim -no-audio -gpu auto
timeout /t 2 /nobreak >nul
start "Love Connect - Partner B" "%EMU%" -avd partner_b -port 5556 -memory 1536 -no-boot-anim -no-audio -gpu auto

echo Waiting for both virtual phones to boot and launching Love Connect...
"%ADB%" -s emulator-5554 wait-for-device
"%ADB%" -s emulator-5556 wait-for-device
:waitloop
for /f "delims=" %%i in ('"%ADB%" -s emulator-5554 shell getprop sys.boot_completed 2^>nul') do set BA=%%i
for /f "delims=" %%i in ('"%ADB%" -s emulator-5556 shell getprop sys.boot_completed 2^>nul') do set BB=%%i
if not "%BA%"=="1" (timeout /t 2 /nobreak >nul & goto waitloop)
if not "%BB%"=="1" (timeout /t 2 /nobreak >nul & goto waitloop)

"%ADB%" -s emulator-5554 shell am start -n com.loveconnect.app.debug/com.loveconnect.app.MainActivity
"%ADB%" -s emulator-5556 shell am start -n com.loveconnect.app.debug/com.loveconnect.app.MainActivity
echo Both phones are live! Close this window whenever you're ready.
