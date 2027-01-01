@echo off
setlocal enabledelayedexpansion

set "SCRIPT_DIR=%~dp0"
for %%I in ("%SCRIPT_DIR%..") do set "CONVERTER_ROOT=%%~fI"

set "JAR_PATH=%CONVERTER_ROOT%\build\libs\hbs2mekhq.jar"
if not exist "%JAR_PATH%" (
    if exist "%CONVERTER_ROOT%\hbs2mekhq.jar" (
        set "JAR_PATH=%CONVERTER_ROOT%\hbs2mekhq.jar"
    ) else (
        echo Could not find hbs2mekhq.jar. Build it first with: gradlew.bat jar
        pause
        exit /b 1
    )
)

set "MEKHQ_DIR=%MEKHQ_HOME%"
if "%MEKHQ_DIR%"=="" (
    if exist "%CONVERTER_ROOT%\MekHQ.jar" set "MEKHQ_DIR=%CONVERTER_ROOT%"
)
if "%MEKHQ_DIR%"=="" (
    if exist "%CONVERTER_ROOT%\..\MekHQ.jar" (
        for %%I in ("%CONVERTER_ROOT%\..") do set "MEKHQ_DIR=%%~fI"
    )
)
if "%MEKHQ_DIR%"=="" (
    echo MEKHQ_HOME is not set and MekHQ.jar was not found beside this launcher.
    set /p "MEKHQ_DIR=Enter your MekHQ install folder (containing MekHQ.jar): "
)

if not exist "%MEKHQ_DIR%\MekHQ.jar" (
    echo Could not find MekHQ.jar in: "%MEKHQ_DIR%"
    echo Set MEKHQ_HOME to your MekHQ installation directory and try again.
    pause
    exit /b 1
)

set "CP=%JAR_PATH%;%MEKHQ_DIR%\MekHQ.jar"

java -Xmx2g --add-opens java.base/java.util=ALL-UNNAMED --add-opens java.base/java.util.concurrent=ALL-UNNAMED -XX:-UseBASE64Intrinsics -cp "%CP%" io.github.megabrained.converter.HbsToMekHqCli %*
endlocal
