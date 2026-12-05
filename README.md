# Bakcell Number Finder (Android)

Android app for searching the JSON number collection maintained in `Eminlist/Bakcell`.

## Build APK
Every push to `main`, or a manual run from **Actions → Build Android APK → Run workflow**, builds a debug APK. Download the artifact named `Bakcell-Number-Finder-debug` from the completed run.

## MVP features
- Search by a digit sequence (2+ digits), regardless of its position.
- Optional digit-composition search (same digit counts, order independent).
- Category and price are inferred from the JSON filename; Simple numbers default to 3 AZN.
- Results are read from the database only; the app does not invent numbers.
- Opens the official Bakcell number-sale page for a manual availability check.

## Data access limitation
The app currently reads `Eminlist/Bakcell` through GitHub's public API and raw file URLs. If that repository is private, the Android app cannot download its JSON anonymously and will show a data-access error. Never place a personal access token in the APK. A secure server-side endpoint or an intentionally public read-only data mirror is needed for private-source access.

## Availability limitation
A database match is not proof that Bakcell still offers the number. Automated live availability verification is not implemented yet; the app does not label matches as confirmed available.

## Local build
Requires JDK 17, Android SDK 35, Gradle 8.9: `gradle assembleDebug`.
