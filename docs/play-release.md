# Google Play release procedure

## Existing application identity
- Application ID: `com.aistudio.promptoptimizer.qxvmkp`
- Namespace: `com.example`
- Firebase project: `prompt-e0dc6`
- Current version: 3.1.0 (versionCode 5). Play requires a higher versionCode for every new upload; bump it before each release build.
- Android SDK target: 36.

An unsigned AAB causes Play's HTTP 403 "All uploaded bundles must be signed".
This does not establish a permissions or version conflict.

## Upload key
Check the correct app's Play Console > App integrity first. If an upload certificate already exists, reuse its corresponding private key or request an official upload-key reset. Never substitute a debug key.
For an unpublished app without an established upload key, generate a dedicated RSA upload key on your trusted device and keep an encrypted offline backup. Google Play App Signing can manage the separate app-signing key.

Example (interactive prompts; do not put passwords in shell history):
```sh
keytool -genkeypair -v -keystore promptoptimizer-upload.jks -storetype JKS \
  -keyalg RSA -keysize 2048 -validity 10000 -alias promptoptimizer-upload
keytool -list -v -keystore promptoptimizer-upload.jks -alias promptoptimizer-upload
```

## GitHub Actions
Add repository Actions secrets via Settings > Secrets and variables > Actions:
- RELEASE_KEYSTORE_BASE64: base64 of the actual upload keystore (not a certificate).
- RELEASE_KEYSTORE_PASSWORD
- RELEASE_KEY_ALIAS
- RELEASE_KEY_PASSWORD

Never post or commit these values or upload key material to Play Console. The workflow reconstructs the file in the runner's temporary directory and removes it after signing. The signed bundle workflow is manual, main-branch only, requires successful verification, and rejects missing secrets or a mismatching certificate.

## Automatic upload to internal testing
If the secret `PLAY_SERVICE_ACCOUNT_JSON` is set, the signed bundle job also uploads the bundle and rolls it out to the internal testing track. Without it, the step is skipped. One-time setup:
1. The first bundle must be uploaded by hand in Play Console (Google Play API requirement).
2. Google Cloud Console: create a service account, then create a JSON key for it.
3. Enable the Google Play Android Developer API in the same Google Cloud project.
4. Play Console > Users and permissions > Invite new users: add the service account email. Grant it access to this app with release permissions for testing tracks.
5. GitHub: add the whole JSON file as the Actions secret `PLAY_SERVICE_ACCOUNT_JSON`.

Each run needs a versionCode Play has not seen; otherwise the upload step fails after the artifact is saved. Production releases stay manual.

The Android verification job runs on PRs and main pushes; when successful a debug APK is retained for installation testing. After merge and configuring secrets, manually dispatch Android verification and signed Play bundle on main. Download the signed Play bundle artifact, check the certificate fingerprint against the intended Play upload certificate, then upload app-release.aab to the correct app's internal testing release. The archive includes a signature verification record and SHA256 digest.

## Store checklist
- Verify app ownership and registered package ID before creating a new app record or uploading.
- Internal test, install from Play, test local/offline and network/provider flows; complete device/widget/share/quick tile smoke tests.
- Verify actual source/binary data flows (including provider requests, OS backup, optional cloud services) before completing Data safety, privacy policy, account deletion, or app access declarations. Do not publish claims about Firebase until authentication/data handling are implemented and tested.
- Prepare listing title, descriptions, screenshots, icon, feature graphic, developer contact and content rating.
- Complete any personal developer account verification and closed-testing eligibility requirements shown by Play.
- Submit for production review only after required gates pass; do not infer publication from an upload or review submission.
