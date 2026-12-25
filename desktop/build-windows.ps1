$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
python -m venv .venv
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
$python = Join-Path $PSScriptRoot ".venv/Scripts/python.exe"
& $python -m pip install -r requirements.txt pyinstaller
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& $python -m unittest -v
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& $python -m PyInstaller --noconfirm --clean --onefile --windowed --name BlueTrack --icon assets/icon.ico --collect-all bleak --add-data "assets;assets" main.py
exit $LASTEXITCODE
