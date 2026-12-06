# CallReel — Google Play Store Launch & Listing Kit

Everything you need to create, configure, and submit **CallReel** (`io.github.fluxism.callreel`) on Google Play Console — copy-paste ready.

> **License Reminder (GPLv3 Section 7, Term 2):** Per [LICENSE](LICENSE), do **not** use the upstream project's name, its author's name, or its logo in Google Play Store listings or marketing copy. All copy below already follows this rule. Full upstream attribution remains inside the app (*Settings → About*) and in `README.md` as required.

---

## 1. Pricing & Monetization Strategy

### Subscription Model: Free + CallReel Plus (`$19.99/yr`) + CallReel Pro (`$29.99/yr`)
- **Store Listing Price:** **Free** (Contains in-app purchases / subscriptions)
- **Free Tier (`$0`):** Full audio & video call recording up to **1 hour per day** (paused time excluded; resets daily at midnight). With 30s remaining a gentle toast warns; when the daily 1-hour allowance is reached, the recording stops cleanly and **saves the complete clip**, followed by a notification offering one-tap upgrade.
- **CallReel Plus (`callreel_plus_yearly`):** **`$19.99/yr` USD annual subscription** — unlocks **unlimited audio & video recording duration** and **Save to Google Drive** (automatic post-call backup & manual uploads).
- **CallReel Pro (`callreel_pro_yearly`):** **`$29.99/yr` USD annual subscription** — includes everything in Plus, plus **On-Device AI Transcription** (NVIDIA Parakeet TDT 0.6B v2 via sherpa-onnx, 100% offline), **PIN Lock Protection** (enter 4-digit PIN on app start), and **VIP Priority Support**.
- **Legacy Grandfathering (`callreel_pro_unlock`):** Existing owners of the legacy one-time Pro IAP are automatically recognized and grandfathered into **CallReel Pro**.

### Google Play Console → Monetize → Products → Subscriptions
Create **two** auto-renewing annual subscriptions with these **exact** Product IDs (must match `ProEntitlement` in code):

| Field | CallReel Plus | CallReel Pro |
|---|---|---|
| **Product ID** | `callreel_plus_yearly` | `callreel_pro_yearly` |
| **Base Plan ID** | `yearly` (1-year auto-renewing) | `yearly` (1-year auto-renewing) |
| **Name** | `CallReel Plus (Yearly)` | `CallReel Pro (Yearly)` |
| **Description** | `Unlimited audio & video call recording duration plus automatic Save to Google Drive backup.` | `Everything in Plus, plus on-device Parakeet AI transcription, PIN app lock protection, and VIP Priority Support.` |
| **Default Price** | `$19.99 USD / year` | `$29.99 USD / year` |
| **Status** | **Active** | **Active** |
| **Tax & Compliance** | Digital goods / Software | Digital goods / Software |

---

## 2. Main Store Listing (Copy-Paste Ready)

### Basic App Details
| Field | Value |
|---|---|
| **App Name** *(max 30 chars)* | `CallReel` *(8 chars)* — or ASO option: `CallReel: Call & Video Record` *(29 chars)* |
| **Package Name** | `io.github.fluxism.callreel` |
| **Default Language** | English (United States) — `en-US` |
| **App or Game** | App |
| **Free or Paid** | **Free** *(with In-App Purchase)* |
| **Category** | **Tools** *(or Communication — Tools faces fewer Dialer-role checks)* |
| **Tags** *(pick up to 5)* | `Audio`, `Video`, `Productivity`, `Utilities`, `Privacy` |

### Short Description *(77 / 80 characters)*
```text
Record phone & video calls on Android without root. Requires free Shizuku app
```

