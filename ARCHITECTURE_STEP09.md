# JARVIS Android: Step 09 Architecture & Implementation Specification
## Advanced Voice Identity, Real-Time Awareness, and High Autonomy Personal Companion

### Overview
Step 09 transforms JARVIS from a voice-command assistant into a proactive, voice-enabled personal AI companion with real-time screen awareness, personal speaker identification, high autonomy task execution, floating accessibility, and proactive writing/notification assistance on Android 14 / ColorOS 14 (OPPO F27 Pro+ 5G, CPH2643).

---

### 1. Advanced Voice Activation System
- **Foreground Audio Session (`AudioSessionController`):** Manages Android `USAGE_ASSISTANT` audio focus with transient exclusive requests, auto-ducking music/media, and clean release upon speech completion.
- **Continuous Wake Detection (`WakeWordDetectionService`):** Background foreground service with `foregroundServiceType="microphone"`, sampling continuous 16kHz PCM audio buffers with low-overhead Root Mean Square (RMS) Voice Activity Detection (VAD) and phrase trigger matching for *"Hey JARVIS"*.
- **Speech Recognition Engine (`SpeechRecognitionManager`):** Wraps Android native `SpeechRecognizer` configured for multi-dialect recognition (`hi-IN`, `en-IN`, `en-US`), speech timeout guards, RMS feedback, and offline fallback.
- **Dual-Tier Text-to-Speech Engine (`TextToSpeechManager`):**
  - **Primary:** Cloud ElevenLabs neural voice (`IDtcuDsxYTOIGN7AjCvp`) streaming synthesized MP3 via ExoPlayer / MediaPlayer with instantaneous interruptibility (<30ms cancellation on user speech or button tap).
  - **Fallback:** Android native `TextToSpeech` engine configured for Hindi female voice (`hi-IN`).
- **Voice Session State Machine (`VoiceSessionManager`):** Manages atomic transitions across states: `IDLE` -> `LISTENING` -> `PROCESSING` -> `SPEAKING` -> `INTERRUPTED`.
- **Unified Voice Activation Router (`VoiceActivationManager`):** Coordinates wake triggers across the continuous background detector, floating screen bubble, and main in-app mic button.

---

### 2. Personal Voice Enrollment & Speaker Verification
- **Acoustic Feature Extraction (`SpeakerVerificationEngine`):**
  - Analyzes 16kHz PCM input audio using short-time frame analysis (25ms window, 10ms hop).
  - Extracts 12-dimensional acoustic feature vectors:
    - Fundamental frequency ($F_0$) via normalized autocorrelation.
    - Spectral Centroid (frequency brightness).
    - Zero-Crossing Rate (ZCR).
    - 8-band triangular filterbank sub-band energies covering 80 Hz - 8000 Hz.
    - Energy envelope variance.
  - Computes cosine similarity between incoming audio features and the enrolled template:
    $$\text{Similarity} = \frac{\mathbf{u} \cdot \mathbf{v}}{\|\mathbf{u}\|_2 \|\mathbf{v}\|_2}$$
- **Speaker Classification (`VoiceConfidenceEvaluator`):**
  - $\ge 0.72$: `REGISTERED_USER`
  - $0.50 \dots 0.71$: `UNCERTAIN_SPEAKER`
  - $< 0.50$: `UNKNOWN_SPEAKER`
- **Enrollment Flow (`VoiceEnrollmentManager`):** Guides the user through a 3-sentence phonetically diverse calibration script, calculates normalized centroid vectors, and persists the template.
- **Secure Persistence (`VoiceProfileRepository`):** Encrypted JSON vector storage in private Android SharedPreferences (`jarvis_voice_profile_prefs`), supporting instant profile replacement or wipe.
- **Registered-Voice Filter:** When enabled in Settings, speech from unknown speakers or ambient TV chatter is silently dropped without triggering assistant speech.

---

### 3. Real-Time Screen Awareness & Companion Mode
- **Debounced Accessibility Monitor (`ScreenAwarenessEngine`):**
  - Attaches to `JarvisAccessibilityService` window content and focus change events.
  - Uses 300ms debouncing to prevent CPU/battery drain during rapid UI scrolls.
  - Extracts hierarchical text, active application package names, and focused input field coordinates without invasive continuous full-frame screen capture.
- **Privacy Boundary (`ContextPrivacyFilter`):**
  - Hardcoded exclusions for sensitive apps: Banking/UPI apps (`com.phonepe.app`, `net.one97.paytm`, `com.google.android.apps.nbu.paisa.user`, `com.sbi.lotusintouch`, etc.) and password managers (`com.onepassword`, `com.lastpass`, `org.keepassdroid`).
  - Strict masking of `isPassword` and accessibility secret fields.
  - User-facing instant pause toggle (`screenAwarenessPaused`).
- **Deictic Pronoun Resolution (`ScreenContextManager`):**
  - Resolves contextual pronouns in user queries (*"iska reply bana do"*, *"ye samjhao"*, *"is paragraph ko summarize karo"*, *"isko professional banao"*).
  - Supplies contextual breadcrumbs to Gemini prompts via `[Active Screen Context]`.

---

