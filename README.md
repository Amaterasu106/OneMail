# One Mail (Android Native — Kotlin + Jetpack Compose + Material 3 Expressive)

**One Mail** is a production-ready, offline-first native Android email client built in Kotlin and Jetpack Compose (`androidx.compose.material3:material3:1.5.0+`), supporting **Gmail**, **Outlook / Hotmail / Microsoft 365**, **Apple iCloud Mail**, **Yahoo Mail**, **Zoho Mail**, and **Custom IMAP/SMTP** domains—with zero hardcoded dummy emails or placeholder data.

---

## Screenshots

| Organic Tonal (Sage) | Organic Tonal (Lavender) | Thread Reader |
| :---: | :---: | :---: |
| ![Organic Sage](screenshots/01-inbox-organic-sage.jpg) | ![Organic Lavender](screenshots/02-inbox-organic-lavender.jpg) | ![Thread Reader](screenshots/05-thread-reader.jpg) |

| Mono M3E (Light) | Mono M3E (Dark) | Connect Any Provider |
| :---: | :---: | :---: |
| ![Mono Light](screenshots/03-inbox-mono-light.jpg) | ![Mono Dark](screenshots/04-inbox-mono-dark.jpg) | ![Providers](screenshots/06-providers-connect.png) |

---

## Features

- **Universal Multi-Provider Engine**
  - **Gmail:** AppAuth-Android OAuth 2.0 PKCE via Chrome Custom Tabs + Gmail REST API (`gmail.modify`, `gmail.compose`, `email`, `profile`), automatic token refresh, labels, threads, attachments, RFC 2822 MIME sending.
  - **Outlook / Hotmail / Microsoft 365:** AppAuth-Android OAuth 2.0 PKCE + Microsoft Graph API (`offline_access`, `Mail.ReadWrite`, `Mail.Send`, `User.Read`).
  - **Apple iCloud, Yahoo, Zoho & Custom IMAP/SMTP:** Jakarta Mail (`angus-mail`) with one-click presets, region selector for Zoho (`.com`, `.in`, `.eu`), inline App-Specific Password help, and **Test Connection** verification before saving.
- **Dual Switchable UI Themes (Live Toggle)**
  - **Organic Tonal (Default):** Warm tonal canvas with an asymmetric top-left concave circular cutout displaying the 3D ribbon **One Mail** logo + account badge, selectable **6 Accent Palettes** (`Sage`, `Ocean Blue`, `Terracotta`, `Lavender`, `Warm Amber`, `Slate`), elevated tonal message cards, floating capsule fetch toaster, and a customizable floating pill bottom bar + detached circular `+` Compose FAB.
  - **Mono M3E:** Deep Black `#000000` header with account quick strip, monochrome tonal cards, bottom thumb action dock, and a customizable sliding concave curved-notch bottom bar (`Inbox`, `Starred`, `Sent`, `Archive`, `Drafts`).
- **Deep Customization & Per-Account Profiles**
  - Customize **Text Size (`12sp`–`20sp`)**, **Font Family** (`Sans`, `Rounded`, `Serif`, `Mono`), **Card Corner Radius (`10dp`–`32dp`)**, **List Density**, **Light/Dark/System**, **RTL**, **Bottom Bar Buttons (Add/Remove)**, and **Offline Sync Cache Window (`7d`–`180d`)**.
  - Tune settings per connected email account and use **Apply Selected / Apply to All** to copy one account's profile across others.
  - **Thumb-First Ergonomics:** Crucial Compose (`Send`, `Attach`, `Draft`, `Back`), Reader (`Back`, `Star`, `Archive`, `Trash`, `Reply`), and Inbox navigation controls all sit cleanly in the bottom thumb zone.
