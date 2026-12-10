@REM ----------------------------------------------------------------------------
@REM Licensed to the Apache Software Foundation (ASF) under one
@REM or more contributor license agreements.  See the NOTICE file
@REM distributed with this work for additional information
@REM regarding copyright ownership.  The ASF licenses this file
@REM to you under the Apache License, Version 2.0 (the
@REM "License"); you may not use this file except in compliance
@REM with the License.  You may obtain a copy of the License at
@REM
@REM    http://www.apache.org/licenses/LICENSE-2.0
@REM
@REM Unless required by applicable law or agreed to in writing,
@REM software distributed under the License is distributed on an
@REM "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
@REM KIND, either express or implied.  See the License for the
@REM specific language governing permissions and limitations
@REM under the License.
@REM ----------------------------------------------------------------------------
@echo off
setlocal

set "WRAPPER_DIR=%~dp0.mvn\wrapper"
set "PROPS_FILE=%WRAPPER_DIR%\maven-wrapper.properties"

if not exist "%PROPS_FILE%" (
  echo Cannot find %PROPS_FILE%
  exit /b 1
)

for /f "usebackq tokens=1,* delims==" %%A in ("%PROPS_FILE%") do (
  if "%%A"=="distributionUrl" set "DIST_URL=%%B"
)

if "%DIST_URL%"=="" (
  echo distributionUrl not found in %PROPS_FILE%
  exit /b 1
)

for %%F in ("%DIST_URL%") do set "DIST_ZIP=%%~nxF"
set "DIST_NAME=%DIST_ZIP:-bin.zip=%"
set "M2_HOME_WRAPPER=%USERPROFILE%\.m2\wrapper\dists\%DIST_NAME%"
set "MVN_BIN=%M2_HOME_WRAPPER%\%DIST_NAME%\bin\mvn.cmd"

if not exist "%MVN_BIN%" (
  echo Downloading %DIST_URL%...
  powershell -NoProfile -ExecutionPolicy Bypass -Command ^
    "$ProgressPreference='SilentlyContinue'; New-Item -ItemType Directory -Force -Path '%M2_HOME_WRAPPER%' | Out-Null; $zip='%M2_HOME_WRAPPER%\%DIST_ZIP%'; Invoke-WebRequest -Uri '%DIST_URL%' -OutFile $zip; Expand-Archive -Path $zip -DestinationPath '%M2_HOME_WRAPPER%' -Force; Remove-Item $zip -Force"
  if errorlevel 1 (
    echo Failed to download Apache Maven distribution.
    exit /b 1
  )
)

call "%MVN_BIN%" %*
exit /b %ERRORLEVEL%
