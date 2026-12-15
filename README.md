# KooloDex

<p align="center"><img src="assets/icon.png" width="112" alt="KooloDex icon"></p>

An open-source, voice-first Android AI agent powered by Gemini Live (formerly Crew Helper).
用自然語音理解手機畫面、執行操作，並累積可驗證的 App 操作經驗。

## What it does

- Real-time voice conversation and interruption with Gemini Live.
- Floating assistant bubble, optional local wake-word detection.
- User-directed screen inspection, app launch, taps, swipes and text entry.
- Local App Skills, verified action memory and explicit condition waits.
- User-owned Gemini API key (BYOK); Traditional Chinese and English.

KooloDex is a standalone Android client, not a hosted automation service. It does not need a personal server or a second AI planner.

## Architecture

```mermaid
graph TD
 U[Voice / touch] --> B[Floating bubble / UI]
 B --> L[Gemini Live client]
 L <-->|TLS WebSocket| G[Google Gemini]
 L --> R[Android Runtime: authorization / verification]
 R --> A[Accessibility and Android intents]
 R --> S[Local App Skills / verified memory]
 A --> P[Android apps]
```

The internal Accessibility bridge is loopback-only and token-gated. The model proposes actions; the Runtime checks authority and verifies outcomes. A model response alone is not proof of task success.

## Getting started

1. Install a trusted, correctly signed build (see [Releases](https://github.com/magic76/crew-helper/releases) if a release is available), or build locally.
2. Create your own [Gemini API key](https://aistudio.google.com/apikey) and enter it in the app settings. Model availability, quotas and billing depend on your Google account.
3. Review the Accessibility disclosure, then enable permissions needed for your use: microphone, Accessibility, and optionally overlay, camera and wake-word detection.
4. Open the assistant and try a simple task. Verify important actions yourself. Revoke permissions or stop the assistant whenever needed.

## Build

The Gradle build is the supported CI path. Requirements: JDK 17, Gradle 9.6.0, Android SDK with platform and build tools 37.0.0, and an ARM64 Android device (minSdk 24). Configure the Android SDK via your normal Android Studio/Gradle setup.

```sh
git clone https://github.com/magic76/crew-helper.git
cd crew-helper
gradle assembleDebug
bash scripts/validate_removed_privileged_background.sh
bash scripts/run_agent_runtime_tests.sh
gradle assembleRelease bundleRelease
```

APK/AAB output is under `app/build/outputs/`. Release artifacts require appropriate signing before installation or store distribution. A Gradle wrapper is not currently included. The legacy Termux `build.sh` path has additional native dependencies and is not the verified CI path. If using that legacy path, first run `git submodule update --init third_party/oboe` to fetch the pinned native audio source. See [Actions](https://github.com/magic76/crew-helper/actions) for build results.

## Privacy and limitations

Audio, relevant screen text and screenshots/camera images may be sent directly to Google Gemini to complete tasks. App Skills and some diagnostics/captures persist locally. API keys use device-backed encrypted storage. Google processing, retention and charges depend on its terms and your settings. Avoid showing secrets during AI sessions.

The assistant is not guaranteed to understand or complete every action. See [privacy policy](docs/privacy.html), [prompt and Runtime boundaries](docs/LIVE_VOICE_SYSTEM_PROMPT.md), and [security reporting](SECURITY.md).

## Contributing and license

See [CONTRIBUTING.md](CONTRIBUTING.md). Project-authored code is [MIT licensed](LICENSE); bundled and linked third-party components retain their own terms. See the [dependency and redistribution inventory](THIRD_PARTY.md). The inventory identifies outstanding provenance and notice checks; it is not a completed redistribution clearance.