### Full Description *(~3,050 / 4,000 characters)*
```text
IMPORTANT — REQUIRES SHIZUKU (FREE APP):
CallReel CANNOT record calls on its own. It requires the free, open-source Shizuku app (available on Google Play) to be installed and running on your phone.

WHAT IS SHIZUKU & WHY IS IT REQUIRED?
Android blocks regular apps from recording both sides of a phone call. Shizuku is a free, widely trusted helper app that uses Android's built-in Wireless Debugging to safely grant CallReel the system permission needed to capture clear call audio and video — with NO root and NO PC required on Android 11+. CallReel walks you through the ~2-minute setup step by step. (Because Android resets Wireless Debugging when your phone restarts, you'll need to tap Start in Shizuku after a reboot.)

Try audio & video call recording free for up to 1 hour per day to verify everything works on your device. Upgrade to CallReel Plus ($19.99/yr) for unlimited duration and Google Drive backup, or CallReel Pro ($29.99/yr) for on-device Parakeet AI transcription, PIN lock protection, and VIP Support.

KEY FEATURES
• Video Call Recording (Android 14+): Automatically record the screen and call audio into an H.264 MP4 file right alongside your audio file during video calls (including WhatsApp and Android Telecom apps), or start/stop video manually from the notification.
• Crystal-Clear Both-Sides Audio: Captures incoming and outgoing voices cleanly, including with Bluetooth earbuds or wired headsets.
• Save to Google Drive (CallReel Plus): Automatically back up finished calls to your own Google Drive folder, or upload any recording on demand.
• On-Device AI Transcription (CallReel Pro): Transcribe recorded calls completely offline on your phone using NVIDIA Parakeet TDT 0.6B — zero cloud transcription servers.
• PIN Lock Protection (CallReel Pro): Require a 4-digit PIN whenever CallReel opens to keep sensitive recordings private.
• VIP Priority Support (CallReel Pro): Direct priority setup and troubleshooting support.
• Stereo Channel Splitting: Optionally record your voice (uplink) on the left channel and the caller (downlink) on the right.
• Smart Automation & Filters: Auto-record incoming or outgoing calls with exclusion rules for anonymous callers, cross-country calls, specific contacts, or all contacts.
• Flexible Codecs & Filenames: Choose Opus, AAC, HE-AAC, or AMR-WB, and customize filename templates with date, caller name, number, direction, and app name.

PLANS
• Free ($0): Full audio & video call recording up to 1 hour per day (paused time does not count; resets daily; recordings save cleanly when the daily limit is reached).
• CallReel Plus ($19.99/yr): Unlimited audio & video recording duration + Save to Google Drive backup.
• CallReel Pro ($29.99/yr): Everything in Plus + On-device AI transcription (Parakeet) + PIN lock protection + VIP Priority Support.

REQUIREMENTS
• Shizuku app (REQUIRED — free on Google Play), started via Android Wireless Debugging. CallReel will not record without Shizuku running.
• Android 11+ for audio recording; Android 14+ for video call recording and third-party VoIP apps.
• Note: CallReel uses system shell APIs via Shizuku; behavior can vary across device manufacturers and future Android updates. Always test with the free 1-hour/day tier first.

WHAT TO EXPECT WITH VIDEO RECORDING
• Video capture records the visible screen at up to 1280px, 30 fps (~15 MB/min). Any apps or notifications shown during the call are included; secure windows appear black.

OPEN SOURCE & FORK DISCLOSURE
CallReel is an independent open-source fork licensed under GNU GPL v3.0. Full source code and original project attribution are available inside the app (Settings → About) and in our public repository.

LEGAL DISCLAIMER
Call and video recording laws vary by country and jurisdiction. You may be legally required to obtain consent from all parties before recording. CallReel does not notify callers or request consent for you. You are solely responsible for complying with applicable local laws.
```

### Release Notes / What's New (`1.3.0`, versionCode `8`)
```text
• Introduced CallReel Plus ($19.99/yr) with unlimited duration & Save to Google Drive
• Introduced CallReel Pro ($29.99/yr) with on-device NVIDIA Parakeet AI transcription, 4-digit PIN app lock protection, and VIP Priority Support
• Added step-by-step Shizuku install & setup walkthrough during onboarding
```

---

