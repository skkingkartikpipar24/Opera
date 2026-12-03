@echo off
cd /d "%~dp0\.."
echo Starting OPERA Full Software-Developer Build Bridge on port 8765...
python tools\opera_dev_bridge.py --port 8765
pause
