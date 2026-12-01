@REM ----------------------------------------------------------------------------
@REM Maven Start Up Batch script
@REM ----------------------------------------------------------------------------
@IF "%DEBUG%" == "" @ECHO OFF
@SETLOCAL

SET ERROR_CODE=0

@REM Set the maven home
SET "MAVEN_PROJECTBASEDIR=%~dp0"
IF NOT "%MAVEN_PROJECTBASEDIR:~-1%"=="\" SET "MAVEN_PROJECTBASEDIR=%MAVEN_PROJECTBASEDIR%\"

SET "WRAPPER_JAR=%MAVEN_PROJECTBASEDIR%.mvn\wrapper\maven-wrapper.jar"
SET "WRAPPER_PROPERTIES=%MAVEN_PROJECTBASEDIR%.mvn\wrapper\maven-wrapper.properties"

SET "MVN_DIR=%USERPROFILE%\.m2\wrapper\dists\apache-maven-3.9.9\bin"
SET "MVN_CMD=%MVN_DIR%\mvn.cmd"

IF EXIST "%MVN_CMD%" (
    "%MVN_CMD%" %*
    EXIT /B %ERRORLEVEL%
)

powershell -NoProfile -ExecutionPolicy Bypass -Command "& { [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; $zip = Join-Path $env:TEMP 'apache-maven-3.9.9-bin.zip'; $dest = Join-Path $env:USERPROFILE '.m2\wrapper\dists'; if (!(Test-Path $dest)) { New-Item -ItemType Directory -Path $dest -Force | Out-Null }; Write-Host 'Downloading Apache Maven 3.9.9...'; Invoke-WebRequest -Uri 'https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.9/apache-maven-3.9.9-bin.zip' -OutFile $zip; Expand-Archive -Path $zip -DestinationPath $dest -Force; Remove-Item $zip -Force; }"

IF EXIST "%MVN_CMD%" (
    "%MVN_CMD%" %*
    EXIT /B %ERRORLEVEL%
)

echo Failed to download and run Maven. Please install Maven or check your internet connection.
exit /b 1