### 4. Advanced Writing Assistance Engine
- **Core Operations (`WritingAssistanceEngine`):**
  - `FIX_GRAMMAR`: Corrects spelling and grammatical errors while preserving the user's natural voice.
  - `PROFESSIONAL`: Elevates tone into formal, articulate workplace communication.
  - `CASUAL`: Formulates relaxed, friendly messages.
  - `TRANSLATE`: Bi-directional English $\leftrightarrow$ Hindi translation.
  - `SUMMARIZE`: Condenses paragraphs into clear bullet points.
  - `DRAFT_REPLY`: Analyzes surrounding chat history and suggests intelligent replies.
- **Direct UI Insertion:** Integrates with `JarvisAccessibilityService` to inject drafted text directly into the focused field via `ACTION_SET_TEXT`. If the input field restricts direct accessibility manipulation, falls back cleanly to the system clipboard with an Android toast notification.

---

### 5. WhatsApp & Notification Assistance
- **Notification Capture (`JarvisNotificationListenerService` & `NotificationAwarenessEngine`):**
  - Listens for incoming notifications from WhatsApp, Telegram, Signal, and SMS.
  - Extracts sender name, message body, conversation timestamp, and `RemoteInput` pending intents.
- **Intelligence & Triage (`MessageUnderstandingEngine`):**
  - Classifies messages into categories: `WORK`, `PERSONAL`, `FINANCE`, `SECURITY`, `URGENT`, `CASUAL`.
  - Scores urgency from 1 to 5.
- **Assisted Replying (`ReplyDraftEngine`):**
  - Drafts contextual replies using Gemini with user-approved tone.
  - Dispatches replies directly via Android `RemoteInput` upon user confirmation (Risk Level 2), or opens WhatsApp with the draft pre-filled in the compose box.

---

### 6. High Autonomy Engine & Risk Governance
- **Default Autonomy:** Set to **HIGH AUTONOMY** by default (`highAutonomyMode = true`).
- **Three-Tier Safety Classification (`ExecutionRiskLevel`):**
  - **Level 1 (Autonomous):** Safe, non-destructive actions executed automatically without asking (e.g., read screen context, draft response, check battery/network, open navigation app, search web).
  - **Level 2 (User Confirmation Required):** Actions with external impact (e.g., sending a WhatsApp message, modifying contacts, scheduling events). The assistant drafts the action, displays a preview, and waits for verbal or tap approval.
  - **Level 3 (System Authentication Required):** High-security actions (e.g., financial transactions, app installations, system wipes). Strictly blocked from autonomous execution, deferring control to the user.
- **Proactive Interventions (`ProactiveSuggestionEngine`):**
  - Contextual writing suggestions when the user is typing in a text field.
  - Incoming message notifications when high-urgency communications arrive.
  - Respects quiet hours (10:00 PM - 07:00 AM) and active phone calls (`TelephonyManager.CALL_STATE_OFFHOOK`).

---

### 7. Floating Assistant & Background Continuity
- **Overlay Companion (`FloatingAssistantService`):**
  - Draggable, floating bubble (`🌸`) with `TYPE_APPLICATION_OVERLAY`.
  - Single tap: Triggers instant voice listening.
  - Long press: Opens the full JARVIS chat interface.
- **Background Task Execution (`BackgroundTaskService`):**
  - Foreground service with notification channel `jarvis_background_tasks` and emergency STOP action.
  - Ensures multi-step tasks continue executing when the user switches apps.
- **Persistence & Recovery (`TaskPersistenceManager` & `TaskRecoveryManager`):**
  - Checkpoints task progress in JSON.
  - Resumes interrupted tasks after memory reclaiming or system reboots.

---

### 8. System Settings & Privacy Controls
- **Voice Access Command:** Settings screen is hidden until triggered by voice command:
  > *"Tumhara system kholo."*
- **Settings Dashboard Modules:**
  1. **Gemini API Key Rotation:** Live status of all 7 configured keys with key validation (`● ACTIVE` / `● INVALID`), cooldown timers, and request counters.
  2. **High Autonomy Engine:** Toggle switch for High Autonomy Mode with explicit Level 1/2/3 risk governance legend.
  3. **Voice Identity & Speaker Verification:** Enrollment status, 3-sentence voice calibration wizard, Registered-Voice Response switch, and "Hey JARVIS" continuous wake phrase toggle.
  4. **Real-Time Screen & Notifications:** Companion Screen Awareness toggle, instant screen privacy pause switch, WhatsApp & Notification Intelligence toggle, and Proactive Suggestions toggle.
  5. **Emergency Safety Controls:** Immediate red *"🚨 EMERGENCY STOP / PAUSE ALL"* action halting all background services, listeners, and tasks.

---

### 9. Target Device Validation
- **Device:** OPPO F27 Pro+ 5G (`CPH2643`)
- **SoC:** MediaTek Dimensity 7050 (8 cores, Mali-G68 MC4)
- **RAM / OS:** 8 GB RAM / Android 14 / ColorOS 14
- **Verification Status:**
  - Build: Gradle assembleDebug compiled with 0 errors.
  - Deployment: Installed and running via ADB (`Q8QODIEMFYYLF659`).
  - Key Engine: Keys #2-#7 active and verified on `gemini-3-flash-preview`.
  - Settings UI: Verified via on-device layout dumps and UI screenshots.
