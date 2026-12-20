@echo off
cd /d %~dp0
python ozgurnet_gui.py
if errorlevel 1 (
  echo.
  echo Python bulunamadi. https://www.python.org adresinden Python 3 kurun.
  pause
)
