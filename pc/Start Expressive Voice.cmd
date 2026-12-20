@echo off
setlocal
cd /d "%~dp0"
where py >nul 2>&1
if errorlevel 1 (
  echo Install Python 3.11 64-bit from https://www.python.org/downloads/ and run this again.
  pause
  exit /b 1
)
if not exist ".voice-env\Scripts\python.exe" (
  py -3.11 -m venv .voice-env
  if errorlevel 1 goto failed
)
if not exist ".voice-env\ready-4.0.1-r3" (
  echo Installing local expressive voice dependencies. This is a one-time download.
  ".voice-env\Scripts\python.exe" -m pip install -r requirements-expressive.txt
  if errorlevel 1 goto failed
  type nul > ".voice-env\ready-4.0.1-r3"
)
".voice-env\Scripts\python.exe" bridge.py --pocket
if errorlevel 1 goto failed
exit /b 0
:failed
echo Expressive voice setup did not finish. Check the error and Internet connection, then run this file again.
pause
exit /b 1