- **Offline-First Speed & Security**
  - **Instant Local Room Cache (Mono Mail-style speed):** Caches your selected window (`7d–180d`) locally in indexed Room tables with background IMAP `IDLE`, periodic body hydration, and live capsule sync feedback (`SyncCapsuleToast`).
  - **54% Deliberate Swipe Guard:** Requires an intentional swipe + haptic detent before triggering Archive/Trash, preventing accidental swipes while scrolling.
  - **Android Keystore + `EncryptedSharedPreferences`** (`AES256_GCM` / `AES256_SIV`) for OAuth refresh tokens and IMAP/SMTP passwords, plus strict TLS 1.2/1.3 hostname verification.
  - **Jsoup HTML Sanitization + Spy-Pixel Blocker + Restricted `WebView`:** Strips `1x1` / hidden external tracking pixels, disables JavaScript, preserves clean email styling, and supports remote image blocking.
  - **WorkManager** periodic background sync with per-account Android notification channels and Quiet Hours.
  - **`mailto:` Default Email App** intent-filter support.
  - **Creator & Support:** Built by [Amaterasu106](https://github.com/Amaterasu106) ([Buy Me a Coffee](https://buymeacoffee.com/amaterasu_106)).

---

## Setup Instructions

### 1. Google Cloud Console (Gmail OAuth 2.0 Android Client ID)
1. Open [Google Cloud Console](https://console.cloud.google.com/) and create/select a project.
2. Go to **APIs & Services → Library** and enable the **Gmail API**.
3. Configure **OAuth consent screen** (External or Internal) and add scopes:
   - `https://www.googleapis.com/auth/gmail.modify`
   - `https://www.googleapis.com/auth/gmail.compose`
   - `email`, `profile`
4. Go to **Credentials → Create Credentials → OAuth client ID**:
   - Application type: **Android** (or **iOS/Custom URI** if using `onemail://oauth2redirect`, see note below).
   - Package name: `com.onemail.app`
   - Get your debug/release **SHA-1** fingerprint:
     ```bash
     keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android
     ```
   - Note: Google's Android OAuth Client uses your reverse client ID scheme (e.g. `com.googleusercontent.apps.<CLIENT_ID_PREFIX>:/oauth2redirect`), or you can configure `ONEMAIL_OAUTH_SCHEME` in `local.properties` so `AndroidManifest.xml` and `BuildConfig.OAUTH_REDIRECT_URI` match your Google/Microsoft redirect scheme.
5. Add to `local.properties` at the project root:
   ```properties
   GOOGLE_CLIENT_ID=your_google_client_id.apps.googleusercontent.com
   ```

### 2. Microsoft Entra ID (Azure AD — Outlook / Hotmail / Microsoft 365)
1. Open [Microsoft Entra Admin Center](https://entra.microsoft.com/) → **App registrations → New registration**.
2. Name: `One Mail`
3. Supported account types: **Accounts in any organizational directory and personal Microsoft accounts**.
4. Redirect URI: **Public client/native (mobile & desktop)** → `onemail://oauth2redirect`.
5. Under **API permissions → Add a permission → Microsoft Graph → Delegated permissions**, add:
   - `offline_access`
   - `Mail.ReadWrite`
   - `Mail.Send`
   - `User.Read`
6. Copy the **Application (client) ID** and add it to `local.properties`:
   ```properties
   MICROSOFT_CLIENT_ID=your_microsoft_client_id
   MICROSOFT_TENANT_ID=common
   ONEMAIL_OAUTH_SCHEME=onemail
   ```

### 3. Apple iCloud Mail (App-Specific Password)
1. Sign in at [account.apple.com](https://account.apple.com).
2. Open **Sign-In and Security → App-Specific Passwords**.
3. Generate a password labeled **One Mail**.
4. In One Mail → **Add Account → Apple iCloud Mail** (`imap.mail.me.com:993` SSL/TLS, `smtp.mail.me.com:587` STARTTLS), enter your iCloud email and the App-Specific Password.

---

## Building Debug & Signed Release APK

### Build Debug APK & Run Unit Tests
```bash
./gradlew assembleDebug testDebugUnitTest
```

### Build Play Store App Bundle (.aab) & Signed Release APK
1. Create a release keystore (if you do not already have one):
   ```bash
   keytool -genkeypair -v -keystore onemail-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias onemail
   ```
2. Create `keystore.properties` in the project root (gitignored):
   ```properties
   storeFile=onemail-release.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=onemail
   keyPassword=YOUR_KEY_PASSWORD
   ```
3. Build a Play Store Android App Bundle (`.aab`) or Release APK with R8 shrinking enabled:
   ```bash
   ./gradlew bundleRelease
   ./gradlew assembleRelease
   ```
   Outputs are generated under `app/build/outputs/bundle/release/` and `app/build/outputs/apk/release/`.

### Set One Mail as Default Email App
After installing on an Android device, navigate to **Settings → Apps → Default apps → Email** and choose **One Mail**. Any `mailto:` link will now open One Mail's Compose screen directly.