## 3. Store Graphics & Screenshots Checklist

### Ready-to-Upload Assets in This Repository
| Asset | Play Console Requirement | File in Repo |
|---|---|---|
| **App Icon** | 512 × 512 px, 32-bit PNG (no alpha issues) | `fastlane/metadata/android/en-US/images/icon.png` |
| **Feature Graphic** | 1024 × 500 px, PNG/JPEG | `fastlane/metadata/android/en-US/images/featureGraphic.png` |
| **Phone Screenshots** | Min 2 (recommended 6), 16:9 or 9:16, 1080×1920+ | Start from `fastlane/metadata/android/en-US/images/phoneScreenshots/` + capture refreshed screenshots of the new Studio Indigo UI & Pro screen! |

### Recommended 6-Screenshot Storyboard (for Highest Conversion)
1. **Hero Settings Screen (Dark Mode):** Showing CallReel header, Studio Indigo Pro card, and clean settings — caption: *"Record Phone & Video Calls. No Root."*
2. **Active Recording Notification / Overlay:** Showing active call + `Record video` / `Pause` controls — caption: *"Capture Audio + H.264 Video on Android 14+"*
3. **Audio Configuration Screen:** Showing Opus/AAC codecs & Stereo Uplink/Downlink Split — caption: *"Crystal-Clear Stereo & Bluetooth Capture"*
4. **Auto-Record & Contact Filters:** Showing incoming/outgoing rules & contact picker — caption: *"Smart Auto-Record & Exclusion Rules"*
5. **CallReel Plans Screen:** Showing Free 1 hr/day, Plus (`$19.99/yr`), and Pro (`$29.99/yr`) — caption: *"Unlimited Recording, Drive Backup & On-Device Parakeet AI."*
6. **100% Local Storage / Privacy:** Showing SAF folder picker & Shizuku security toggles — caption: *"100% On-Device. Zero Cloud. Zero Ads."*

---

## 4. Store Settings & Contact Details

| Field | Value |
|---|---|
| **Website** | `https://callreel.app` |
| **Privacy Policy URL** | `https://callreel.app/privacy/` |
| **Support URL** | `https://callreel.app/support/` |
| **Developer Email** | *(Enter your Play Console support email, e.g. `support@callreel.app`)* |
| **Developer Phone** | *(Optional — leave blank unless required for organization account)* |

---

## 5. App Content & Policy Declarations (Play Console)

### A. Privacy Policy
- URL: `https://callreel.app/privacy/` (live on Cloudflare Pages).

### B. Ads
- **Does your app contain ads?** → **No, my app does not contain ads.**

### C. App Access (Important for Play Reviewers!)
- Select **"All functionality is available without special access"** *(no login wall)*, OR add a **Reviewer Note** in the Publishing Overview / App Review notes:
  ```text
  CallReel does not require an account or login. Core call recording relies on the free Shizuku app (moe.shizuku.privileged.api) running via Android Wireless Debugging so CallReel can bind Android's shell capture service without root. All onboarding screens, settings, legal disclaimer, folder selection, and the CallReel Pro Google Play Billing screen can be inspected immediately after launch. To test a recording end-to-end: install & start Shizuku, grant CallReel Shizuku access, pick a local folder, and place a test call (free tier cleanly stops and saves at the 1-hour daily limit).
  ```

### D. Content Rating (IARC Questionnaire)
- **Category:** Utility, Productivity, Communication, or Other
- **Violence / Sexual Content / Profanity / Controlled Substances / Gambling:** **No** to all
- **User interaction / Sharing user info / Location sharing / Digital purchases:**
  - *Does the app allow users to purchase digital goods?* → **Yes** (CallReel Plus & CallReel Pro annual subscriptions)
  - *Does the app share users' current physical location?* → **No**
  - *Does the app enable users to interactively communicate?* → **No**
- Expected rating: **Everyone (E / PEGI 3)**.

