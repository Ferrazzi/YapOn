@echo off
setlocal
title YapOn - Aggiorna / Compila / Installa
pushd "%~dp0" || (
    echo ERRORE: impossibile aprire la cartella del progetto.
    pause
    exit /b 1
)
if not exist "%~dp0tools\YapOn_Build.ps1" (
    echo ERRORE: manca tools\YapOn_Build.ps1.
    popd
    pause
    exit /b 1
)
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0tools\YapOn_Build.ps1"
set "RESULT=%ERRORLEVEL%"
popd
echo.
if not "%RESULT%"=="0" echo Operazione terminata con errore. Codice: %RESULT%.
pause
exit /b %RESULT%
