package ai.jarvis.app.agent.tool

import android.Manifest
import android.content.Context
import android.content.SharedPreferences

class ToolRegistry(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("jarvis_tool_registry_prefs", Context.MODE_PRIVATE)

    private val tools: MutableMap<String, ToolDefinition> = mutableMapOf()

    init {
        registerDefaultTools()
        loadEnabledStates()
    }

    private fun registerDefaultTools() {
        // APPLICATIONS
        register(
            ToolDefinition(
                name = "open_application",
                description = "Launches an installed application by package name or app name (e.g. calculator, camera, settings, youtube).",
                category = ToolCategory.APPLICATIONS,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("package_name", "string", "Package name or common app name (e.g. calculator, camera, com.coloros.calculator)")
                )
            )
        )
        register(
            ToolDefinition(
                name = "list_installed_applications",
                description = "Lists launchable applications installed on the device.",
                category = ToolCategory.APPLICATIONS,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("query", "string", "Optional search query to filter apps", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "adjust_volume",
                description = "Adjusts device media volume up, down, or mute (direction: UP, DOWN, MUTE).",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("direction", "string", "Volume direction: UP, DOWN, or MUTE", isRequired = true)
                )
            )
        )
        register(
            ToolDefinition(
                name = "play_youtube_media",
                description = "Searches and plays music, videos, songs, or media on YouTube.",
                category = ToolCategory.APPLICATIONS,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("query", "string", "Song, artist, or video title to play on YouTube", isRequired = true)
                )
            )
        )
        register(
            ToolDefinition(
                name = "create_image",
                description = "Generates and creates stunning AI images based on a descriptive text prompt.",
                category = ToolCategory.APPLICATIONS,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("prompt", "string", "Detailed description of the image to generate", isRequired = true)
                )
            )
        )

        // ENVIRONMENTAL AUDIO & MUSIC INTELLIGENCE (Step 5.2)
        register(
            ToolDefinition(
                name = "identify_external_music",
                description = "Identifies music, songs, or ambient audio playing nearby through loudspeakers, TV, radio, or another phone.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("query", "string", "Optional user request context e.g. 'what song is playing'", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "transcribe_external_lyrics",
                description = "Transcribes intelligible lyrics from songs or singing voices playing in the surrounding environment.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("query", "string", "Optional request context e.g. 'what are the lyrics'", isRequired = false)
                )
            )
        )

        // HARDWARE CONTROLS: FLASHLIGHT / TORCH
        register(
            ToolDefinition(
                name = "toggle_flashlight",
                description = "Turns the device camera flashlight / torch ON or OFF.",
                category = ToolCategory.CAMERA,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("enabled", "boolean", "true to turn flashlight on, false to turn off")
                )
            )
        )

        // CONNECTIVITY: BLUETOOTH & WIFI
        register(
            ToolDefinition(
                name = "toggle_bluetooth",
                description = "Enables Bluetooth via system prompt or launches Bluetooth settings controls.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("enabled", "boolean", "true to enable bluetooth, false to disable/configure")
                )
            )
        )

        // NOTIFICATIONS
        register(
            ToolDefinition(
                name = "read_notifications",
                description = "Retrieves active notifications from the status bar.",
                category = ToolCategory.NOTIFICATIONS,
                riskLevel = RiskLevel.LEVEL_2,
                requiredSpecialAccess = "NOTIFICATION_LISTENER"
            )
        )

        // CONTACTS
        register(
            ToolDefinition(
                name = "search_contacts",
                description = "Searches the device address book for contacts matching a given name or query.",
                category = ToolCategory.CONTACTS,
                riskLevel = RiskLevel.LEVEL_2,
                requiredPermissions = listOf(Manifest.permission.READ_CONTACTS),
                parameters = listOf(
                    ToolParameter("query", "string", "Name or phone number fragment to search")
                )
            )
        )
        register(
            ToolDefinition(
                name = "get_contact_details",
                description = "Retrieves phone numbers and address info for an identified contact.",
                category = ToolCategory.CONTACTS,
                riskLevel = RiskLevel.LEVEL_2,
                requiredPermissions = listOf(Manifest.permission.READ_CONTACTS),
                parameters = listOf(
                    ToolParameter("name", "string", "Full name of the contact")
                )
            )
        )

        // PHONE & DIALER
        register(
            ToolDefinition(
                name = "initiate_call",
                description = "Triggers an outbound direct phone call to an approved phone number or contact name.",
                category = ToolCategory.PHONE,
                riskLevel = RiskLevel.LEVEL_3,
                requiredPermissions = listOf(Manifest.permission.CALL_PHONE),
                isConfirmationRequired = false,
                parameters = listOf(
                    ToolParameter("target", "string", "Target contact name (e.g. 'Kartik', 'Mom') or telephone number to call", isRequired = false),
                    ToolParameter("contact_name", "string", "Name of the contact to call", isRequired = false),
                    ToolParameter("phone_number", "string", "Phone number to call", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "answer_incoming_call",
                description = "Answers an incoming ringing phone call and activates AI takeover.",
                category = ToolCategory.PHONE,
                riskLevel = RiskLevel.LEVEL_2,
                requiredPermissions = listOf(Manifest.permission.ANSWER_PHONE_CALLS)
            )
        )
        register(
            ToolDefinition(
                name = "end_call",
                description = "Declines an incoming ringing call or disconnects an active call.",
                category = ToolCategory.PHONE,
                riskLevel = RiskLevel.LEVEL_2
            )
        )
        register(
            ToolDefinition(
                name = "toggle_call_takeover",
                description = "Enables or disables automatic AI takeover for incoming phone calls.",
                category = ToolCategory.PHONE,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("enabled", "boolean", "Whether to enable automatic AI call takeover")
                )
            )
        )

        // MESSAGES
        register(
            ToolDefinition(
                name = "prepare_sms",
                description = "Pre-fills an SMS draft in the messaging application.",
                category = ToolCategory.MESSAGES,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("phone_number", "string", "Recipient phone number"),
                    ToolParameter("message", "string", "Draft message content")
                )
            )
        )
        register(
            ToolDefinition(
                name = "send_direct_sms",
                description = "Sends an SMS message to a recipient. Requires explicit user review and confirmation before transmission.",
                category = ToolCategory.MESSAGES,
                riskLevel = RiskLevel.LEVEL_3,
                requiredPermissions = listOf(Manifest.permission.SEND_SMS),
                isConfirmationRequired = true,
                parameters = listOf(
                    ToolParameter("phone_number", "string", "Destination telephone number"),
                    ToolParameter("message", "string", "Complete text message content")
                )
            )
        )
        register(
            ToolDefinition(
                name = "open_whatsapp_chat",
                description = "Opens the WhatsApp conversation chat with a specified contact name or phone number.",
                category = ToolCategory.MESSAGES,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("contact_name", "string", "Name of the contact or recipient")
                )
            )
        )
        register(
            ToolDefinition(
                name = "send_whatsapp_message",
                description = "Sends a WhatsApp text message to a contact.",
                category = ToolCategory.MESSAGES,
                riskLevel = RiskLevel.LEVEL_2,
                parameters = listOf(
                    ToolParameter("contact_name", "string", "Contact name or recipient", isRequired = false),
                    ToolParameter("message_text", "string", "Text message content to send")
                )
            )
        )

        // CAMERA
        register(
            ToolDefinition(
                name = "take_photo",
                description = "Launches the camera capture interface.",
                category = ToolCategory.CAMERA,
                riskLevel = RiskLevel.LEVEL_1
            )
        )

        // FILES
        register(
            ToolDefinition(
                name = "list_documents",
                description = "Lists documents in the application workspace.",
                category = ToolCategory.FILES,
                riskLevel = RiskLevel.LEVEL_1
            )
        )
        register(
            ToolDefinition(
                name = "read_text_file",
                description = "Reads text content from a file in the app workspace.",
                category = ToolCategory.FILES,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("file_name", "string", "Relative file name in storage")
                )
            )
        )
        register(
            ToolDefinition(
                name = "write_text_file",
                description = "Creates or overwrites a text file in the app documents directory.",
                category = ToolCategory.FILES,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("file_name", "string", "Name of the file to create"),
                    ToolParameter("content", "string", "Text content to write")
                )
            )
        )
        register(
            ToolDefinition(
                name = "delete_file",
                description = "Permanently deletes a file from the workspace. Requires explicit user confirmation.",
                category = ToolCategory.FILES,
                riskLevel = RiskLevel.LEVEL_3,
                isConfirmationRequired = true,
                parameters = listOf(
                    ToolParameter("file_name", "string", "Target file name to delete")
                )
            )
        )

        // LOCATION
        register(
            ToolDefinition(
                name = "get_current_location",
                description = "Queries device GPS / network coordinates for localized telemetry.",
                category = ToolCategory.LOCATION,
                riskLevel = RiskLevel.LEVEL_2,
                requiredPermissions = listOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        )

        // CALENDAR
        register(
            ToolDefinition(
                name = "list_calendar_events",
                description = "Retrieves upcoming calendar meetings and agenda items.",
                category = ToolCategory.CALENDAR,
                riskLevel = RiskLevel.LEVEL_2,
                requiredPermissions = listOf(Manifest.permission.READ_CALENDAR),
                parameters = listOf(
                    ToolParameter("limit", "number", "Maximum number of events to return", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "create_calendar_event",
                description = "Creates a new calendar event with title, description, and timing.",
                category = ToolCategory.CALENDAR,
                riskLevel = RiskLevel.LEVEL_2,
                requiredPermissions = listOf(Manifest.permission.WRITE_CALENDAR),
                parameters = listOf(
                    ToolParameter("title", "string", "Title of the calendar event"),
                    ToolParameter("description", "string", "Event description", isRequired = false),
                    ToolParameter("start_time_minutes_from_now", "number", "Start offset in minutes", isRequired = false),
                    ToolParameter("duration_minutes", "number", "Event duration in minutes", isRequired = false)
                )
            )
        )

        // SYSTEM & TELEMETRY
        register(
            ToolDefinition(
                name = "get_battery_status",
                description = "Retrieves real-time battery level percentage, charging status, and temperature.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1
            )
        )
        register(
            ToolDefinition(
                name = "get_device_telemetry",
                description = "Retrieves hardware model, Android release, ColorOS info, and RAM metrics.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1
            )
        )
        register(
            ToolDefinition(
                name = "open_system_settings",
                description = "Opens system settings screens (wifi, bluetooth, battery, display, apps, general).",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("setting_type", "string", "Target setting screen: wifi, bluetooth, battery, general", isRequired = false)
                )
            )
        )

        // ACCESSIBILITY & AUTONOMOUS SCREEN NAVIGATION
        register(
            ToolDefinition(
                name = "perform_global_action",
                description = "Performs an authorized global UI action (BACK, HOME, RECENTS, NOTIFICATIONS).",
                category = ToolCategory.ACCESSIBILITY,
                riskLevel = RiskLevel.LEVEL_2,
                requiredSpecialAccess = "ACCESSIBILITY",
                parameters = listOf(
                    ToolParameter("action", "string", "Action to perform: BACK, HOME, RECENTS, NOTIFICATIONS")
                )
            )
        )
        register(
            ToolDefinition(
                name = "inspect_screen",
                description = "Inspects visible UI elements, buttons, input fields, and text in the foreground app.",
                category = ToolCategory.ACCESSIBILITY,
                riskLevel = RiskLevel.LEVEL_1,
                requiredSpecialAccess = "ACCESSIBILITY"
            )
        )
        register(
            ToolDefinition(
                name = "click_screen_element",
                description = "Clicks a semantic UI button or clickable element on screen by text or role.",
                category = ToolCategory.ACCESSIBILITY,
                riskLevel = RiskLevel.LEVEL_2,
                requiredSpecialAccess = "ACCESSIBILITY",
                parameters = listOf(
                    ToolParameter("keyword", "string", "Button text or description to click", isRequired = false),
                    ToolParameter("role", "string", "Element role: button, clickable_text, search_icon", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "enter_screen_text",
                description = "Enters text into an active or identified editable input field on screen.",
                category = ToolCategory.ACCESSIBILITY,
                riskLevel = RiskLevel.LEVEL_2,
                requiredSpecialAccess = "ACCESSIBILITY",
                parameters = listOf(
                    ToolParameter("text", "string", "Text to enter into the field"),
                    ToolParameter("query", "string", "Optional field hint or identifier", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "submit_screen_input",
                description = "Submits the active search query or form on screen.",
                category = ToolCategory.ACCESSIBILITY,
                riskLevel = RiskLevel.LEVEL_2,
                requiredSpecialAccess = "ACCESSIBILITY"
            )
        )
        register(
            ToolDefinition(
                name = "scroll_screen",
                description = "Scrolls screen forward (down) or backward (up).",
                category = ToolCategory.ACCESSIBILITY,
                riskLevel = RiskLevel.LEVEL_1,
                requiredSpecialAccess = "ACCESSIBILITY",
                parameters = listOf(
                    ToolParameter("forward", "boolean", "true for down/forward, false for up/backward", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "click_coordinates",
                description = "Touches or taps specific (x, y) screen coordinates to easily interact with any screen element.",
                category = ToolCategory.ACCESSIBILITY,
                riskLevel = RiskLevel.LEVEL_2,
                requiredSpecialAccess = "ACCESSIBILITY",
                parameters = listOf(
                    ToolParameter("x", "number", "X coordinate on screen in pixels (or 0..1000 if coord_space='normalized_1000')"),
                    ToolParameter("y", "number", "Y coordinate on screen in pixels (or 0..1000 if coord_space='normalized_1000')"),
                    ToolParameter("coord_space", "string", "Coordinate space: 'screen_px' (default) or 'normalized_1000'", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "execute_universal_task",
                description = "Executes an end-to-end multi-step autonomous Android task across WhatsApp, YouTube, Opera/Chrome browsers, or other apps following Understand -> Plan -> Observe -> Locate -> Act -> Verify -> Continue -> Report.",
                category = ToolCategory.APPLICATIONS,
                riskLevel = RiskLevel.LEVEL_2,
                parameters = listOf(
                    ToolParameter("directive", "string", "User natural language directive (e.g. 'WhatsApp par Kartik ko hello bhejo', 'Opera par Class 11th search karo', 'YouTube par PW Creation search karo aur first video par WOW comment karo')")
                )
            )
        )
        register(
            ToolDefinition(
                name = "execute_autonomous_task",
                description = "Decomposes and executes a multi-step autonomous screen navigation workflow across applications.",
                category = ToolCategory.ACCESSIBILITY,
                riskLevel = RiskLevel.LEVEL_3,
                requiredSpecialAccess = "ACCESSIBILITY",
                parameters = listOf(
                    ToolParameter("directive", "string", "User directive to execute autonomously (e.g. 'open youtube and search for science documentary')")
                )
            )
        )

        // INSTALLED MOBILE GAME COMPANION (e.g. Minecraft, Subway Surfers)
        register(
            ToolDefinition(
                name = "list_installed_games",
                description = "Scans and lists video games installed on the user's Android phone (such as Minecraft, Subway Surfers).",
                category = ToolCategory.APPLICATIONS,
                riskLevel = RiskLevel.LEVEL_1
            )
        )
        register(
            ToolDefinition(
                name = "launch_game",
                description = "Launches an installed mobile game on the phone (such as Minecraft 'com.mojang.minecraftpe').",
                category = ToolCategory.APPLICATIONS,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("game_name", "string", "Name or package of the installed mobile game to launch (e.g. 'minecraft')")
                )
            )
        )

        // SELF-EVOLUTION, RUNTIME FILE WORKSPACE & LIVE UI CUSTOMIZATION
        register(
            ToolDefinition(
                name = "list_system_files",
                description = "Lists all files inside Opera's runtime system workspace (skills, rules, notes, ui_theme.json, capabilities.json).",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1
            )
        )
        register(
            ToolDefinition(
                name = "read_system_file",
                description = "Reads the contents of a file inside Opera's runtime system workspace (e.g. 'ui_theme.json', 'skills/morning_mode.json', 'rules/style.txt').",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("path", "string", "Relative path inside opera_system/ (e.g. 'ui_theme.json' or 'skills/my_skill.json')")
                )
            )
        )
        register(
            ToolDefinition(
                name = "create_or_edit_system_file",
                description = "Creates or edits a file in Opera's internal runtime system (e.g. rules/*.txt, notes/*.txt, skills/*.json, ui_theme.json) and immediately hot-applies it at runtime.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("path", "string", "Relative path inside opera_system/ (e.g. 'rules/polite.txt', 'ui_theme.json', 'notes/todo.txt')"),
                    ToolParameter("content", "string", "Full file content (or line to append when append=true)"),
                    ToolParameter("append", "boolean", "Set true to append instead of overwriting", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "delete_system_file",
                description = "Deletes a file from Opera's runtime system workspace and reloads active capabilities/UI.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("path", "string", "Relative path inside opera_system/ to delete")
                )
            )
        )
        register(
            ToolDefinition(
                name = "register_dynamic_skill",
                description = "Creates and immediately installs a reusable multi-step automation skill/feature in Opera's system (skills/<id>.json) so Opera gains a brand-new capability usable directly in future commands.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("id", "string", "Snake-case unique identifier (e.g. 'study_mode')"),
                    ToolParameter("name", "string", "Human-readable skill title"),
                    ToolParameter("description", "string", "What this new feature does"),
                    ToolParameter("triggers_csv", "string", "Comma-separated trigger phrases (e.g. 'study mode, padhai shuru karo')"),
                    ToolParameter("steps_json", "string", "JSON array string of steps, e.g. [{\"tool\":\"adjust_volume\",\"args\":{\"direction\":\"MUTE\"}},{\"tool\":\"open_application\",\"args\":{\"package_name\":\"youtube\"}}]"),
                    ToolParameter("response_template", "string", "Natural confirmation message after running the skill", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "apply_live_ui_customization",
                description = "Immediately customizes Opera's live UI (colors, theme, chat wallpaper/background image, titles, welcome message, composer placeholder, corner radius, floating HUD colors) or resets UI back to default.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("reset_default", "boolean", "Set true to reset all UI customizations back to default", isRequired = false),
                    ToolParameter("app_title", "string", "Assistant header/brand title (default 'OPERA')", isRequired = false),
                    ToolParameter("top_bar_title", "string", "Top bar title (default 'New chat')", isRequired = false),
                    ToolParameter("welcome_message", "string", "Custom welcome message when chat starts", isRequired = false),
                    ToolParameter("composer_placeholder", "string", "Input box placeholder hint", isRequired = false),
                    ToolParameter("bg_color_hex", "string", "Main screen background hex color e.g. '#0F172A'", isRequired = false),
                    ToolParameter("panel_color_hex", "string", "Drawer/panel background hex color", isRequired = false),
                    ToolParameter("bubble_color_hex", "string", "User message bubble hex color", isRequired = false),
                    ToolParameter("accent_color_hex", "string", "Primary accent hex color e.g. '#EC4899'", isRequired = false),
                    ToolParameter("text_color_hex", "string", "Main text hex color", isRequired = false),
                    ToolParameter("composer_bg_hex", "string", "Bottom input bar hex color", isRequired = false),
                    ToolParameter("corner_radius_dp", "integer", "Corner radius in dp (8 to 36)", isRequired = false),
                    ToolParameter("floating_accent_hex", "string", "Floating CC overlay accent hex color", isRequired = false),
                    ToolParameter("floating_opacity", "number", "Floating CC overlay opacity (0.2 to 0.95)", isRequired = false),
                    ToolParameter("chat_background_image", "string", "Pass 'latest' to set the user's latest attached image as chat wallpaper, 'clear' to remove wallpaper, or a valid local file path", isRequired = false),
                    ToolParameter("chat_background_opacity", "number", "Wallpaper image visibility alpha (0.15 to 0.95, default 0.42)", isRequired = false),
                    ToolParameter("suggestion_cards_json", "string", "Optional JSON array of quick cards [{\"title\":\"...\",\"subtitle\":\"...\",\"prompt\":\"...\"}]", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "get_self_capabilities",
                description = "Retrieves the live list of ALL powers, tools, custom skills, active rules, aliases, patches, and UI customization options Opera currently possesses.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1
            )
        )
        register(
            ToolDefinition(
                name = "save_app_alias",
                description = "Self-healing tool: permanently maps any app name or nickname to an exact Android package name in app_aliases.json (fixes misrouted app launches without rebuilding).",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("alias", "string", "Spoken app name or nickname (e.g. 'chatgpt', 'mera browser', 'ai')"),
                    ToolParameter("package_name", "string", "Exact Android package name discovered from list_installed_applications (e.g. 'com.openai.chatgpt')")
                )
            )
        )
        register(
            ToolDefinition(
                name = "save_command_patch",
                description = "Self-healing tool: fixes misbehaving or custom command phrases in command_patches.json by routing a pattern directly to a tool (or 'route_to_gemini' to bypass rigid shortcuts).",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("id", "string", "Unique snake-case patch ID"),
                    ToolParameter("pattern", "string", "Phrase or regex pattern to match"),
                    ToolParameter("match_type", "string", "'exact', 'contains', or 'regex'", isRequired = false),
                    ToolParameter("target_tool", "string", "Target tool name to execute or 'route_to_gemini'"),
                    ToolParameter("args_json", "string", "JSON object string of arguments for target_tool (e.g. '{\"package_name\":\"com.openai.chatgpt\"}')", isRequired = false),
                    ToolParameter("response_template", "string", "Optional confirmation response", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "run_self_diagnostics",
                description = "Diagnoses Opera's live system health: Accessibility status, Overlay permission, API keys, installed skills, app aliases, command patches, rules, and UI overrides.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1
            )
        )
        register(
            ToolDefinition(
                name = "search_google",
                description = "Opens Google or searches Google for a query directly in Chrome (or default browser).",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("query", "string", "Search query to look up on Google (leave empty to just open Google home page in browser)", isRequired = false),
                    ToolParameter("browser_package", "string", "Optional browser package e.g. 'com.android.chrome'", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "dev_bridge_status",
                description = "Full-Developer Tool: Checks connection to Opera's PC Full-Repo Build Bridge (`opera_dev_bridge.py`), Gradle availability, and connected devices.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1
            )
        )
        register(
            ToolDefinition(
                name = "configure_dev_bridge",
                description = "Configures the PC Dev Bridge URL (e.g. 'http://127.0.0.1:8765' for USB/ADB or 'http://192.168.1.10:8765' over Wi-Fi).",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("url", "string", "HTTP base URL of the PC Dev Bridge")
                )
            )
        )
        register(
            ToolDefinition(
                name = "dev_list_source_files",
                description = "Full-Developer Tool: Lists real Kotlin, Compose UI, XML, or Gradle source files inside Opera's Android codebase.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("subdir", "string", "Relative subfolder e.g. 'app/src/main/kotlin'", isRequired = false),
                    ToolParameter("ext", "string", "Optional extension filter e.g. '.kt'", isRequired = false),
                    ToolParameter("query", "string", "Optional filename substring filter", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "dev_search_source_code",
                description = "Full-Developer Tool: Searches classes, functions, tools, and UI code across Opera's entire Kotlin/XML repository.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("query", "string", "Keyword or symbol name to search"),
                    ToolParameter("subdir", "string", "Optional subfolder (default 'app/src/main')", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "dev_read_source_file",
                description = "Full-Developer Tool: Reads line-numbered Kotlin/XML/Gradle source code from any file in Opera's codebase before editing.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("path", "string", "Relative project path e.g. 'app/src/main/kotlin/ai/jarvis/app/MainActivity.kt'"),
                    ToolParameter("start_line", "integer", "1-based start line (default 1)", isRequired = false),
                    ToolParameter("end_line", "integer", "1-based end line (default start_line + 149)", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "dev_write_source_file",
                description = "Full-Developer Tool: Creates a new Kotlin/Compose/Backend source file or replaces a full file in Opera's codebase (auto-creates backup).",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("path", "string", "Relative project path e.g. 'app/src/main/kotlin/ai/jarvis/app/custom/MyFeature.kt'"),
                    ToolParameter("content", "string", "Complete file source code")
                )
            )
        )
        register(
            ToolDefinition(
                name = "dev_edit_source_file",
                description = "Full-Developer Tool: Surgically edits any existing Kotlin/Compose/Backend/Gradle source file by replacing exact target code with replacement code (auto-creates backup).",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("path", "string", "Relative project path"),
                    ToolParameter("target", "string", "Exact existing verbatim code block to replace"),
                    ToolParameter("replacement", "string", "New replacement code block"),
                    ToolParameter("replace_all", "boolean", "Replace all occurrences (default false)", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "dev_rollback_source_file",
                description = "Full-Developer Tool: Restores the latest automatic backup of a source file if an edit needs to be reverted.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("path", "string", "Relative project path to restore")
                )
            )
        )
        register(
            ToolDefinition(
                name = "dev_build_and_deploy",
                description = "Full-Developer Tool: Compiles Opera's Android APK (`assembleDebug`), returns exact Kotlin compiler errors if any (so you can fix them), or deploys & relaunches the new APK on the device.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("install", "boolean", "Whether to deploy via ADB after build succeeds (default true)", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "create_mini_app",
                description = "On-Device Standalone Feature Builder: Writes and immediately launches a full interactive HTML5/CSS/JS Mini-App inside Opera (works anywhere with zero PC!). Can call window.OperaBridge.speak(text), runOperaCommand(cmd), readFile(path), writeFile(path, content).",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("id", "string", "Unique snake_case mini-app ID (e.g. 'expense_tracker', 'pomodoro_timer')"),
                    ToolParameter("title", "string", "Visible header title for the mini-app"),
                    ToolParameter("html_content", "string", "Complete responsive dark-themed HTML5+CSS+JS source code"),
                    ToolParameter("open_now", "boolean", "Whether to open the mini-app immediately (default true)", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "open_mini_app",
                description = "Launches a previously created standalone HTML5/JS Mini-App inside Opera.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("id", "string", "Mini-app ID to open (or 'list' to list saved mini-apps)")
                )
            )
        )
        register(
            ToolDefinition(
                name = "start_background_watcher",
                description = "Starts Opera's 2nd Background Screen-Watcher AI for time-consuming or continuous tasks (e.g., waiting for ChatGPT to finish generating an image then downloading it, monitoring an active chat for new incoming replies, or waiting for a download to complete then opening it). Keeps screen awake and shows glowing 'Online' status on the floating button; automatically wakes Opera and speaks when ready.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("watch_condition", "string", "Exact screen/visual condition the 2nd Watcher AI should wait for (e.g. 'ChatGPT image generation finishes and image/Download button appears' or 'New incoming message arrives in current chat')"),
                    ToolParameter("follow_up_instruction", "string", "Exact action Opera should execute as soon as watch_condition is met (e.g. 'Download/save the generated image in ChatGPT and speak confirmation' or 'Read the new message and send a warm reply')"),
                    ToolParameter("mode", "string", "'once' for single async completion (image gen, file download) OR 'continuous' for ongoing chat/live screen handling", isRequired = false),
                    ToolParameter("target_app", "string", "Optional package/app hint e.g. 'com.openai.chatgpt' or 'com.whatsapp'", isRequired = false),
                    ToolParameter("duration_seconds", "integer", "Optional auto-stop timer in seconds for timed tasks (e.g. 120 for 2 minutes)", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "stop_background_watcher",
                description = "Stops the active 2nd Background Screen-Watcher AI and turns off the glowing 'Online' status.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1
            )
        )
        register(
            ToolDefinition(
                name = "configure_github_cloud",
                description = "Configures user's GitHub repository and Personal Access Token locally on the device for Zero-PC Cloud Self-Build via GitHub Actions.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("owner", "string", "GitHub username or organization"),
                    ToolParameter("repo", "string", "GitHub repository name"),
                    ToolParameter("token", "string", "GitHub Personal Access Token (stored locally in SharedPreferences)"),
                    ToolParameter("branch", "string", "Branch name (default 'main')", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "cloud_dev_status",
                description = "Zero-PC Cloud Developer Tool: Checks GitHub repo connection and recent GitHub Actions APK build runs.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1
            )
        )
        register(
            ToolDefinition(
                name = "cloud_list_files",
                description = "Zero-PC Cloud Developer Tool: Lists source, resource, Gradle, manifest, and workflow files across Opera's entire GitHub repository.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("subdir", "string", "Optional folder prefix (leave empty for entire repo)", isRequired = false),
                    ToolParameter("query", "string", "Optional filename substring filter", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "cloud_search_code",
                description = "Zero-PC Cloud Developer Tool: Searches ALL Kotlin/XML/Gradle/Manifest/Workflow files across Opera's entire GitHub repo for any keyword/button/label/symbol and returns exact file paths and line numbers (use this FIRST when you don't know which file has a UI element or feature).",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("query", "string", "Keyword, UI label, or symbol to search e.g. 'DeepThink', 'Draft a reply', 'Upload Media'"),
                    ToolParameter("subdir", "string", "Optional folder prefix (leave empty to search entire repo)", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "cloud_read_file",
                description = "Zero-PC Cloud Developer Tool: Reads line-numbered Kotlin/Compose/XML/Gradle file directly from GitHub repo.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("path", "string", "Relative repo path e.g. 'app/src/main/kotlin/ai/jarvis/app/MainActivity.kt'"),
                    ToolParameter("start_line", "integer", "1-based start line (default 1)", isRequired = false),
                    ToolParameter("end_line", "integer", "1-based end line (default start_line + 149)", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "cloud_edit_file",
                description = "Zero-PC Cloud Developer Tool: Surgically edits any file in Opera's GitHub repo and commits it to trigger a free GitHub Actions cloud APK build.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("path", "string", "Relative repo path"),
                    ToolParameter("target", "string", "Exact existing verbatim code block to replace"),
                    ToolParameter("replacement", "string", "New replacement code block"),
                    ToolParameter("commit_message", "string", "Git commit message", isRequired = false),
                    ToolParameter("replace_all", "boolean", "Replace all occurrences (default false)", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "cloud_write_file",
                description = "Zero-PC Cloud Developer Tool: Creates or replaces a full file in Opera's GitHub repo and commits it to trigger GitHub Actions cloud APK build.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("path", "string", "Relative repo path"),
                    ToolParameter("content", "string", "Complete file contents"),
                    ToolParameter("commit_message", "string", "Git commit message", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "cloud_build_status",
                description = "Zero-PC Cloud Developer Tool: Checks the latest GitHub Actions APK build status; if failed, returns exact Kotlin compiler error lines so Opera can fix and re-commit.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("wait", "boolean", "Set true to wait/poll until build completes (default false)", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "cloud_download_and_install_apk",
                description = "Zero-PC Cloud Developer Tool: Waits for GitHub Actions build if running, downloads the compiled APK from 'opera-latest' release, and opens Android's 1-Tap Update Installer.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("wait", "boolean", "Wait if build is currently queued/running (default true)", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "open_floating_pose_editor",
                description = "Opens the local Floating Character Pose Studio screen where the user can upload Image/GIF/Video poses (with auto black-background removal), select feeling (idle/blink/happy/sad/angry/sorry/working/speaking), preview a live trial, and click SET OK — zero cloud build needed.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1
            )
        )
        register(
            ToolDefinition(
                name = "set_floating_character_pose",
                description = "Instantly switches the active feeling/pose of the Free-Floating AI Character locally (idle, blink, happy, sad, angry, sorry, working, speaking, listening) or resets a pose without needing a cloud build.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("feeling", "string", "Feeling/pose name: idle, blink, happy, sad, angry, sorry, working, speaking, listening"),
                    ToolParameter("reset", "boolean", "Set true to reset this feeling pose back to default", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "open_deep_link",
                description = "Layer 2 (App APIs / Deep Links): Executes a direct URI/deep link into an app (e.g. vnd.youtube:, https://wa.me/, spotify:, geo:, tel:, mailto:, market://) without needing slow UI clicks.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("uri", "string", "The deep link or URL to open"),
                    ToolParameter("package_name", "string", "Optional target package name", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "share_content_intent",
                description = "Layer 1 (Android Intents): Shares text/links cleanly via Android's native ACTION_SEND intent.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("text", "string", "Text or link to share"),
                    ToolParameter("title", "string", "Chooser title", isRequired = false),
                    ToolParameter("package_name", "string", "Optional target app package", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "query_content_provider",
                description = "Layer 3 (Content Providers): Queries authorized app data directly (contacts, call_log, sms, media_images, media_audio, media_video).",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("domain", "string", "One of: contacts, call_log, sms, media_images, media_audio, media_video"),
                    ToolParameter("search", "string", "Optional filter query", isRequired = false),
                    ToolParameter("limit", "integer", "Max results (default 10)", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "execute_privileged_shell",
                description = "Layer 4 & 5 (Shizuku / Authorized ADB Shell): Executes authorized device-level shell commands (settings, am, pm, cmd, dumpsys, getprop) before falling back to Accessibility UI.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("command", "string", "Shell command to run")
                )
            )
        )

        // REGISTER ALIASES FOR COMPATIBILITY
        registerAlias("list_installed_launchable_apps", "list_installed_applications")
        registerAlias("get_device_information", "get_device_telemetry")
        registerAlias("open_supported_system_settings", "open_system_settings")
        registerAlias("initiate_call_with_confirmation", "initiate_call")
        registerAlias("send_message_with_confirmation", "send_direct_sms")
        registerAlias("delete_file_with_confirmation", "delete_file")
        registerAlias("get_current_location_with_permission", "get_current_location")
        registerAlias("search_contact", "search_contacts")
        registerAlias("get_recent_notifications", "read_notifications")
        registerAlias("perform_authorized_ui_action", "perform_global_action")
        registerAlias("read_screen", "inspect_screen")
        registerAlias("click_element", "click_screen_element")
        registerAlias("touch_screen", "click_coordinates")

        register(
            ToolDefinition(
                name = "set_mic_state",
                description = "Disables or enables OPERA's microphone and background wake-word listening. Set enabled=false when the user says 'disable mic', 'mic band karo', 'mic off', 'mute mic', or 'kuch mat suno'. Set enabled=true when the user says 'enable mic', 'mic on', or 'mic chalu karo'.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("enabled", "boolean", "false to completely disable mic & stop listening; true to re-enable mic", isRequired = true)
                )
            )
        )
        register(
            ToolDefinition(
                name = "learn_app",
                description = "Checks an app on the device, searches its online details and latest Android UI layout, analyzes all click flows/features/deep-links, and saves it permanently into OPERA's system (opera_system/app_knowledge/) so OPERA can use the complete app without any issue.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("app_name", "string", "Name or package name of the app to learn (e.g. 'Play Store', 'WhatsApp', 'Instagram')", isRequired = true)
                )
            )
        )
        register(
            ToolDefinition(
                name = "list_learned_apps",
                description = "Lists all apps that OPERA has already analyzed and saved in opera_system/app_knowledge/ along with their features and click flows.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1
            )
        )
        register(
            ToolDefinition(
                name = "send_whatsapp_media",
                description = "Directly sends any image, audio, video, PDF, or file to a WhatsApp contact using Android Intent + FileProvider + MediaStore search + auto-Send.",
                category = ToolCategory.MESSAGES,
                riskLevel = RiskLevel.LEVEL_2,
                parameters = listOf(
                    ToolParameter("contact_name", "string", "WhatsApp contact name or phone number", isRequired = true),
                    ToolParameter("file_query", "string", "File path, filename keyword (e.g. 'resume.pdf', 'song'), 'latest' for attached image, or 'photo'/'audio'/'video'/'file'", isRequired = true),
                    ToolParameter("caption", "string", "Optional caption text to send with the media/file", isRequired = false),
                    ToolParameter("media_type", "string", "Optional hint: auto, image, audio, video, file", isRequired = false)
                )
            )
        )
        registerAlias("send_whatsapp_file", "send_whatsapp_media")
        register(
            ToolDefinition(
                name = "learn_all_installed_apps",
                description = "Scans ALL installed apps on the user's phone, inspects their activities/deep-links/share capabilities, enriches top apps online, and generates opera_system/app_knowledge/*.json files for the entire device.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1
            )
        )
        register(
            ToolDefinition(
                name = "share_media_to_app",
                description = "Shares/sends any local file, image, audio, video, or PDF directly to any installed/learned app (e.g. Telegram, Instagram, Gmail, Drive, WhatsApp) via Android ACTION_SEND + MediaStore.",
                category = ToolCategory.APPLICATIONS,
                riskLevel = RiskLevel.LEVEL_2,
                parameters = listOf(
                    ToolParameter("app_name", "string", "Target app name or package (e.g. 'Telegram', 'Instagram', 'Gmail', 'WhatsApp')", isRequired = true),
                    ToolParameter("file_query", "string", "File path, filename keyword, 'latest', or 'photo'/'audio'/'video'/'file'", isRequired = true),
                    ToolParameter("caption", "string", "Optional text/caption to attach", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "confirm_screen_popup",
                description = "Automatically scans all active/overlay windows (including Play Store 'Download large app over mobile network -> OK', permission prompts, bottom sheets) and clicks confirmation buttons like 'OK', 'Download now', 'Allow', 'Continue', 'Got it', 'Accept', 'Confirm'.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("preferred_button", "string", "Optional preferred button label e.g. 'OK', 'Download now', 'Allow'", isRequired = false)
                )
            )
        )
        register(
            ToolDefinition(
                name = "save_memory_item",
                description = "Saves a persistent memory/fact/instruction into OPERA's Memory Bar (shared across all new chats). Both User and AI can add items here.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("title", "string", "Short title for the memory item", isRequired = true),
                    ToolParameter("content", "string", "Detailed information or rule to remember permanently", isRequired = true)
                )
            )
        )
        register(
            ToolDefinition(
                name = "list_memory_items",
                description = "Lists all saved notes and attached media files in OPERA's persistent Memory Bar.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1
            )
        )
        register(
            ToolDefinition(
                name = "delete_memory_item",
                description = "Deletes an item from OPERA's Memory Bar by its ID or title.",
                category = ToolCategory.SYSTEM,
                riskLevel = RiskLevel.LEVEL_1,
                parameters = listOf(
                    ToolParameter("id_or_title", "string", "ID or title of the memory item to delete", isRequired = true)
                )
            )
        )
    }

    private fun registerAlias(aliasName: String, canonicalName: String) {
        val canonical = tools[canonicalName] ?: return
        tools[aliasName] = canonical.copy(name = aliasName)
    }

    fun register(tool: ToolDefinition) {
        tools[tool.name] = tool
    }

    fun getTool(name: String): ToolDefinition? = tools[name]

    fun isToolEnabled(name: String): Boolean = tools[name]?.isEnabled ?: false

    fun getAllTools(): List<ToolDefinition> = tools.values.distinctBy { it.name }

    fun getEnabledTools(): List<ToolDefinition> = tools.values.filter { it.isEnabled }.distinctBy { it.name }

    fun setToolEnabled(name: String, enabled: Boolean) {
        tools[name]?.let {
            it.isEnabled = enabled
            prefs.edit().putBoolean("tool_enabled_$name", enabled).apply()
        }
    }

    private fun loadEnabledStates() {
        tools.values.forEach { tool ->
            tool.isEnabled = prefs.getBoolean("tool_enabled_${tool.name}", true)
        }
    }
}
