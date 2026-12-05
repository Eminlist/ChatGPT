# Bakcell Number Finder

Android app for searching JSON number files in the private `Eminlist/Bakcell` repository.

## GitHub sign-in
On first launch, create a fine-grained personal access token in GitHub and enter it directly in the app. Select only the `Bakcell` repository and grant **Contents: Read-only** access. The app encrypts the token on-device using Android Keystore (AES-GCM); it is not embedded in the APK and must never be sent in chat.

## Features
- Reads JSON files under `Number/` from the `main` branch.
- Searches number fragments (2+ digits) and digit composition.
- Deduplicates results, infers category/price from filenames, sorts, and progressively renders results.
- Keeps locally marked sold numbers hidden on that device.
- Opens Bakcell's official number-sale page for manual availability checks.

## Limitations
- A matching database entry is not proof that Bakcell currently offers the number.
- Sold marking is currently local-only; it does not delete entries from the GitHub repository.
- Automated live availability verification is not implemented.
- The token currently needs read-only Contents permission for loading the private repository.

## Build
Pushes to `main` trigger the **Build Android APK** GitHub Actions workflow. Download the `Bakcell-Number-Finder-debug` artifact after a successful run.
