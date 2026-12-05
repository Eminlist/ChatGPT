# Bakcell Number Finder

Android application for searching number lists stored in the public GitHub repository `Eminlist/Bakcell`.

## Current app features
- Loads JSON files under `Number/` from the repository's `main` branch.
- Reads string arrays and objects containing `number`, `phone`, or `msisdn`.
- Infers category and price from the JSON filename; `Simple` defaults to 3 AZN.
- Searches digit sequences from 2 digits, or searches by digit composition (order-independent).
- Removes duplicate numbers from results.
- Sorts by price ascending/descending or number.
- Adds results progressively while scrolling.
- Lets the user mark a number as sold locally on that device (stored in app preferences).
- Opens the official Bakcell number-sale page for manual availability verification.

## Important limitations
- Search results are database matches, **not proof of current availability**. The app does not bypass or automate Bakcell's website. Users must verify availability on Bakcell's official page.
- Marking a number as sold currently hides it only on that device. It does not delete the number from GitHub. Remote deletion needs a secure authenticated backend; a GitHub token must never be embedded in an APK.
- The app reads the public `Eminlist/Bakcell` repository anonymously. If it is private, GitHub will deny access.
- Only JSON files under `Number/` are currently imported. Other folders are not included.

## Build
A push to `main` or a manual workflow run triggers **Build Android APK**. The workflow compiles `app-debug.apk` and uploads it as the `Bakcell-Number-Finder-debug` artifact.
