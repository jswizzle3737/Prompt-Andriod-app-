# Optional Firebase sign-in

PromptOptimizer works offline without an account. The Account section in Settings supports Firebase email/password and Google sign-in when Firebase is configured. Signing in does not enable cloud sync: prompts, memory, and provider keys remain on the device.

To configure sign-in for the Android package `com.aistudio.promptoptimizer.qxvmkp`:

1. Register the Android app in your Firebase project and put its downloaded `google-services.json` at `app/google-services.json`. This local file is ignored by Git. Builds without it continue to work offline and show that sign-in is unavailable.
2. Enable Email/Password and Google in Firebase Authentication's sign-in methods. For Google sign-in, configure the Android signing SHA-1 and SHA-256 fingerprints in Firebase and download an updated configuration file containing the web OAuth client.
3. Rebuild and install the app. In Settings, open Account to sign in or create an account. New email/password accounts receive a verification link; the account dialog also provides resend and verification controls. The reset link is available from the sign-in form.

Do not add service-account credentials or private signing keys to the app or repository. Configuration is per build; adding the JSON to a device after installation cannot configure an existing APK.
