# Android app

This is an experimental native Android implementation of PDF Grammar Corrector. It extracts selectable PDF text, checks it with the embedded English LanguageTool engine, and saves a clean, reflowed PDF. Processing is intended to stay on-device; the merged Android manifest removes the `INTERNET` permission.

**Known issue:** the current LanguageTool runtime fails while activating its grammar rules on Android because its XML rule parser uses a SAX feature that Android's parser does not support. The correction flow is not working yet; do not publish this build to Google Play.

## Build

1. Install Android Studio and accept the Android SDK licenses in its setup wizard.
2. Open this `android` folder as a project in Android Studio.
3. Allow Gradle sync and install Android SDK Platform 36 when prompted.
4. Run the `app` configuration on an Android 8.0+ device or emulator.
5. To build a debug APK from PowerShell after SDK setup, run `.\gradlew.bat :app:assembleDebug`.
6. To create a Play upload, select **Build > Generate Signed Bundle / APK > Android App Bundle**. Create a new upload key and keep it private and backed up; do not commit it.

The app uses Java 17, Android Gradle Plugin 8.13.2, LanguageTool 6.8, and PDFBox-Android 2.0.27.0. The embedded grammar rules increase the download size compared with a basic PDF viewer; review the generated bundle size before release.

## Google Play release

Publishing requires a Google Play Console developer account and the app owner to complete account verification, store listing, content rating, data-safety, and testing requirements. Use Play App Signing and upload the signed AAB through Play Console. The app does not request network access or upload PDFs.

LanguageTool is licensed under LGPL-2.1. Preserve its license and provide the corresponding source and notices for the exact release dependencies when distributing the app. Review all transitive dependency licenses before publishing.
