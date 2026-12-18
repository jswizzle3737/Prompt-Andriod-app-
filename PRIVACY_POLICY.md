# Privacy Policy for PromptOptimizer

**Effective Date:** December 18, 2026  
**Package Name:** `com.aistudio.promptoptimizer.qxvmkp`

PromptOptimizer is a local-first Android application designed to help users refine prompts and draft replies without third-party tracking, advertising SDKs, or behavioral analytics.

## 1. Data Stored on Your Device
All application data is stored locally on your device:
- **Prompt Library, History, Project Memory, and Custom Frameworks:** Stored in a local Room SQLite database (`prompt_optimizer_v1.db`) and excluded from Android cloud backups (`allowBackup` exclusions configured in `backup_rules.xml` and `data_extraction_rules.xml`).
- **API Keys:** Optional AI provider API keys entered in **Settings → Engine & AI Providers** are encrypted using the hardware-backed **Android Keystore** (`AES/GCM/NoPadding`) inside `keystore_api_vault.bin` and are excluded from cloud backups and device transfers.
- **Backups:** Optional JSON export/import bundles are created only when you explicitly choose a destination via Android's Storage Access Framework (SAF), with optional PBKDF2 + AES-256-GCM passphrase encryption.

## 2. Network Requests & Third-Party AI Providers
- **Offline Engine:** By default, PromptOptimizer runs 100% offline on your device and sends no prompt text over the network.
- **Optional Cloud Providers:** If you explicitly select an external provider (Google Gemini, OpenAI, Anthropic Claude, OpenRouter, or a local FreeLLMAPI gateway) and provide your own API key or endpoint, your prompt text and any non-private Project Memory excerpts you explicitly attach are transmitted directly from your device to that provider's API over HTTPS (or localhost/10.0.2.2 for local gateways).
- **Secret & PII Guard:** When enabled (on by default), PromptOptimizer automatically masks detected credentials and personally identifiable information before sending requests to external providers.
- **Provider Policies:** Any data sent to an external AI provider you configure is governed by that provider's privacy policy and terms of service.

## 3. Permissions
PromptOptimizer requests only `android.permission.INTERNET` for optional user-configured AI provider API calls. It does not access contacts, location, camera, microphone recordings directly (voice dictation delegates to the system speech recognizer intent), or background device identifiers.

## 4. Data Deletion
You can clear prompt history, delete library entries, delete Project Memory items, or clear provider API keys inside the app at any time, or uninstall the app to remove all locally stored data.

## 5. Contact
For privacy questions or support, please open an issue on the project repository:  
https://github.com/jswizzle3737/Prompt-Andriod-app-
