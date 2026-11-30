@echo off
echo ========================================================
echo   Compilando DashX360 Android APK (Xbox 360 Blades)
echo ========================================================

if exist gradlew.bat (
    call gradlew.bat assembleDebug
) else (
    echo Gradle Wrapper nao encontrado. Abra a pasta no Android Studio para compilar.
)

pause
