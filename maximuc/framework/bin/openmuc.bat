::BATCH file for windows

@echo off
set BATDIR=%~dp0
set CURRENTDIR=%cd%

if /I "%~1"=="build_openmuc" goto build_openmuc
if /I "%~1"=="update-bundles" goto update_bundles
if /I "%~1"=="start" goto start_openmuc
if "%~1"=="" goto start_openmuc

echo Usage:
echo   openmuc start
echo   openmuc update-bundles
echo   openmuc build_openmuc
exit /b 1

:update_bundles
call "%BATDIR%..\..\gradlew.bat" -b "%BATDIR%..\conf\bundles.conf.gradle" updateBundles --warning-mode all
exit /b %ERRORLEVEL%

:start_openmuc
cd /d "%BATDIR%..\"
set "OPENMUC_PIDS="
for /f "tokens=5" %%P in ('netstat -ano ^| findstr /R /C:":80 .*LISTENING"') do set "OPENMUC_PIDS=%%P"
if defined OPENMUC_PIDS (
    echo OpenMUC HTTP port 80 is already in use. Owning PID: %OPENMUC_PIDS%
    cd /d "%CURRENTDIR%"
    exit /b 0
)
if exist "felix-cache" (
    echo Removing stale Felix cache...
    rmdir /S /Q "felix-cache"
)
set "JAVA_CMD=java"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"
"%JAVA_CMD%" -jar felix\felix.jar
cd /d "%CURRENTDIR%"
exit /b %ERRORLEVEL%

:build_openmuc
cd /d "%BATDIR%..\.."

call gradlew.bat :openmuc-lib-rest1:clean :openmuc-lib-rest1:build -x test
if errorlevel 1 goto fail_restore
copy /Y "build\libs-all\openmuc-lib-rest1-0.20.0.jar" "framework\bundle\"
if errorlevel 1 goto fail_restore

call gradlew.bat :openmuc-server-restws:clean :openmuc-server-restws:build -x test
if errorlevel 1 goto fail_restore
copy /Y "build\libs-all\openmuc-server-restws-0.20.0.jar" "framework\bundle\"
if errorlevel 1 goto fail_restore

call gradlew.bat :openmuc-driver-modbus:clean :openmuc-driver-modbus:build -x test
if errorlevel 1 goto fail_restore
copy /Y "build\libs-all\openmuc-driver-modbus-0.20.0.jar" "framework\bundle\"
if errorlevel 1 goto fail_restore

call gradlew.bat :openmuc-app-simpledemo:clean :openmuc-app-simpledemo:build -x test
if errorlevel 1 goto fail_restore
copy /Y "build\libs-all\openmuc-app-simpledemo-0.20.0.jar" "framework\bundle\"
if errorlevel 1 goto fail_restore

call gradlew.bat :openmuc-lib-mqtt:clean :openmuc-lib-mqtt:build -x test
if errorlevel 1 goto fail_restore
copy /Y "build\libs-all\openmuc-lib-mqtt-0.20.0.jar" "framework\bundle\"
if errorlevel 1 goto fail_restore

call gradlew.bat :openmuc-driver-mqtt:clean :openmuc-driver-mqtt:build -x test
if errorlevel 1 goto fail_restore
copy /Y "build\libs-all\openmuc-driver-mqtt-0.20.0.jar" "framework\bundle\"
if errorlevel 1 goto fail_restore

call gradlew.bat :openmuc-datalogger-mqtt:clean :openmuc-datalogger-mqtt:build -x test
if errorlevel 1 goto fail_restore
copy /Y "build\libs-all\openmuc-datalogger-mqtt-0.20.0.jar" "framework\bundle\"
if errorlevel 1 goto fail_restore

call gradlew.bat :openmuc-webui-maxicom-bms:clean :openmuc-webui-maxicom-bms:build -x test
if errorlevel 1 goto fail_restore
copy /Y "build\libs-all\openmuc-webui-maxicom-bms-0.20.0.jar" "framework\bundle\"
if errorlevel 1 goto fail_restore

call gradlew.bat :openmuc-webui-base:clean :openmuc-webui-base:build -x test
if errorlevel 1 goto fail_restore
copy /Y "build\libs-all\openmuc-webui-base-0.20.0.jar" "framework\bundle\"
if errorlevel 1 goto fail_restore

call gradlew.bat :openmuc-datalogger-sql:clean :openmuc-datalogger-sql:build -x test
if errorlevel 1 goto fail_restore
copy /Y "build\libs-all\openmuc-datalogger-sql-0.20.0.jar" "framework\bundle\"
if errorlevel 1 goto fail_restore

cd /d "%CURRENTDIR%"
exit /b 0

:fail_restore
cd /d "%CURRENTDIR%"

:fail
exit /b 1
