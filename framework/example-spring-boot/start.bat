@echo off
rem Licensed to the Apache Software Foundation (ASF) under one or more
rem contributor license agreements. See the NOTICE file distributed with
rem this work for additional information regarding copyright ownership.
rem The ASF licenses this file to You under the Apache License, Version 2.0
rem (the "License"); you may not use this file except in compliance with
rem the License. You may obtain a copy of the License at
rem
rem http://www.apache.org/licenses/LICENSE-2.0
rem
rem Unless required by applicable law or agreed to in writing, software
rem distributed under the License is distributed on an "AS IS" BASIS,
rem WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
rem See the License for the specific language governing permissions and
rem limitations under the License.

setlocal
set "SCRIPT_DIR=%~dp0"
if "%SCRIPT_DIR:~-1%"=="\" set "SCRIPT_DIR=%SCRIPT_DIR:~0,-1%"

if defined JAVA_HOME (
  set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"
) else (
  set "JAVA_CMD=java"
)

set "WAR_FILE=%SCRIPT_DIR%\..\spring-boot-app\mcf-spring-boot-app.war"
if not exist "%WAR_FILE%" set "WAR_FILE=%SCRIPT_DIR%\..\web\war\mcf-spring-boot-app.war"

if not exist "%WAR_FILE%" (
  echo Error: mcf-spring-boot-app.war not found in ..\spring-boot-app or ..\web\war.
  exit /b 1
)

if not defined MCF_JAVA_OPTS set "MCF_JAVA_OPTS=-Xms256m -Xmx1024m"

echo Starting Apache ManifoldCF (Spring Boot) from %SCRIPT_DIR% ...
"%JAVA_CMD%" --enable-preview %MCF_JAVA_OPTS% ^
  "-Dorg.apache.manifoldcf.configfile=%SCRIPT_DIR%\properties.xml" ^
  "-Dorg.apache.manifoldcf.logconfigfile=%SCRIPT_DIR%\logging.xml" ^
  -jar "%WAR_FILE%" ^
  "--manifoldcf.home=%SCRIPT_DIR%" ^
  "--spring.config.additional-location=optional:file:%SCRIPT_DIR%\application.properties" ^
  %*
endlocal
