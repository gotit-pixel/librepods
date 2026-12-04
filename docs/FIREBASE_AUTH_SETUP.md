# NimblePods Firebase Authentication setup

NimblePods supports Google sign-in and email/password accounts through Firebase Authentication. Authentication is required before app onboarding and device controls are shown.

## Configure Firebase

1. Use the Firebase project `nimblepods` and Android app `in.org.gotit.nimblepods` (App ID `1:141602120345:android:776da4e15c1f4385550e08`).
2. Firebase Authentication has **Google** and **Email/Password** sign-in enabled. Google sign-in uses the Web client ID, not the Android client ID.
3. The upload certificate SHA-1 and SHA-256 fingerprints are registered in Firebase. Add the Play App Signing and debug fingerprints too, if builds signed with those certificates are used.
4. Supply the Firebase config values to Gradle. They can be placed in `android/local.properties` for a local build or configured as environment variables in CI. Do not commit `local.properties` or CI secret values.

```properties
firebaseApiKey=YOUR_FIREBASE_WEB_API_KEY
firebaseApplicationId=YOUR_FIREBASE_ANDROID_APP_ID
firebaseProjectId=YOUR_FIREBASE_PROJECT_ID
firebaseSenderId=YOUR_FIREBASE_SENDER_ID
googleWebClientId=YOUR_WEB_OAUTH_CLIENT_ID
```

For GitHub Actions builds, add repository Actions secrets named `FIREBASE_API_KEY`, `FIREBASE_APP_ID`, `FIREBASE_PROJECT_ID`, `FIREBASE_SENDER_ID`, and `GOOGLE_WEB_CLIENT_ID`. The sender ID is optional for Authentication, but is supplied as part of Firebase project configuration when available. The release workflows require the other four values and inject them into the build without printing them.

Firebase's API key identifies the project; it is not an authentication credential. Restrict it in Google Cloud to the APIs and Android package/certificate where supported. Never put private service-account credentials in the Android app.

## Build

After configuring the values, build the Play release with:

```shell
cd android
./gradlew :app:bundlePlayRelease
```

The app can compile without Firebase values, but it will show a setup message at launch and will not open the app until Firebase is configured. Google sign-in additionally requires the Web OAuth client ID. Password reset emails are sent by Firebase and require the Email/Password provider to be enabled.

Before Play release, update the privacy policy and Play Console Data safety answers to disclose Firebase Authentication and the user data it processes.

The app has an in-app **Delete account** action that deletes the Firebase Authentication user. Before Play submission, also publish a NimblePods account-deletion page on the developer website and enter its URL in Play Console's account-deletion field. The public page must clearly identify NimblePods and explain how a user can request deletion outside the app.
