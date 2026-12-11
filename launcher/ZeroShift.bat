@echo off
setlocal
cd /d "%~dp0"
where py >nul 2>&1
if %errorlevel%==0 (
  py -3 launcher.py
  exit /b %errorlevel%
)
where python >nul 2>&1
if %errorlevel%==0 (
  python launcher.py
  exit /b %errorlevel%
)
echo Python was not found. Install Python 3 from python.org, then from this folder run:
echo   py -3 -m pip install -r requirements.txt
pause
exit /b 1