### E. Target Audience & Content
- **Target Age Group:** **18 and over** *(avoids Families Policy restrictions and accurately reflects legal consent responsibility for call recording)*.
- **Appeal to children:** **No**.

### F. Other App Content Declarations
- **News app:** No
- **COVID-19 contact tracing / status:** No
- **Government app:** No
- **Financial features:** No
- **Health features:** No
- **Advertising ID:** **No** (CallReel does not use `AD_ID` or analytics SDKs).

### G. Data Safety Form (Exact Answers)
1. **Does your app collect or share any of the required user data types?** → **No** *(Wait: check Google Play's current note on Google Play Billing!)*
   - **Important Nuance:** CallReel itself collects **zero** data and has **zero** servers. Google Play Billing processes purchase history on Google's infrastructure (which Google considers platform-level billing unless your app sends purchase tokens to your own server — CallReel does NOT have a server). Therefore:
     - **Collects or shares user data:** **No**
     - *(If Play Console flags Billing library purchase history during pre-launch review, disclose **Financial info → Purchase history**: Collected = Yes [via Google Play Billing SDK], Shared = No, Ephemeral/Required for App Functionality, Encrypted in transit = Yes.)*

### H. Sensitive Permissions Declarations

#### 1. Foreground Service Permissions (`FOREGROUND_SERVICE_SPECIAL_USE` & `FOREGROUND_SERVICE_DATA_SYNC`)
- **Use case description for `specialUse`:**
  ```text
  CallReel runs an active foreground service strictly for the duration of an ongoing phone or VoIP call to capture call audio (and optional screen video on Android 14+) via Shizuku and write the media stream continuously to the user-selected local folder. The service starts only when a call is active, displays a persistent notification with Pause/Resume/Video controls, and terminates immediately when the call ends or the 1-hour daily free limit is reached.
  ```
- **Demo Video Required by Play Console:** Record a 20–30 second screen recording on a real device showing:
  1. Opening CallReel and confirming Shizuku + folder setup
  2. Placing a quick test call where the persistent foreground notification ("Recording in progress") appears with Pause/Resume buttons
  3. Ending the call so the foreground notification disappears immediately and the saved file appears in the folder.
  *(Upload as an unlisted YouTube video link in the Play Console Foreground Service declaration.)*

#### 2. `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
- **Justification (if prompted):**
  ```text
  Core app functionality: CallReel detects incoming/outgoing calls and captures continuous audio/video streams for the full call duration. Android Doze/battery restrictions can suspend the foreground recording pipeline mid-call and corrupt or truncate the user's recording file.
  ```

#### 3. Permissions Already Cleaned Up for Play Store Compliance
- `QUERY_ALL_PACKAGES` has been **removed** and replaced with targeted `<queries>` for Shizuku and common dialer/VoIP apps.
- `READ_CALL_LOG` has been **removed** from the manifest and onboarding so Play Store's strict Call Log policy does not trigger auto-rejection.

---

## 6. Building & Uploading Your Signed Release (GitHub Actions)

### Step 1: Configure GitHub Repository Secrets (One-Time)
Generate your upload keystore (keep a secure offline backup — never commit it to git!):
```sh
keytool -genkeypair -v -keystore callreel-release.jks -alias callreel \
  -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=CallReel"
```

Add the 4 secrets to **GitHub → Settings → Secrets and variables → Actions → Repository secrets**:
```sh
base64 -w0 callreel-release.jks | gh secret set SIGNING_KEYSTORE -R fluxism/CallReel
gh secret set SIGNING_KEY_ALIAS -R fluxism/CallReel --body callreel
gh secret set SIGNING_KEYSTORE_PASSWORD -R fluxism/CallReel
gh secret set SIGNING_KEY_PASSWORD -R fluxism/CallReel
```

### Step 2: Run the Build App Workflow
- Go to **GitHub → Actions → Build App → Run workflow** → choose **Release** (or push a tag like `git tag v1.1.0 && git push origin v1.1.0`).
- The workflow automatically:
  1. Runs all JVM unit tests (`testDebugUnitTest`)
  2. Builds & signs **`CallReel-1.1.0.apk`** (for direct installs / GitHub Releases)
  3. Builds & signs **`CallReel-1.1.0.aab`** (Android App Bundle — **upload this file to Google Play Console**)
  4. Generates `SHA256SUMS.txt`, provenance attestations, and a **Draft GitHub Release**.

### Step 3: Upload to Google Play Console (Manual or Automated via GitHub Actions)
1. Opt into **Google Play App Signing** (required for new apps; your `callreel-release.jks` acts as your upload key).
2. *(First-time app creation only)* Upload the initial **`CallReel-x.y.z.aab`** manually in Play Console under **Testing → Internal testing** so Google Play initializes the app package.
3. **Automated deployments (`.github/workflows/deploy-play-store.yml`):**
   - Enable **Google Play Android Developer API** in Google Cloud Console, create a Service Account + JSON key, and invite it under **Play Console → Users and permissions** with release permissions.
   - Store the key as a GitHub repository secret:
     ```sh
     gh secret set GOOGLE_PLAY_SERVICE_ACCOUNT_JSON -R fluxism/CallReel < play-service-account.json
     ```
   - Deploy manually anytime via **GitHub → Actions → Deploy to Google Play Store → Run workflow** (choose `internal`, `alpha`, `beta`, or `production`, and `completed`, `draft`, `inProgress`, or `halted`).
   - Publishing a GitHub Release also triggers the workflow automatically (pre-releases → `internal`; full releases → `PLAY_STORE_RELEASE_TRACK` / `production`). The workflow uploads the signed `.aab`, R8 `mapping.txt`, and localized release notes from `fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt`.
4. Add your own Google account under **Play Console → Setup → License testing** to test the `callreel_plus_yearly` and `callreel_pro_yearly` subscription flows with Google's free test card!
5. *(Note for personal Play Console accounts created after Nov 2023)*: Google requires a **14-day Closed Testing track with 12 opted-in testers** before opening Production access. Set repository variable `PLAY_STORE_RELEASE_TRACK=internal` (or `alpha`) until Production is unlocked.

---

## 7. Cloudflare Custom Domain (`callreel.app`) Setup

The static landing page, `/privacy/`, and `/support/` pages are built in [`website/`](website/) and deployed to Cloudflare Pages project **`callreel`** (`https://callreel.pages.dev`).

To attach your custom domain **`callreel.app`**:
1. Open **Cloudflare Dashboard → Workers & Pages → `callreel` → Custom domains**.
2. Click **Set up a custom domain**, add `callreel.app` (and optionally `www.callreel.app` with a redirect rule to `callreel.app`).
3. Confirm DNS records activate SSL automatically (~1–2 minutes).
4. *(Optional CI auto-deploy)* Add `CLOUDFLARE_API_TOKEN` and `CLOUDFLARE_ACCOUNT_ID` secrets in GitHub so pushes to `website/**` auto-deploy via `.github/workflows/deploy-website.yml`.

---

## 8. Optional: Enabling Automatic Google Drive Upload (OAuth Setup)

Manual **"Save to Google Drive"** from any recording's `⋮` menu works out of the box via the Google Drive app. To enable **automatic silent background uploads** when users turn on the **Save to Google Drive** switch:

1. In [Google Cloud Console](https://console.cloud.google.com/), create/select a project and enable **Google Drive API**.
2. Under **Google Auth Platform → Data Access**, add the non-restricted scope `https://www.googleapis.com/auth/drive.file` (per-file access to files created by CallReel — no restricted-scope CASA audit needed).
3. Under **Google Auth Platform → Clients**, create an **Android** OAuth 2.0 Client ID with:
   - Package name: `io.github.fluxism.callreel`
   - SHA-1 signing fingerprint from your **Google Play App Signing** certificate (found in Play Console → *Setup → App signing*) + a second client for your local upload/debug keystore SHA-1 if testing locally.

