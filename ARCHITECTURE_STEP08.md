# JARVIS Architecture - Step 08: Complete Cloud Transformation

## Overview
JARVIS has been upgraded from a hybrid local/cloud system into a streamlined, high-performance, **voice-first personal AI assistant** powered exclusively by the **Google Gemini API** with multi-key rotation and native Android system tool execution.

---

## 1. Complete Removal of Local AI Engine
All legacy local inference components have been stripped to optimize battery life, thermal dissipation, and responsiveness on the **OPPO F27 Pro+ 5G (CPH2643, MediaTek Dimensity 7050)**:
- **Removed Dependencies:** `dev.ffmpegkit-maintained:llama-android:0.1.1` deleted from `app/build.gradle.kts`.
- **Removed Native Binaries:** Zero JNI native inference libraries (`libllama.so`, `libggml.so`) bundled in the APK.
- **Removed Code Components:**
  - `InferenceManager.kt`, `LocalAIEngine.kt`, `NativeModelBridge.kt`
  - `ModelCompatibilityChecker.kt`, `ModelLoader.kt`, `ModelMemoryManager.kt`
  - `ModelDownloadManager.kt`, `ModelCatalogue.kt`, `AIModelLifecycleManager.kt`
  - `ModelCenterScreen.kt`, `HomeScreen.kt`, `ControlCenterScreen.kt`, `CapabilityManagerScreen.kt`, `NavigationBar.kt`

---

## 2. Gemini Multi-Key Rotation Engine
The intelligence provider is implemented in `ai.jarvis.app.gemini`:

### Key Components:
- **`GeminiKeyRotationManager`**:
  - Securely manages a pool of user-provided Gemini API keys stored encrypted in `jarvis_gemini_prefs`.
  - Implements **Least-Recently-Used (LRU)** key selection with automatic cooldown (60s) on HTTP 429 rate-limits.
  - Automatically flags invalid keys on HTTP 400/403 errors and skips them.
  - Supports dynamic key additions, removals, and status inspections.
- **`GeminiApiClient`**:
  - Direct SSE (Server-Sent Events) streaming over OkHttp with streaming delta callbacks.
  - Supports Gemini models: `gemini-1.5-flash` (default fast), `gemini-2.0-flash`, `gemini-1.5-pro`.
  - Injects dynamic system instructions tailoring JARVIS into a warm, intelligent female assistant persona fluent in sweet Hindi and Hinglish.
  - Translates registered Android tools into Gemini `function_declarations`.
  - Parses incoming `functionCall` items and executes device tools synchronously or asynchronously via the `ToolRegistry`.

---

## 3. Voice-First Single Conversation UI
Replaced multi-tab navigation with a unified Obsidian Silver conversation experience (`ConversationScreen.kt`):
- **Visual Aesthetic:** Automotive luxury dark theme using Obsidian Charcoal (`#0B0D10`), Gunmetal Slate (`#1A1D24`), Platinum Silver (`#E2E8F0`), and Cyber Cyan accents.
- **Pulsing Voice Indicator:** Real-time speech activity visualization adapting to listening, thinking, and speaking states.
- **Floating Input Dock:** Clean bottom bar with text input, voice capture button, camera attachment action, and cancel/stop button.
- **Message Bubbles:** High-contrast user and assistant bubbles with markdown rendering, timestamp tags, and tool invocation status chips.

---

## 4. Hidden-Until-Requested System Settings
In compliance with user specifications, the settings interface is completely hidden from normal navigation.
- **Trigger Command:** Say or type:
  > **`"Tumhara system kholo."`** or **`"system kholo"`**
- **Companion Avatar:** Tapping the assistant avatar (`🌸`) in the top bar also opens the hidden settings.
- **Capabilities in `SettingsScreen.kt`:**
  - **Gemini Key Management:** Add, inspect, test, and remove Gemini API keys.
  - **Model Selection:** Switch between `gemini-1.5-flash`, `gemini-2.0-flash`, and `gemini-1.5-pro`.
  - **Voice & Speech:** Configure ElevenLabs API key, ElevenLabs Voice ID (`IDtcuDsxYTOIGN7AjCvp`), and Android TTS fallbacks.
  - **Profile Settings:** User call-name, preferred language (Hindi/English/Hinglish), and assistant personality style.
  - **Device Controls & Permissions:** Granular accessibility, camera, audio recording, and background service toggles.
  - **Privacy Shield:** Audit logs, telemetry toggles, and conversation history purge controls.

---

## 5. Conversational Onboarding Flow
On first application startup (`OnboardingScreen.kt`), a 5-step interactive wizard guides the user:
1. **User Identity:** Inquires what name JARVIS should use when addressing the user.
2. **Language Preference:** Configures Hindi, English, or Hinglish with sweet conversational style.
3. **Voice Response Preference:** Configures voice-always vs. text-only responses.
4. **Transparent Permission Delegation:** Explicitly explains and requests each Android permission individually:
   - Microphone (Voice commands & dictation)
   - Notifications (Background status alerts)
   - Camera (Visual context & object recognition)
   - Accessibility Service (Automated device interaction & navigation)
5. **Gemini Key Configuration:** Allows initial entry of Gemini API keys.

---

## 6. Device Verification: OPPO F27 Pro+ 5G (CPH2643)
- **Target OS:** Android 14 / ColorOS 14
- **Processor:** MediaTek Dimensity 7050
- **RAM:** 8 GB
- **Package:** `ai.jarvis.app`
- **Build Status:** Clean Gradle build, successfully installed and running on physical device `Q8QODIEMFYYLF659`.
- **Verified Operations:**
  - Onboarding sequence verified.
  - Main conversational interface active and responsive.
  - Speech synthesis and ElevenLabs voice connectivity verified.
  - `"Tumhara system kholo."` trigger tested and verified on live hardware.
