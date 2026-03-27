@echo off

rem you will have to change this
set KEYSTORE_PATH=d:\src\keystore.jks

rem BUILD_TOOLS matches 'buildToolsVersion' in app\build.gradle
set BUILD_TOOLS=C:\Users\mappy\AppData\Local\Android\Sdk\build-tools\30.0.3

set JRE_PATH=C:\Program Files\Android\Android Studio\jre\bin\

set APK_PATH=app\build\outputs\apk\release

echo "Build release executable"
call gradlew assembleRelease
if %errorlevel% neq 0 exit /b %errorlevel%

echo "ZipAlign"
del %APK_PATH%\app-release-aligned.apk
"%BUILD_TOOLS%\zipalign.exe" -v -p 4 %APK_PATH%\app-release-unsigned.apk %APK_PATH%\app-release-aligned.apk
if %errorlevel% neq 0 exit /b %errorlevel%

echo "Sign"
rem https://developer.android.com/studio/publish/app-signing
rem does eventually tell you how to avoid including your secrets in your gradle files
rem this will prompt you to enter the keystore password
call "%BUILD_TOOLS%\apksigner.bat" sign --ks %KEYSTORE_PATH% --out %APK_PATH%\app-release.apk %APK_PATH%\app-release-aligned.apk
if %errorlevel% neq 0 exit /b %errorlevel%

echo "Verify"
"%JRE_PATH%\keytool.exe" --printcert -jarfile %APK_PATH%\app-release.apk
