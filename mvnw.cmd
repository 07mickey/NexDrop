@REM ----------------------------------------------------------------------------
@REM Apache Maven Wrapper Startup Batch Script for Windows
@REM ----------------------------------------------------------------------------

@IF "%DEBUG%" == "" @ECHO OFF
@SETLOCAL

SET "WRAPPER_DIR=%~dp0\.mvn\wrapper"
SET "WRAPPER_PROPERTIES_FILE=%WRAPPER_DIR%\maven-wrapper.properties"

SET "DISTRIBUTION_URL=https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.9/apache-maven-3.9.9-bin.zip"

IF EXIST "%WRAPPER_PROPERTIES_FILE%" (
    FOR /F "tokens=1,* delims==" %%A IN ('FINDSTR /R "^distributionUrl=" "%WRAPPER_PROPERTIES_FILE%"') DO (
        SET "DISTRIBUTION_URL=%%B"
    )
)

IF "%MAVEN_USER_HOME%"=="" (
    SET "MAVEN_USER_HOME=%USERPROFILE%\.m2"
)
SET "MAVEN_HOME=%MAVEN_USER_HOME%\wrapper\dists\apache-maven-3.9.9"

IF NOT EXIST "%MAVEN_HOME%\bin\mvn.cmd" (
    ECHO Downloading Maven from %DISTRIBUTION_URL% ...
    powershell -Command "[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; (New-Object Net.WebClient).DownloadFile('%DISTRIBUTION_URL%', '%TEMP%\mvn.zip'); Expand-Archive -Path '%TEMP%\mvn.zip' -DestinationPath '%MAVEN_USER_HOME%\wrapper\dists'; Remove-Item '%TEMP%\mvn.zip'"
)

"%MAVEN_HOME%\bin\mvn.cmd" %*

