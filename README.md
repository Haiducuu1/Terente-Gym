# Terente Gym — Motion Lab

Aplicație Android nativă în română, CameraX și ML Kit Pose Detection Accurate. Șase exerciții: genuflexiuni, flotări, deadlift, flexii biceps, fandări și împins deasupra capului. Numărare, schelet live, scor 0–100, feedback vocal opțional și istoric local. Imaginile sunt procesate pe telefon.

## Utilizare
Așază telefonul stabil, din lateral, cu un singur sportiv în cadru. Selectează exercițiul, apasă START și acordă acces la cameră. Începe din poziția extinsă (brațele sus pentru overhead press). Salvează setul pentru istoric. Scorurile sunt euristici experimentale, nu garanții de siguranță. Nu detectează curbura lombară, greutatea, poziția barei sau durerea. Nu forța mișcarea pentru a crește scorul. Nu înlocuiește un antrenor.

## Build
JDK 17, Gradle 8.9, Android SDK 35. Rulează `bash tests/run.sh` și `gradle :app:assembleDebug`. APK debug: app/build/outputs/apk/debug/app-debug.apk. GitHub Actions poate compila și publica APK-ul. Testarea pe telefon rămâne necesară.
