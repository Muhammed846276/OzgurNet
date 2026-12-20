@echo off
cd /d "%~dp0"
where pythonw >nul 2>nul
if %errorlevel%==0 (
  start "" pythonw OzgurNet.py
) else (
  where python >nul 2>nul
  if %errorlevel%==0 (
    start "" python OzgurNet.py
  ) else (
    echo Python 3 bulunamadi. https://www.python.org adresinden kurun.
    pause
  )
)
