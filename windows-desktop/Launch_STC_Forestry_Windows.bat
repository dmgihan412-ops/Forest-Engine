@echo off
setlocal
title STC Forestry - Windows PC Launcher

set "SCRIPT_DIR=%~dp0"
set "HTML_PATH=%SCRIPT_DIR%..\public\stc_forestry_app.html"
if not exist "%HTML_PATH%" (
  set "HTML_PATH=%SCRIPT_DIR%stc_forestry_app.html"
)

if not exist "%HTML_PATH%" (
  echo [ERROR] Could not find stc_forestry_app.html.
  pause
  exit /b 1
)

rem 1) Use local Electron desktop runtime if installed
if exist "%SCRIPT_DIR%node_modules\.bin\electron.cmd" (
  start "" "%SCRIPT_DIR%node_modules\.bin\electron.cmd" "%SCRIPT_DIR%."
  exit /b 0
)

rem 2) Convert HTML path to file:/// URI and launch in dedicated standalone Windows app window
for %%I in ("%HTML_PATH%") do set "FULL_HTML=%%~fI"
set "FILE_URL=file:///%FULL_HTML:\=/%"
set "PROFILE_DIR=%LOCALAPPDATA%\STC-Forestry-Profile"
if not exist "%PROFILE_DIR%" mkdir "%PROFILE_DIR%"

set "EDGE_X86=%ProgramFiles(x86)%\Microsoft\Edge\Application\msedge.exe"
set "EDGE_X64=%ProgramFiles%\Microsoft\Edge\Application\msedge.exe"
set "CHROME_X64=%ProgramFiles%\Google\Chrome\Application\chrome.exe"
set "CHROME_X86=%ProgramFiles(x86)%\Google\Chrome\Application\chrome.exe"
set "CHROME_LOCAL=%LOCALAPPDATA%\Google\Chrome\Application\chrome.exe"

if exist "%EDGE_X86%" (
  start "" "%EDGE_X86%" --app="%FILE_URL%" --user-data-dir="%PROFILE_DIR%" --start-maximized
  exit /b 0
)
if exist "%EDGE_X64%" (
  start "" "%EDGE_X64%" --app="%FILE_URL%" --user-data-dir="%PROFILE_DIR%" --start-maximized
  exit /b 0
)
if exist "%CHROME_X64%" (
  start "" "%CHROME_X64%" --app="%FILE_URL%" --user-data-dir="%PROFILE_DIR%" --start-maximized
  exit /b 0
)
if exist "%CHROME_X86%" (
  start "" "%CHROME_X86%" --app="%FILE_URL%" --user-data-dir="%PROFILE_DIR%" --start-maximized
  exit /b 0
)
if exist "%CHROME_LOCAL%" (
  start "" "%CHROME_LOCAL%" --app="%FILE_URL%" --user-data-dir="%PROFILE_DIR%" --start-maximized
  exit /b 0
)

rem 3) Fallback to default Windows browser
start "" "%FULL_HTML%"
endlocal
