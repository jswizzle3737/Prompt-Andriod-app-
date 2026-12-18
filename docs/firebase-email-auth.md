# Firebase setup: email and password sign-in

The app uses Firebase Authentication and Firestore in project `hjhkh-00b2cd`.

## 1. Register the Android app and add `google-services.json`

The build applies the Google Services plugin, so it needs `app/google-services.json`, which is not in the repo. With the Firebase CLI signed in to your account:

```bash
firebase apps:list ANDROID --project hjhkh-00b2cd
# if com.aistudio.promptoptimizer.qxvmkp is not listed:
firebase apps:create ANDROID "PromptOptimizer Android" --package-name com.aistudio.promptoptimizer.qxvmkp --project hjhkh-00b2cd
firebase apps:sdkconfig ANDROID <APP_ID> --project hjhkh-00b2cd > app/google-services.json
```

Or in the console: Project settings → Your apps → Add app → Android, package `com.aistudio.promptoptimizer.qxvmkp`, then download `google-services.json` into `app/`.

`google-services.json` holds public client identifiers, not secrets, but keep any service-account key out of the repo.

Google sign-in also needs your SHA-1 and SHA-256 signing fingerprints added to the Android app in Project settings (`./gradlew signingReport`), and a fresh `google-services.json` afterwards.

## 2. Turn on Email/Password

Firebase console → Authentication → Sign-in method → Email/Password → Enable. Until then sign-in fails with "Email and password sign-in is turned off".

## How it works

- `app/src/main/java/com/example/firebase/EmailAuthHelper.kt`: sign in, create account (sets display name and sends a verification email), password reset, resend and check verification, and plain-language error messages.
- `AuthScreen.kt`: email and password form with Create account / Forgot password, a verification step, and Continue with Google.
- `MainActivity.kt`: the app opens only after sign-in, and email/password accounts must verify their address first. Google accounts are already verified.
- Firestore data stays under `users/{uid}`; `firestore.rules` allows each user to read and write only their own documents.
