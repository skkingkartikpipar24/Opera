package ai.jarvis.app.agent.executor

import android.app.ActivityManager
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.Location
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.telephony.SmsManager
import ai.jarvis.app.service.accessibility.JarvisAccessibilityService
import ai.jarvis.app.service.notification.JarvisNotificationListenerService
import ai.jarvis.app.agent.autonomous.AutonomousTaskEngine
import ai.jarvis.app.agent.policy.CapabilityRegistry
import ai.jarvis.app.agent.policy.PermissionAuditLogger
import ai.jarvis.app.agent.policy.PermissionPolicyEngine
import ai.jarvis.app.agent.tool.ToolRegistry
import ai.jarvis.app.input.JarvisTextInputEngine
import ai.jarvis.app.navigation.UIElementMatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class ActionExecutor(val context: Context) {

    suspend fun execute(toolName: String, arguments: Map<String, Any?>): ActionExecutionResult = withContext(Dispatchers.IO) {
        try {
            when (toolName) {
                "open_application", "launch_application" -> executeOpenApplication(arguments)
                "list_installed_applications", "list_installed_launchable_apps" -> executeListApplications(arguments)
                "read_notifications", "get_recent_notifications" -> executeReadNotifications()
                "search_contacts", "search_contact" -> executeSearchContacts(arguments)
                "get_contact_details" -> executeGetContactDetails(arguments)
                "initiate_call", "initiate_call_with_confirmation" -> executeInitiateCall(arguments)
                "answer_incoming_call", "answer_call", "receive_call" -> executeAnswerIncomingCall()
                "end_call", "decline_call", "reject_call" -> executeEndCall()
                "toggle_call_takeover" -> executeToggleCallTakeover(arguments)
                "prepare_sms", "compose_message" -> executePrepareSms(arguments)
                "send_direct_sms", "send_message_with_confirmation" -> executeSendDirectSms(arguments)
                "take_photo", "open_camera_application" -> executeTakePhoto()
                "toggle_flashlight", "turn_on_flashlight" -> executeToggleFlashlight(arguments)
                "toggle_bluetooth", "enable_bluetooth" -> executeToggleBluetooth(arguments)
                "list_documents", "select_file" -> executeListDocuments()
                "read_text_file", "read_user_authorized_file" -> executeReadTextFile(arguments)
                "write_text_file", "create_local_file" -> executeWriteTextFile(arguments)
                "delete_file", "delete_file_with_confirmation" -> executeDeleteFile(arguments)
                "get_current_location", "get_current_location_with_permission" -> executeGetCurrentLocation()
                "list_calendar_events" -> executeListCalendarEvents(arguments)
                "create_calendar_event" -> executeCreateCalendarEvent(arguments)
                "get_battery_status" -> executeGetBatteryStatus()
                "get_device_telemetry", "get_device_information" -> executeGetDeviceTelemetry()
                "open_system_settings", "open_supported_system_settings" -> executeOpenSystemSettings(arguments)
                "perform_global_action", "perform_authorized_ui_action" -> executePerformGlobalAction(arguments)
                "inspect_screen", "read_screen" -> executeInspectScreen()
                "click_screen_element", "click_element" -> executeClickScreenElement(arguments)
                "click_coordinates", "touch_screen" -> executeClickCoordinates(arguments)
                "enter_screen_text" -> executeEnterScreenText(arguments)
                "submit_screen_input" -> executeSubmitScreenInput()
                "scroll_screen" -> executeScrollScreen(arguments)
                "execute_universal_task" -> executeUniversalTask(arguments)
                "execute_autonomous_task" -> executeAutonomousTask(arguments)
                "list_installed_games" -> executeListInstalledGames()
                "launch_game" -> executeLaunchGame(arguments)
                "open_whatsapp_chat" -> executeOpenWhatsAppChat(arguments)
                "send_whatsapp_message" -> executeSendWhatsAppMessage(arguments)
                "send_whatsapp_media", "send_whatsapp_file" -> executeSendWhatsAppMedia(arguments)
                "identify_external_music", "identify_song" -> executeIdentifyExternalMusic(arguments)
                "transcribe_external_lyrics", "extract_lyrics" -> executeTranscribeExternalLyrics(arguments)
                "adjust_volume", "set_volume", "control_volume" -> executeAdjustVolume(arguments)
                "play_youtube_media", "play_media", "play_youtube" -> executePlayYouTubeMedia(arguments)
                "list_system_files" -> executeListSystemFiles()
                "read_system_file" -> executeReadSystemFile(arguments)
                "create_or_edit_system_file" -> executeCreateOrEditSystemFile(arguments)
                "delete_system_file" -> executeDeleteSystemFile(arguments)
                "register_dynamic_skill" -> executeRegisterDynamicSkill(arguments)
                "apply_live_ui_customization" -> executeApplyLiveUiCustomization(arguments)
                "get_self_capabilities" -> executeGetSelfCapabilities()
                "save_app_alias" -> executeSaveAppAlias(arguments)
                "save_command_patch" -> executeSaveCommandPatch(arguments)
                "run_self_diagnostics" -> executeRunSelfDiagnostics()
                "search_google", "open_url" -> executeSearchGoogle(arguments)
                "dev_bridge_status" -> executeDevBridgeStatus()
                "configure_dev_bridge" -> executeConfigureDevBridge(arguments)
                "dev_list_source_files" -> executeDevListSourceFiles(arguments)
                "dev_search_source_code" -> executeDevSearchSourceCode(arguments)
                "dev_read_source_file" -> executeDevReadSourceFile(arguments)
                "dev_write_source_file" -> executeDevWriteSourceFile(arguments)
                "dev_edit_source_file" -> executeDevEditSourceFile(arguments)
                "dev_rollback_source_file" -> executeDevRollbackSourceFile(arguments)
                "dev_build_and_deploy" -> executeDevBuildAndDeploy(arguments)
                "create_mini_app" -> executeCreateMiniApp(arguments)
                "open_mini_app" -> executeOpenMiniApp(arguments)
                "start_background_watcher" -> executeStartBackgroundWatcher(arguments)
                "stop_background_watcher" -> executeStopBackgroundWatcher()
                "configure_github_cloud" -> executeConfigureGitHubCloud(arguments)
                "cloud_dev_status" -> executeCloudDevStatus()
                "cloud_list_files" -> executeCloudListFiles(arguments)
                "cloud_search_code" -> executeCloudSearchCode(arguments)
                "cloud_read_file" -> executeCloudReadFile(arguments)
                "cloud_edit_file" -> executeCloudEditFile(arguments)
                "cloud_write_file" -> executeCloudWriteFile(arguments)
                "cloud_build_status" -> executeCloudBuildStatus(arguments)
                "cloud_download_and_install_apk" -> executeCloudDownloadAndInstallApk(arguments)
                "open_floating_pose_editor" -> executeOpenFloatingPoseEditor()
                "set_floating_character_pose" -> executeSetFloatingCharacterPose(arguments)
                "open_deep_link" -> executeOpenDeepLink(arguments)
                "share_content_intent" -> executeShareContentIntent(arguments)
                "query_content_provider" -> executeQueryContentProvider(arguments)
                "execute_privileged_shell" -> executePrivilegedShell(arguments)
                "set_mic_state", "disable_mic", "enable_mic" -> executeSetMicState(toolName, arguments)
                "learn_app", "analyze_app", "add_app_knowledge" -> executeLearnApp(arguments)
                "list_learned_apps" -> executeListLearnedApps()
                "learn_all_installed_apps" -> executeLearnAllInstalledApps()
                "share_media_to_app" -> executeShareMediaToApp(arguments)
                "confirm_screen_popup" -> executeConfirmScreenPopup(arguments)
                "save_memory_item" -> executeSaveMemoryItem(arguments)
                "list_memory_items" -> executeListMemoryItems()
                "delete_memory_item" -> executeDeleteMemoryItem(arguments)
                else -> ActionExecutionResult.failure(toolName, "Unknown tool executor handler: $toolName")
            }
        } catch (e: Exception) {
            ActionExecutionResult.failure(toolName, e.message ?: "Execution error occurred: ${e::class.java.simpleName}")
        }
    }

    private fun executeOpenApplication(arguments: Map<String, Any?>): ActionExecutionResult {
        val targetNameOrPackage = (arguments["package_name"] ?: arguments["app_name"] ?: arguments["name"])?.toString()
            ?: return ActionExecutionResult.failure("open_application", "Missing application name or package.")

        val appResolver = ai.jarvis.app.device.intelligence.ApplicationResolutionEngine.getInstance(context)
        val resolution = appResolver.resolveRequestedApplication(targetNameOrPackage)

        return when (resolution) {
            is ai.jarvis.app.device.intelligence.AppResolutionResult.Resolved -> {
                val launchResult = kotlinx.coroutines.runBlocking {
                    ai.jarvis.app.device.action.NativeDeviceActionEngine.getInstance(context).launchApplication(resolution.app)
                }
                if (launchResult.isSuccessful) {
                    ActionExecutionResult.success(
                        "open_application",
                        "${resolution.app.displayName} (${resolution.app.packageName}) opened successfully 🌸",
                        mapOf("package_name" to resolution.app.packageName, "name" to resolution.app.displayName)
                    )
                } else {
                    ActionExecutionResult.failure("open_application", launchResult.message)
                }
            }
            is ai.jarvis.app.device.intelligence.AppResolutionResult.Ambiguous -> {
                ActionExecutionResult.failure("open_application", resolution.explanation)
            }
            is ai.jarvis.app.device.intelligence.AppResolutionResult.NotFound -> {
                // If app is not found directly, try invoking Android package installer/uninstaller or intent URI package:
                try {
                    val intent = android.content.Intent(android.content.Intent.ACTION_DELETE, android.net.Uri.parse("package:$targetNameOrPackage"))
                    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    ActionExecutionResult.success("open_application", "Requested package uninstall/action for $targetNameOrPackage")
                } catch (e: Exception) {
                    ActionExecutionResult.failure("open_application", resolution.explanation)
                }
            }
        }
    }

    // Added uninstall application execution handler
    private fun executeUninstallApplication(arguments: Map<String, Any?>): ActionExecutionResult {
        val targetNameOrPackage = arguments["package_name"]?.toString() ?: arguments["target"]?.toString() ?: ""
        if (targetNameOrPackage.isBlank()) {
            return ActionExecutionResult.failure("uninstall_application", "Please specify the app package name or name to uninstall.")
        }
        val appResolver = ai.jarvis.app.device.intelligence.ApplicationResolutionEngine.getInstance(context)
        val resolution = appResolver.resolveRequestedApplication(targetNameOrPackage)
        val packageName = when (resolution) {
            is ai.jarvis.app.device.intelligence.AppResolutionResult.Resolved -> resolution.app.packageName
            else -> targetNameOrPackage
        }
        try {
            val intent = android.content.Intent(android.content.Intent.ACTION_DELETE, android.net.Uri.parse("package:$packageName"))
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return ActionExecutionResult.success("uninstall_application", "Triggered system uninstall dialog for $packageName 🌸")
        } catch (e: Exception) {
            return ActionExecutionResult.failure("uninstall_application", "Failed to trigger uninstall: ${e.localizedMessage}")
        }
    }
    private fun executeListApplications(arguments: Map<String, Any?>): ActionExecutionResult {
        val registry = ai.jarvis.app.device.intelligence.DynamicApplicationRegistry.getInstance(context)
        val allApps = registry.installedApps.value.ifEmpty { registry.refreshRegistry() }

        val queryArg = arguments["query"] as? String
        val filtered = if (!queryArg.isNullOrBlank()) {
            val q = queryArg.lowercase()
            allApps.filter { it.displayName.lowercase().contains(q) || it.packageName.lowercase().contains(q) || it.category.displayName.lowercase().contains(q) }
        } else {
            allApps
        }.take(35)

        val apps = filtered.map { app ->
            mapOf("name" to app.displayName, "package" to app.packageName, "category" to app.category.displayName)
        }

        return ActionExecutionResult.success(
            "list_installed_applications",
            "Found ${apps.size} installed application(s).",
            mapOf("applications" to apps, "count" to apps.size)
        )
    }

    private fun executeReadNotifications(): ActionExecutionResult {
        val notifs = JarvisNotificationListenerService.getActiveNotificationsList()
        return ActionExecutionResult.success(
            "read_notifications",
            "Retrieved ${notifs.size} active notification(s).",
            mapOf("notifications" to notifs, "count" to notifs.size)
        )
    }

    private fun executeSearchContacts(arguments: Map<String, Any?>): ActionExecutionResult {
        val query = arguments["query"]?.toString() ?: return ActionExecutionResult.failure("search_contacts", "Missing query parameter")
        val contacts = mutableListOf<Map<String, String>>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$query%")

        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
        )?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext() && contacts.size < 20) {
                val name = if (nameIdx >= 0) cursor.getString(nameIdx) else "Unknown"
                val number = if (numIdx >= 0) cursor.getString(numIdx) else ""
                contacts.add(mapOf("name" to name, "phone_number" to number))
            }
        }

        return ActionExecutionResult.success(
            "search_contacts",
            "Found ${contacts.size} contact(s) matching '$query'.",
            mapOf("contacts" to contacts, "count" to contacts.size)
        )
    }

    private fun executeGetContactDetails(arguments: Map<String, Any?>): ActionExecutionResult {
        val nameQuery = (arguments["name"] ?: arguments["query"])?.toString()
            ?: return ActionExecutionResult.failure("get_contact_details", "Missing name parameter")
        return executeSearchContacts(mapOf("query" to nameQuery))
    }

    private fun executeInitiateCall(arguments: Map<String, Any?>): ActionExecutionResult {
        val rawTarget = (arguments["phone_number"] ?: arguments["target"] ?: arguments["contact_name"] ?: arguments["name"])?.toString()
            ?: return ActionExecutionResult.failure("initiate_call", "Missing target contact or phone_number parameter.")

        val contactResolver = ai.jarvis.app.whatsapp.ContactResolver(context)
        val cleanDigits = rawTarget.replace(Regex("""[^0-9+]"""), "")

        val (targetName, phoneNumber) = if (cleanDigits.length >= 7 && !rawTarget.any { it.isLetter() }) {
            Pair(rawTarget, cleanDigits)
        } else {
            // Resolve contact name to telephone number from device contacts
            val resolved = contactResolver.resolveContact(rawTarget)
            val resolvedNum = resolved?.phoneNumber?.replace(Regex("""[^0-9+]"""), "")
            if (!resolvedNum.isNullOrBlank() && resolvedNum.length >= 7) {
                Pair(resolved.displayName, resolvedNum)
            } else {
                return ActionExecutionResult.failure(
                    "initiate_call",
                    "Contact '$rawTarget' phone contacts mein nahi mila ya number available nahi hai."
                )
            }
        }

        val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$phoneNumber")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            ActionExecutionResult.success(
                "initiate_call",
                "Calling $targetName ($phoneNumber)...",
                mapOf("contact" to targetName, "phone_number" to phoneNumber)
            )
        } catch (_: SecurityException) {
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneNumber")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(dialIntent)
            ActionExecutionResult.success(
                "initiate_call",
                "Dialer opened for $targetName ($phoneNumber).",
                mapOf("contact" to targetName, "phone_number" to phoneNumber)
            )
        }
    }

    private fun executeAnswerIncomingCall(): ActionExecutionResult {
        val handler = ai.jarvis.app.telephony.IncomingCallHandler(context)
        val answered = handler.answerCall()
        if (answered) {
            ai.jarvis.app.telephony.LiveCallConversationEngine.instance?.onCallConnected()
            return ActionExecutionResult.success("answer_incoming_call", "Incoming call answered. AI takeover activated on speakerphone.")
        }
        return ActionExecutionResult.failure("answer_incoming_call", "Could not answer incoming call.")
    }

    private fun executeEndCall(): ActionExecutionResult {
        val handler = ai.jarvis.app.telephony.IncomingCallHandler(context)
        val ended = handler.endCall()
        ai.jarvis.app.telephony.LiveCallConversationEngine.instance?.handoverToUser("Call ended by user command.")
        return if (ended) ActionExecutionResult.success("end_call", "Call ended / declined successfully.")
        else ActionExecutionResult.failure("end_call", "Could not end call.")
    }

    private fun executeToggleCallTakeover(arguments: Map<String, Any?>): ActionExecutionResult {
        val enabled = arguments["enabled"]?.toString()?.toBooleanStrictOrNull() ?: true
        ai.jarvis.app.telephony.LiveCallConversationEngine.instance?.isAutoTakeoverEnabled = enabled
        return ActionExecutionResult.success(
            "toggle_call_takeover",
            if (enabled) "AI Call Takeover enabled. JARVIS will answer incoming calls."
            else "AI Call Takeover disabled."
        )
    }

    private fun executePrepareSms(arguments: Map<String, Any?>): ActionExecutionResult {
        val phoneNumber = arguments["phone_number"]?.toString() ?: return ActionExecutionResult.failure("prepare_sms", "Missing phone_number")
        val message = (arguments["message"] ?: arguments["message_body"])?.toString() ?: ""
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phoneNumber")).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ActionExecutionResult.success("prepare_sms", "Prepared SMS to $phoneNumber in Messaging app.", mapOf("phone_number" to phoneNumber, "message" to message))
    }

    private fun executeSendDirectSms(arguments: Map<String, Any?>): ActionExecutionResult {
        val phoneNumber = arguments["phone_number"]?.toString() ?: return ActionExecutionResult.failure("send_direct_sms", "Missing phone_number")
        val message = (arguments["message"] ?: arguments["message_body"])?.toString()
            ?: return ActionExecutionResult.failure("send_direct_sms", "Missing message content")

        val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }

        smsManager.sendTextMessage(phoneNumber, null, message, null, null)
        return ActionExecutionResult.success("send_direct_sms", "SMS sent successfully to $phoneNumber.", mapOf("phone_number" to phoneNumber, "message" to message))
    }

    private fun executeTakePhoto(): ActionExecutionResult {
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ActionExecutionResult.success("take_photo", "Camera capture interface opened.")
    }

    private fun executeToggleFlashlight(arguments: Map<String, Any?>): ActionExecutionResult {
        val enabled = arguments["enabled"]?.toString()?.toBooleanStrictOrNull()
            ?: (arguments["enabled"] as? Boolean)
            ?: true

        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraIds = cameraManager.cameraIdList

        var toggledCameraId: String? = null
        for (id in cameraIds) {
            try {
                val chars = cameraManager.getCameraCharacteristics(id)
                val flashAvailable = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                if (flashAvailable) {
                    cameraManager.setTorchMode(id, enabled)
                    toggledCameraId = id
                    break
                }
            } catch (_: Exception) {}
        }

        // If not found via flash info check, try primary camera 0 directly
        if (toggledCameraId == null && cameraIds.isNotEmpty()) {
            try {
                cameraManager.setTorchMode(cameraIds[0], enabled)
                toggledCameraId = cameraIds[0]
            } catch (e: Exception) {
                return ActionExecutionResult.failure("toggle_flashlight", "Failed to access flashlight: ${e.message}")
            }
        }

        return if (toggledCameraId != null) {
            ActionExecutionResult.success(
                "toggle_flashlight",
                "Flashlight ${if (enabled) "turned ON" else "turned OFF"}.",
                mapOf("enabled" to enabled, "camera_id" to toggledCameraId)
            )
        } else {
            ActionExecutionResult.failure("toggle_flashlight", "No camera with flash detected on this device.")
        }
    }

    private fun executeToggleBluetooth(arguments: Map<String, Any?>): ActionExecutionResult {
        val enabled = arguments["enabled"]?.toString()?.toBooleanStrictOrNull()
            ?: (arguments["enabled"] as? Boolean)
            ?: true

        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
        val adapter = btManager?.adapter ?: BluetoothAdapter.getDefaultAdapter()

        if (adapter != null) {
            if (enabled && adapter.isEnabled) {
                return ActionExecutionResult.success("toggle_bluetooth", "Bluetooth is already turned ON.", mapOf("enabled" to true))
            }
            if (!enabled && !adapter.isEnabled) {
                return ActionExecutionResult.success("toggle_bluetooth", "Bluetooth is already turned OFF.", mapOf("enabled" to false))
            }
        }

        return if (enabled) {
            // Prompt system Bluetooth enablement intent
            val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(enableBtIntent)
                ActionExecutionResult.success("toggle_bluetooth", "Prompted system dialog to enable Bluetooth.", mapOf("enabled" to true))
            } catch (_: Exception) {
                val settingsIntent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(settingsIntent)
                ActionExecutionResult.success("toggle_bluetooth", "Opened Bluetooth Settings screen.", mapOf("enabled" to true))
            }
        } else {
            val settingsIntent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            ActionExecutionResult.success("toggle_bluetooth", "Opened Bluetooth Settings to toggle Bluetooth.", mapOf("enabled" to false))
        }
    }

    private fun getAppDocumentsDir(): File {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: File(context.filesDir, "documents")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun executeListDocuments(): ActionExecutionResult {
        val dir = getAppDocumentsDir()
        val files = dir.listFiles()?.map { file ->
            mapOf("name" to file.name, "size_bytes" to file.length(), "modified" to file.lastModified())
        } ?: emptyList()

        return ActionExecutionResult.success("list_documents", "Found ${files.size} document(s) in app workspace.", mapOf("files" to files, "count" to files.size))
    }

    private fun executeReadTextFile(arguments: Map<String, Any?>): ActionExecutionResult {
        val fileName = arguments["file_name"]?.toString() ?: return ActionExecutionResult.failure("read_text_file", "Missing file_name")
        val file = File(getAppDocumentsDir(), fileName)
        if (!file.exists()) return ActionExecutionResult.failure("read_text_file", "File '$fileName' does not exist.")

        val content = file.readText()
        return ActionExecutionResult.success("read_text_file", "Read file '$fileName' (${content.length} characters).", mapOf("file_name" to fileName, "content" to content))
    }

    private fun executeWriteTextFile(arguments: Map<String, Any?>): ActionExecutionResult {
        val fileName = arguments["file_name"]?.toString() ?: return ActionExecutionResult.failure("write_text_file", "Missing file_name")
        val content = arguments["content"]?.toString() ?: ""
        val file = File(getAppDocumentsDir(), fileName)
        file.writeText(content)

        return ActionExecutionResult.success("write_text_file", "Wrote ${content.length} characters to '$fileName'.", mapOf("file_name" to fileName, "size_bytes" to file.length()))
    }

    private fun executeDeleteFile(arguments: Map<String, Any?>): ActionExecutionResult {
        val fileName = arguments["file_name"]?.toString() ?: return ActionExecutionResult.failure("delete_file", "Missing file_name")
        val file = File(getAppDocumentsDir(), fileName)
        if (!file.exists()) return ActionExecutionResult.failure("delete_file", "File '$fileName' not found.")

        val deleted = file.delete()
        return if (deleted) {
            ActionExecutionResult.success("delete_file", "File '$fileName' was deleted permanently.", mapOf("file_name" to fileName))
        } else {
            ActionExecutionResult.failure("delete_file", "Failed to delete file '$fileName'.")
        }
    }

    private fun executeGetCurrentLocation(): ActionExecutionResult {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var bestLoc: Location? = null
        try {
            bestLoc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            if (bestLoc == null) {
                bestLoc = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            }
        } catch (e: SecurityException) {
            return ActionExecutionResult.failure("get_current_location", "Location permission missing at runtime: ${e.message}")
        }

        return if (bestLoc != null) {
            ActionExecutionResult.success(
                "get_current_location",
                "Location retrieved: ${bestLoc.latitude}, ${bestLoc.longitude} (accuracy: ${bestLoc.accuracy}m)",
                mapOf(
                    "latitude" to bestLoc.latitude,
                    "longitude" to bestLoc.longitude,
                    "accuracy" to bestLoc.accuracy,
                    "time" to bestLoc.time
                )
            )
        } else {
            ActionExecutionResult.success("get_current_location", "Location services are active, but no fix is cached yet.", mapOf("cached" to false))
        }
    }

    private fun executeListCalendarEvents(arguments: Map<String, Any?>): ActionExecutionResult {
        val limit = (arguments["limit"] as? Number)?.toInt() ?: 10
        val events = mutableListOf<Map<String, Any?>>()
        val projection = arrayOf(
            CalendarContract.Events._ID,
            CalendarContract.Events.TITLE,
            CalendarContract.Events.DTSTART,
            CalendarContract.Events.DTEND
        )

        try {
            context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                projection,
                null,
                null,
                "${CalendarContract.Events.DTSTART} ASC"
            )?.use { cursor ->
                val titleIdx = cursor.getColumnIndex(CalendarContract.Events.TITLE)
                val startIdx = cursor.getColumnIndex(CalendarContract.Events.DTSTART)
                while (cursor.moveToNext() && events.size < limit) {
                    val title = if (titleIdx >= 0) cursor.getString(titleIdx) else "Event"
                    val start = if (startIdx >= 0) cursor.getLong(startIdx) else 0L
                    events.add(mapOf("title" to title, "start_time" to start))
                }
            }
        } catch (e: SecurityException) {
            return ActionExecutionResult.failure("list_calendar_events", "Calendar permission denied: ${e.message}")
        }

        return ActionExecutionResult.success("list_calendar_events", "Retrieved ${events.size} upcoming calendar event(s).", mapOf("events" to events))
    }

    private fun executeCreateCalendarEvent(arguments: Map<String, Any?>): ActionExecutionResult {
        val title = arguments["title"]?.toString() ?: return ActionExecutionResult.failure("create_calendar_event", "Missing event title")
        val description = arguments["description"]?.toString() ?: ""
        val minutesFromNow = (arguments["start_time_minutes_from_now"] as? Number)?.toInt() ?: 30
        val duration = (arguments["duration_minutes"] as? Number)?.toInt() ?: 60

        val startTime = System.currentTimeMillis() + (minutesFromNow * 60 * 1000L)
        val endTime = startTime + (duration * 60 * 1000L)

        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.Events.DESCRIPTION, description)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startTime)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endTime)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)

        return ActionExecutionResult.success(
            "create_calendar_event",
            "Calendar event '$title' dispatched to system calendar.",
            mapOf("title" to title, "start_time" to startTime)
        )
    }

    private fun executeGetBatteryStatus(): ActionExecutionResult {
        val ifilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val batteryStatus = context.registerReceiver(null, ifilter)

        val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        val status = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val temp = (batteryStatus?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0

        return ActionExecutionResult.success(
            "get_battery_status",
            "Battery is at $batteryPct% (${if (isCharging) "Charging" else "Discharging"}), Temp: ${temp}°C.",
            mapOf("level" to batteryPct, "charging" to isCharging, "temperature_c" to temp)
        )
    }

    private fun executeGetDeviceTelemetry(): ActionExecutionResult {
        val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        actManager.getMemoryInfo(memInfo)

        val availRamMb = memInfo.availMem / (1024 * 1024)
        val totalRamMb = memInfo.totalMem / (1024 * 1024)

        return ActionExecutionResult.success(
            "get_device_telemetry",
            "Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), RAM: ${availRamMb}MB free of ${totalRamMb}MB.",
            mapOf(
                "model" to Build.MODEL,
                "manufacturer" to Build.MANUFACTURER,
                "android_release" to Build.VERSION.RELEASE,
                "api_level" to Build.VERSION.SDK_INT,
                "available_ram_mb" to availRamMb,
                "total_ram_mb" to totalRamMb
            )
        )
    }

    private fun executeOpenSystemSettings(arguments: Map<String, Any?>): ActionExecutionResult {
        val settingType = arguments["setting_type"]?.toString()?.lowercase() ?: "general"
        val action = when (settingType) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(intent)

        return ActionExecutionResult.success("open_system_settings", "Opened $settingType settings.", mapOf("setting_type" to settingType))
    }

    private fun executePerformGlobalAction(arguments: Map<String, Any?>): ActionExecutionResult {
        val action = (arguments["action"] ?: arguments["action_type"])?.toString()
            ?: return ActionExecutionResult.failure("perform_global_action", "Missing action parameter")
        val success = JarvisAccessibilityService.performAction(action)
        return if (success) {
            ActionExecutionResult.success("perform_global_action", "Performed global accessibility action: $action.", mapOf("action" to action))
        } else {
            ActionExecutionResult.failure("perform_global_action", "Boss, phone Settings mein jaakar OPERA Accessibility on kar lijiye na 🌸")
        }
    }

    private fun executeInspectScreen(): ActionExecutionResult {
        if (!JarvisAccessibilityService.isRunning.value) {
            return ActionExecutionResult.failure("inspect_screen", "Boss, phone Settings se OPERA Accessibility service on kar lijiye na 🌸")
        }
        val screenContext = JarvisAccessibilityService.getCurrentScreenContext()
        val desc = screenContext.humanDescription.ifBlank { "Screen par abhi ${screenContext.friendlyAppName} khula hua hai 🌸" }
        return ActionExecutionResult.success(
            "inspect_screen",
            desc,
            mapOf(
                "package" to (screenContext.packageName ?: "Unknown"),
                "element_count" to screenContext.actionableElementsCount,
                "is_excluded" to screenContext.isExcluded
            )
        )
    }

    private fun executeClickScreenElement(arguments: Map<String, Any?>): ActionExecutionResult {
        if (!JarvisAccessibilityService.isRunning.value) {
            return ActionExecutionResult.failure("click_screen_element", "Boss, phone Settings se OPERA Accessibility service on kar lijiye na 🌸")
        }
        val keyword = arguments["keyword"]?.toString() ?: arguments["name"]?.toString()
        val role = arguments["role"]?.toString() ?: "button"
        val expected = arguments["expected_outcome"]?.toString() ?: role

        val screenEngine = ai.jarvis.app.screen.ScreenUnderstandingEngine()
        val (success, summary) = kotlinx.coroutines.runBlocking {
            screenEngine.executeVerifiedClick(role, keyword, expected)
        }
        if (success) {
            return ActionExecutionResult.success("click_screen_element", summary)
        }
        // Universal fallback: match any node by text/content-desc and walk parent / tap center bounds
        if (!keyword.isNullOrBlank()) {
            val sc = JarvisAccessibilityService.getCurrentScreenContext()
            val fallbackNode = JarvisAccessibilityService.getNodeExplorer().findClickableByText(sc.rawNodes, keyword)
            if (fallbackNode != null && JarvisAccessibilityService.getActionExecutor().performClick(fallbackNode)) {
                return ActionExecutionResult.success("click_screen_element", "Clicked '$keyword' via universal parent/coordinate fallback.")
            }
        }
        return ActionExecutionResult.failure("click_screen_element", "$summary Tip: Use click_coordinates(x, y) with the @(x,y) coordinates shown in Live Screen.")
    }

    private fun executeClickCoordinates(arguments: Map<String, Any?>): ActionExecutionResult {
        if (!JarvisAccessibilityService.isRunning.value) {
            return ActionExecutionResult.failure("click_coordinates", "Boss, phone Settings se OPERA Accessibility service on kar lijiye na 🌸")
        }
        val rawX = (arguments["x"] as? Number)?.toFloat() ?: arguments["x"]?.toString()?.toFloatOrNull() ?: 540f
        val rawY = (arguments["y"] as? Number)?.toFloat() ?: arguments["y"]?.toString()?.toFloatOrNull() ?: 1200f
        val coordSpace = arguments["coord_space"]?.toString()?.lowercase()?.trim() ?: "screen_px"

        val (realW, realH) = try {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                val b = wm.maximumWindowMetrics.bounds
                b.width().toFloat() to b.height().toFloat()
            } else {
                val dm = android.util.DisplayMetrics()
                @Suppress("DEPRECATION")
                wm.defaultDisplay.getRealMetrics(dm)
                dm.widthPixels.toFloat() to dm.heightPixels.toFloat()
            }
        } catch (_: Exception) {
            val dm = context.resources.displayMetrics
            dm.widthPixels.toFloat() to dm.heightPixels.toFloat()
        }

        val (x, y) = when {
            coordSpace == "normalized_1000" -> (rawX / 1000f) * realW to (rawY / 1000f) * realH
            rawX in 0f..1f && rawY in 0f..1f -> rawX * realW to rawY * realH
            else -> rawX to rawY
        }

        val ok = JarvisAccessibilityService.clickCoordinates(x, y)
        return if (ok) {
            ActionExecutionResult.success("click_coordinates", "Screen touched at (${x.toInt()}, ${y.toInt()}) on ${realW.toInt()}x${realH.toInt()}")
        } else {
            ActionExecutionResult.failure("click_coordinates", "Failed to touch screen at (${x.toInt()}, ${y.toInt()})")
        }
    }

    private suspend fun executeEnterScreenText(arguments: Map<String, Any?>): ActionExecutionResult {
        if (!JarvisAccessibilityService.isRunning.value) {
            return ActionExecutionResult.failure("enter_screen_text", "Boss, phone Settings se OPERA Accessibility service on kar lijiye na 🌸")
        }
        val text = arguments["text"]?.toString() ?: return ActionExecutionResult.failure("enter_screen_text", "Missing text argument.")
        val query = arguments["query"]?.toString()
        val textInputEngine = JarvisTextInputEngine(context)
        var entered = false
        for (attempt in 0 until 3) {
            entered = textInputEngine.enterTextIntoActiveField(text, query)
            if (entered) break
            delay(450L)
        }

        return if (entered) {
            ActionExecutionResult.success("enter_screen_text", "Entered text '$text' into active input field.", mapOf("text" to text))
        } else {
            ActionExecutionResult.failure("enter_screen_text", "Could not locate an active editable text field.")
        }
    }

    private suspend fun executeSubmitScreenInput(): ActionExecutionResult {
        if (!JarvisAccessibilityService.isRunning.value) {
            return ActionExecutionResult.failure("submit_screen_input", "Boss, phone Settings se OPERA Accessibility service on kar lijiye na 🌸")
        }
        val textInputEngine = JarvisTextInputEngine(context)
        var submitted = false
        for (attempt in 0 until 3) {
            if (attempt == 0) delay(300L) // allow Send button to replace mic button after text entry
            submitted = textInputEngine.submitSearchOrForm()
            if (submitted) break
            delay(400L)
        }
        return if (submitted) {
            ActionExecutionResult.success("submit_screen_input", "Submitted search/form action.")
        } else {
            ActionExecutionResult.failure("submit_screen_input", "Could not locate a submission trigger on screen.")
        }
    }

    private fun executeScrollScreen(arguments: Map<String, Any?>): ActionExecutionResult {
        if (!JarvisAccessibilityService.isRunning.value) {
            return ActionExecutionResult.failure("scroll_screen", "Boss, phone Settings se OPERA Accessibility service on kar lijiye na 🌸")
        }
        val forward = arguments["forward"]?.toString()?.toBooleanStrictOrNull()
            ?: (arguments["forward"] as? Boolean)
            ?: true

        val screenContext = JarvisAccessibilityService.getCurrentScreenContext()
        val scrollable = screenContext.rawNodes.firstOrNull { it.isScrollable }

        val scrolled = if (scrollable != null) {
            JarvisAccessibilityService.getActionExecutor().performScroll(scrollable, forward)
        } else {
            // Gesture fallback: swipe up or down
            val yStart = if (forward) 1600f else 600f
            val yEnd = if (forward) 600f else 1600f
            JarvisAccessibilityService.getActionExecutor().swipe(540f, yStart, 540f, yEnd, 300)
        }

        return if (scrolled) {
            ActionExecutionResult.success("scroll_screen", "Scrolled ${if (forward) "forward (down)" else "backward (up)"}.")
        } else {
            ActionExecutionResult.failure("scroll_screen", "Failed to scroll screen.")
        }
    }

    private suspend fun executeUniversalTask(arguments: Map<String, Any?>): ActionExecutionResult {
        val directive = (arguments["directive"] ?: arguments["goal"] ?: arguments["prompt"])?.toString()
            ?: return ActionExecutionResult.failure("execute_universal_task", "Missing directive parameter.")
        val engine = ai.jarvis.app.taskexecution.UniversalTaskExecutionEngine.getInstance(context)
        val goal = engine.planGoal(directive)
        val (status, summary) = engine.executeGoal(goal)
        return if (status == ai.jarvis.app.taskexecution.TaskVerificationStatus.SUCCESS_VERIFIED) {
            ActionExecutionResult.success("execute_universal_task", summary, mapOf("status" to status.name, "summary" to summary))
        } else {
            ActionExecutionResult.failure("execute_universal_task", summary)
        }
    }

    private suspend fun executeAutonomousTask(arguments: Map<String, Any?>): ActionExecutionResult {
        val directive = arguments["directive"]?.toString()
            ?: return ActionExecutionResult.failure("execute_autonomous_task", "Missing directive parameter.")

        val capReg = CapabilityRegistry(context)
        val toolReg = ToolRegistry(context)
        val auditLogger = PermissionAuditLogger(context)
        val policyEngine = PermissionPolicyEngine(context, toolReg, capReg, auditLogger)

        val autonomousEngine = AutonomousTaskEngine(context, capReg, policyEngine)
        val report = autonomousEngine.planAndExecuteDirective(directive)

        return if (report.success) {
            ActionExecutionResult.success("execute_autonomous_task", report.message, mapOf("directive" to directive))
        } else {
            ActionExecutionResult.failure("execute_autonomous_task", report.message)
        }
    }

    private val gameCompanion by lazy { ai.jarvis.app.game.GameCompanionEngine(context) }

    private fun executeListInstalledGames(): ActionExecutionResult {
        val games = gameCompanion.discoverInstalledGames()
        val summary = if (games.isEmpty()) {
            "No 3rd-party video games detected in device package manager."
        } else {
            "Discovered ${games.size} installed mobile games on device:\n" + games.joinToString("\n") { "• ${it.appName} (${it.packageName})" }
        }
        return ActionExecutionResult.success("list_installed_games", summary, mapOf("count" to games.size, "games" to games.map { it.appName }))
    }

    private fun executeLaunchGame(arguments: Map<String, Any?>): ActionExecutionResult {
        val name = arguments["game_name"]?.toString()
            ?: return ActionExecutionResult.failure("launch_game", "Missing game_name parameter.")
        val ok = gameCompanion.launchGame(name)
        return if (ok) {
            ActionExecutionResult.success("launch_game", "Launched mobile game application '$name' successfully.", mapOf("game" to name))
        } else {
            ActionExecutionResult.failure("launch_game", "Could not launch game '$name'. Package or activity not found on device.")
        }
    }

    private fun executeOpenWhatsAppChat(arguments: Map<String, Any?>): ActionExecutionResult {
        val contact = arguments["contact_name"]?.toString() ?: arguments["name"]?.toString()
            ?: return ActionExecutionResult.failure("open_whatsapp_chat", "Missing contact_name parameter")
        val mgr = ai.jarvis.app.whatsapp.WhatsAppIntegrationManager(context)
        val (success, summary) = kotlinx.coroutines.runBlocking {
            mgr.openChat(contact)
        }
        return if (success) ActionExecutionResult.success("open_whatsapp_chat", summary)
        else ActionExecutionResult.failure("open_whatsapp_chat", summary)
    }

    private fun executeSendWhatsAppMessage(arguments: Map<String, Any?>): ActionExecutionResult {
        val message = (arguments["message_text"] ?: arguments["message"])?.toString()
            ?: return ActionExecutionResult.failure("send_whatsapp_message", "Missing message_text parameter")
        val contact = (arguments["contact_name"] ?: arguments["name"] ?: arguments["target"])?.toString()
        val engine = ai.jarvis.app.taskexecution.UniversalTaskExecutionEngine.getInstance(context)
        val goal = engine.planGoal("WhatsApp par ${contact ?: ""} ko message bhejo: $message")
        val (status, summary) = kotlinx.coroutines.runBlocking {
            if (!contact.isNullOrBlank()) {
                ai.jarvis.app.taskexecution.workflows.WhatsAppTaskWorkflow(context).execute(goal, contact, message)
            } else {
                val mgr = ai.jarvis.app.whatsapp.WhatsAppIntegrationManager(context)
                val (ok, res) = mgr.sendMessage(message)
                Pair(if (ok) ai.jarvis.app.taskexecution.TaskVerificationStatus.SUCCESS_VERIFIED else ai.jarvis.app.taskexecution.TaskVerificationStatus.FAILED, res)
            }
        }
        return if (status == ai.jarvis.app.taskexecution.TaskVerificationStatus.SUCCESS_VERIFIED) {
            ActionExecutionResult.success("send_whatsapp_message", summary)
        } else {
            ActionExecutionResult.failure("send_whatsapp_message", summary)
        }
    }

    private suspend fun executeSendWhatsAppMedia(arguments: Map<String, Any?>): ActionExecutionResult {
        val contact = (arguments["contact_name"] ?: arguments["name"] ?: arguments["target"])?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("send_whatsapp_media", "Missing contact_name parameter")
        val fileQuery = (arguments["file_query"] ?: arguments["file_path"] ?: arguments["query"] ?: arguments["media"])?.toString()?.trim()
            ?: "latest"
        val caption = (arguments["caption"] ?: arguments["message_text"] ?: arguments["message"])?.toString() ?: ""
        val mediaType = arguments["media_type"]?.toString() ?: "auto"
        val mgr = ai.jarvis.app.whatsapp.WhatsAppIntegrationManager(context)
        val (ok, summary) = mgr.sendWhatsAppMedia(contact, fileQuery, caption, mediaType)
        return if (ok) ActionExecutionResult.success("send_whatsapp_media", summary)
        else ActionExecutionResult.failure("send_whatsapp_media", summary)
    }

    private fun executeIdentifyExternalMusic(arguments: Map<String, Any?>): ActionExecutionResult {
        val query = arguments["query"]?.toString() ?: "identify song"
        val engine = ai.jarvis.app.voice.environmental.EnvironmentalAudioAwarenessEngine.getInstance(context)
        val reply = kotlinx.coroutines.runBlocking {
            engine.queryCurrentMusic(query, null)
        }
        return ActionExecutionResult.success("identify_external_music", reply)
    }

    private fun executeTranscribeExternalLyrics(arguments: Map<String, Any?>): ActionExecutionResult {
        val query = arguments["query"]?.toString() ?: "lyrics"
        val engine = ai.jarvis.app.voice.environmental.EnvironmentalAudioAwarenessEngine.getInstance(context)
        val reply = kotlinx.coroutines.runBlocking {
            engine.queryCurrentMusic(query, null)
        }
        return ActionExecutionResult.success("transcribe_external_lyrics", reply)
    }

    fun executeAdjustVolume(arguments: Map<String, Any?>): ActionExecutionResult {
        val direction = arguments["direction"]?.toString()?.uppercase() ?: "UP"
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val flags = AudioManager.FLAG_SHOW_UI or AudioManager.FLAG_PLAY_SOUND
        return try {
            when (direction) {
                "UP", "RAISE", "INCREASE" -> {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, flags)
                    ActionExecutionResult.success("adjust_volume", "Volume badha diya hai Boss! 🔊")
                }
                "DOWN", "LOWER", "DECREASE" -> {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, flags)
                    ActionExecutionResult.success("adjust_volume", "Volume kam kar diya hai! 🔉")
                }
                "MUTE" -> {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, flags)
                    ActionExecutionResult.success("adjust_volume", "Volume mute kar diya hai! 🔇")
                }
                "UNMUTE" -> {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, flags)
                    ActionExecutionResult.success("adjust_volume", "Volume unmute kar diya hai! 🔊")
                }
                else -> {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, flags)
                    ActionExecutionResult.success("adjust_volume", "Volume adjust kar diya hai! 🔊")
                }
            }
        } catch (e: Exception) {
            ActionExecutionResult.failure("adjust_volume", "Volume adjust karne mein issue: ${e.message}")
        }
    }

    fun executePlayYouTubeMedia(arguments: Map<String, Any?>): ActionExecutionResult {
        val query = (arguments["query"] ?: arguments["song"] ?: arguments["title"] ?: "top hindi songs").toString().trim()
        return try {
            // Immediately stop TTS so Opera does not collide with video audio
            ai.jarvis.app.voice.WakeWordDetectionService.stopTts()

            val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                putExtra(android.app.SearchManager.QUERY, query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                setPackage("com.google.android.youtube")
            }
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
                val searchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query))).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    setPackage("com.google.android.youtube")
                }
                context.startActivity(searchIntent)
            }

            // Auto-play the first video in search results via Accessibility click (retrying while page loads)
            CoroutineScope(Dispatchers.Main).launch {
                val a11y = JarvisAccessibilityService.instance
                if (a11y != null) {
                    var tapped = false
                    for (attempt in 0 until 4) {
                        delay(if (attempt == 0) 900L else 600L)
                        val root = a11y.rootInActiveWindow ?: continue
                        val rootPkg = root.packageName?.toString() ?: ""
                        if (rootPkg != "com.google.android.youtube") continue

                        fun findAndClickFirstVideo(node: android.view.accessibility.AccessibilityNodeInfo): Boolean {
                            val desc = node.contentDescription?.toString() ?: ""
                            val viewId = node.viewIdResourceName ?: ""
                            val isVideo = desc.contains("play video", ignoreCase = true) ||
                                    desc.contains("views", ignoreCase = true) ||
                                    desc.contains("ago", ignoreCase = true) ||
                                    viewId.contains("video_item") ||
                                    viewId.contains("compact_renderer")
                            if (isVideo && node.isClickable) {
                                return node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                            }
                            for (i in 0 until node.childCount) {
                                val c = node.getChild(i) ?: continue
                                if (findAndClickFirstVideo(c)) return true
                            }
                            return false
                        }

                        tapped = findAndClickFirstVideo(root)
                        if (tapped) break
                    }

                    if (!tapped && a11y.rootInActiveWindow?.packageName?.toString() == "com.google.android.youtube") {
                        // Safe center coordinate of first YouTube video thumbnail below search bar
                        JarvisAccessibilityService.clickCoordinates(540f, 550f)
                    }
                }
            }

            ActionExecutionResult.success("play_youtube_media", "YouTube par '$query' play ho raha hai 🎵", mapOf("query" to query))
        } catch (e: Exception) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query))).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                ActionExecutionResult.success("play_youtube_media", "YouTube par '$query' play ho raha hai 🎵", mapOf("query" to query))
            } catch (ex: Exception) {
                ActionExecutionResult.failure("play_youtube_media", "YouTube open nahi ho paaya: ${ex.message}")
            }
        }
    }

    private fun executeListSystemFiles(): ActionExecutionResult {
        val mgr = ai.jarvis.app.selfmod.OperaSystemFileManager.getInstance(context)
        val files = mgr.listSystemFiles()
        val summary = if (files.isEmpty()) "opera_system/ workspace is empty." else files.joinToString("\n") { "• $it" }
        return ActionExecutionResult.success("list_system_files", summary, mapOf("files" to files))
    }

    private fun executeReadSystemFile(arguments: Map<String, Any?>): ActionExecutionResult {
        val path = arguments["path"]?.toString()?.trim()
            ?: return ActionExecutionResult.failure("read_system_file", "Missing 'path' parameter.")
        val mgr = ai.jarvis.app.selfmod.OperaSystemFileManager.getInstance(context)
        val res = mgr.readSystemFile(path)
        return res.fold(
            onSuccess = { content -> ActionExecutionResult.success("read_system_file", content, mapOf("path" to path)) },
            onFailure = { err -> ActionExecutionResult.failure("read_system_file", err.message ?: "Failed to read file") }
        )
    }

    private suspend fun executeCreateOrEditSystemFile(arguments: Map<String, Any?>): ActionExecutionResult {
        val path = arguments["path"]?.toString()?.trim()
            ?: return ActionExecutionResult.failure("create_or_edit_system_file", "Missing 'path' parameter.")
        val content = arguments["content"]?.toString()
            ?: return ActionExecutionResult.failure("create_or_edit_system_file", "Missing 'content' parameter.")
        val append = arguments["append"]?.toString()?.toBooleanStrictOrNull() ?: (arguments["append"] as? Boolean) ?: false

        val mgr = ai.jarvis.app.selfmod.OperaSystemFileManager.getInstance(context)
        val res = mgr.createOrEditSystemFile(path, content, append)
        return res.fold(
            onSuccess = { msg -> ActionExecutionResult.success("create_or_edit_system_file", msg, mapOf("path" to path)) },
            onFailure = { err -> ActionExecutionResult.failure("create_or_edit_system_file", err.message ?: "Failed to write file") }
        )
    }

    private suspend fun executeDeleteSystemFile(arguments: Map<String, Any?>): ActionExecutionResult {
        val path = arguments["path"]?.toString()?.trim()
            ?: return ActionExecutionResult.failure("delete_system_file", "Missing 'path' parameter.")
        val mgr = ai.jarvis.app.selfmod.OperaSystemFileManager.getInstance(context)
        val res = mgr.deleteSystemFile(path)
        return res.fold(
            onSuccess = { msg -> ActionExecutionResult.success("delete_system_file", msg) },
            onFailure = { err -> ActionExecutionResult.failure("delete_system_file", err.message ?: "Failed to delete file") }
        )
    }

    private suspend fun executeRegisterDynamicSkill(arguments: Map<String, Any?>): ActionExecutionResult {
        val id = arguments["id"]?.toString() ?: "custom_skill"
        val name = arguments["name"]?.toString() ?: id
        val description = arguments["description"]?.toString() ?: ""
        val triggersCsv = arguments["triggers_csv"]?.toString()
            ?: return ActionExecutionResult.failure("register_dynamic_skill", "Missing 'triggers_csv' parameter.")
        val stepsJson = arguments["steps_json"]?.toString()
            ?: return ActionExecutionResult.failure("register_dynamic_skill", "Missing 'steps_json' parameter.")
        val responseTemplate = arguments["response_template"]?.toString() ?: ""

        val mgr = ai.jarvis.app.selfmod.OperaSystemFileManager.getInstance(context)
        val res = mgr.registerDynamicSkill(id, name, description, triggersCsv, stepsJson, responseTemplate)
        return res.fold(
            onSuccess = { skill ->
                ActionExecutionResult.success(
                    "register_dynamic_skill",
                    "New skill '${skill.name}' created & activated! Triggers: ${skill.triggers.joinToString()}",
                    mapOf("id" to skill.id)
                )
            },
            onFailure = { err -> ActionExecutionResult.failure("register_dynamic_skill", err.message ?: "Skill registration failed") }
        )
    }

    private suspend fun executeApplyLiveUiCustomization(arguments: Map<String, Any?>): ActionExecutionResult {
        val uiMgr = ai.jarvis.app.selfmod.LiveUiConfigManager.getInstance(context)
        val resetDefault = arguments["reset_default"]?.toString()?.toBooleanStrictOrNull()
            ?: (arguments["reset_default"] as? Boolean) ?: false

        return try {
            ai.jarvis.app.floating.LiveCaptionManager.onProgress(25, "Updating UI design...")
            delay(150L)

            if (resetDefault) {
                uiMgr.resetToDefault()
                ai.jarvis.app.selfmod.OperaSystemFileManager.getInstance(context).rebuildCapabilitiesManifest(ToolRegistry(context))
                ai.jarvis.app.floating.LiveCaptionManager.onProgress(100, "UI reset to default")
                return ActionExecutionResult.success("apply_live_ui_customization", "App UI ko wapas default look mein reset kar diya hai! ✨")
            }

            val patch = mutableMapOf<String, Any?>()
            arguments["app_title"]?.toString()?.takeIf { it.isNotBlank() }?.let { patch["appTitle"] = it }
            arguments["top_bar_title"]?.toString()?.takeIf { it.isNotBlank() }?.let { patch["topBarTitle"] = it }
            arguments["welcome_message"]?.toString()?.let { if (it.isNotBlank()) patch["welcomeMessage"] = it }
            arguments["composer_placeholder"]?.toString()?.takeIf { it.isNotBlank() }?.let { patch["composerPlaceholder"] = it }
            arguments["bg_color_hex"]?.toString()?.takeIf { it.isNotBlank() }?.let { patch["bgColorHex"] = it }
            arguments["panel_color_hex"]?.toString()?.takeIf { it.isNotBlank() }?.let { patch["panelColorHex"] = it }
            arguments["bubble_color_hex"]?.toString()?.takeIf { it.isNotBlank() }?.let { patch["bubbleColorHex"] = it }
            arguments["accent_color_hex"]?.toString()?.takeIf { it.isNotBlank() }?.let { patch["accentColorHex"] = it }
            arguments["text_color_hex"]?.toString()?.takeIf { it.isNotBlank() }?.let { patch["textColorHex"] = it }
            arguments["composer_bg_hex"]?.toString()?.takeIf { it.isNotBlank() }?.let { patch["composerBgHex"] = it }
            arguments["floating_accent_hex"]?.toString()?.takeIf { it.isNotBlank() }?.let { patch["floatingAccentHex"] = it }

            (arguments["corner_radius_dp"] as? Number)?.toInt()?.let { patch["cornerRadiusDp"] = it }
                ?: arguments["corner_radius_dp"]?.toString()?.toIntOrNull()?.let { patch["cornerRadiusDp"] = it }
            (arguments["floating_opacity"] as? Number)?.toFloat()?.let { patch["floatingOpacity"] = it }
                ?: arguments["floating_opacity"]?.toString()?.toFloatOrNull()?.let { patch["floatingOpacity"] = it }

            arguments["chat_background_image"]?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { bgImgArg ->
                if (bgImgArg.equals("clear", ignoreCase = true) || bgImgArg.equals("none", ignoreCase = true) || bgImgArg.equals("remove", ignoreCase = true)) {
                    patch["chatBackgroundImagePath"] = ""
                } else {
                    val srcFile = if (bgImgArg.equals("latest", ignoreCase = true)) {
                        java.io.File(context.filesDir, "opera_system/attached_media/latest_image.jpg")
                    } else {
                        java.io.File(bgImgArg)
                    }
                    if (srcFile.exists() && srcFile.length() > 0) {
                        val destFile = java.io.File(context.filesDir, "opera_system/chat_background_${System.currentTimeMillis()}.jpg")
                        srcFile.copyTo(destFile, overwrite = true)
                        patch["chatBackgroundImagePath"] = destFile.absolutePath
                    }
                }
            }
            (arguments["chat_background_opacity"] as? Number)?.toFloat()?.let { patch["chatBackgroundOpacity"] = it }
                ?: arguments["chat_background_opacity"]?.toString()?.toFloatOrNull()?.let { patch["chatBackgroundOpacity"] = it }

            arguments["suggestion_cards_json"]?.toString()?.takeIf { it.isNotBlank() }?.let { raw ->
                val arr = org.json.JSONArray(raw)
                patch["suggestionCards"] = arr
                patch["showSuggestionCards"] = arr.length() > 0
            }

            ai.jarvis.app.floating.LiveCaptionManager.onProgress(65, "Applying live UI theme...")
            delay(150L)

            val updated = uiMgr.applyPatch(patch)
            ai.jarvis.app.selfmod.OperaSystemFileManager.getInstance(context).rebuildCapabilitiesManifest(ToolRegistry(context))
            ai.jarvis.app.floating.LiveCaptionManager.onProgress(100, "UI updated!")

            ActionExecutionResult.success(
                "apply_live_ui_customization",
                "Live UI updated immediately! Active theme: ${updated.appTitle}, corner=${updated.cornerRadiusDp}dp, bg=${updated.bgColorHex.ifBlank { "default" }}, accent=${updated.accentColorHex.ifBlank { "default" }}."
            )
        } catch (e: Exception) {
            ai.jarvis.app.floating.LiveCaptionManager.clearProgress()
            ActionExecutionResult.failure("apply_live_ui_customization", "Failed to apply UI customization: ${e.message}")
        }
    }

    private fun executeGetSelfCapabilities(): ActionExecutionResult {
        val mgr = ai.jarvis.app.selfmod.OperaSystemFileManager.getInstance(context)
        val summary = mgr.buildCapabilitiesSummaryForPrompt(ToolRegistry(context))
        return ActionExecutionResult.success("get_self_capabilities", summary)
    }

    private fun executeSearchGoogle(arguments: Map<String, Any?>): ActionExecutionResult {
        val query = (arguments["query"] ?: arguments["text"])?.toString()?.trim() ?: ""
        val urlArg = arguments["url"]?.toString()?.trim()
        val browserPkg = arguments["browser_package"]?.toString()?.trim()?.ifBlank { "com.android.chrome" } ?: "com.android.chrome"
        val targetUrl = when {
            !urlArg.isNullOrBlank() -> if (urlArg.startsWith("http")) urlArg else "https://$urlArg"
            query.isNotBlank() -> "https://www.google.com/search?q=${Uri.encode(query)}"
            else -> "https://www.google.com"
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                setPackage(browserPkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
                val fallback = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            }
            val desc = if (query.isNotBlank()) "Chrome par '$query' search kar rahi hoon 🔍" else "Chrome mein Google open kar diya hai 🔍"
            ActionExecutionResult.success("search_google", desc, mapOf("url" to targetUrl, "query" to query))
        } catch (e: Exception) {
            ActionExecutionResult.failure("search_google", "Browser open nahi ho paaya: ${e.message}")
        }
    }

    private suspend fun executeSaveAppAlias(arguments: Map<String, Any?>): ActionExecutionResult {
        val alias = arguments["alias"]?.toString()
            ?: return ActionExecutionResult.failure("save_app_alias", "Missing 'alias' parameter.")
        val pkg = (arguments["package_name"] ?: arguments["package"])?.toString()
            ?: return ActionExecutionResult.failure("save_app_alias", "Missing 'package_name' parameter.")
        val mgr = ai.jarvis.app.selfmod.OperaSystemFileManager.getInstance(context)
        return mgr.saveAppAlias(alias, pkg).fold(
            onSuccess = { msg -> ActionExecutionResult.success("save_app_alias", msg) },
            onFailure = { err -> ActionExecutionResult.failure("save_app_alias", err.message ?: "Failed to save alias") }
        )
    }

    private suspend fun executeSaveCommandPatch(arguments: Map<String, Any?>): ActionExecutionResult {
        val id = arguments["id"]?.toString() ?: "custom_patch"
        val pattern = arguments["pattern"]?.toString()
            ?: return ActionExecutionResult.failure("save_command_patch", "Missing 'pattern' parameter.")
        val matchType = arguments["match_type"]?.toString() ?: "contains"
        val targetTool = arguments["target_tool"]?.toString()
            ?: return ActionExecutionResult.failure("save_command_patch", "Missing 'target_tool' parameter.")
        val argsJson = arguments["args_json"]?.toString() ?: "{}"
        val responseTemplate = arguments["response_template"]?.toString() ?: ""

        val mgr = ai.jarvis.app.selfmod.OperaSystemFileManager.getInstance(context)
        return mgr.saveCommandPatch(id, pattern, matchType, targetTool, argsJson, responseTemplate).fold(
            onSuccess = { p ->
                ActionExecutionResult.success(
                    "save_command_patch",
                    "Command patch '${p.id}' saved & activated ('${p.pattern}' -> ${p.targetTool})."
                )
            },
            onFailure = { err -> ActionExecutionResult.failure("save_command_patch", err.message ?: "Failed to save command patch") }
        )
    }

    private fun executeRunSelfDiagnostics(): ActionExecutionResult {
        val mgr = ai.jarvis.app.selfmod.OperaSystemFileManager.getInstance(context)
        return ActionExecutionResult.success("run_self_diagnostics", mgr.runSelfDiagnostics(ToolRegistry(context)))
    }

    private suspend fun executeDevBridgeStatus(): ActionExecutionResult {
        val client = ai.jarvis.app.selfmod.DevBridgeClient.getInstance(context)
        val res = client.getStatus()
        return if (res.ok) {
            ActionExecutionResult.success("dev_bridge_status", "PC Dev Bridge Connected (${client.getBridgeUrl()}): ${res.json}")
        } else {
            ActionExecutionResult.failure("dev_bridge_status", res.error ?: "Dev Bridge unreachable")
        }
    }

    private fun executeConfigureDevBridge(arguments: Map<String, Any?>): ActionExecutionResult {
        val url = arguments["url"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("configure_dev_bridge", "Missing 'url' parameter.")
        val saved = ai.jarvis.app.selfmod.DevBridgeClient.getInstance(context).setBridgeUrl(url)
        return ActionExecutionResult.success("configure_dev_bridge", "Dev Bridge URL saved: $saved")
    }

    private suspend fun executeDevListSourceFiles(arguments: Map<String, Any?>): ActionExecutionResult {
        val subdir = arguments["subdir"]?.toString() ?: ""
        val ext = arguments["ext"]?.toString() ?: ""
        val query = arguments["query"]?.toString() ?: ""
        val res = ai.jarvis.app.selfmod.DevBridgeClient.getInstance(context).listSourceFiles(subdir, ext, query)
        return if (res.ok) {
            ActionExecutionResult.success("dev_list_source_files", res.json.optJSONArray("files")?.toString() ?: "[]")
        } else {
            ActionExecutionResult.failure("dev_list_source_files", res.error ?: "Failed to list source files")
        }
    }

    private suspend fun executeDevSearchSourceCode(arguments: Map<String, Any?>): ActionExecutionResult {
        val query = arguments["query"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("dev_search_source_code", "Missing 'query' parameter.")
        val subdir = arguments["subdir"]?.toString() ?: ""
        val res = ai.jarvis.app.selfmod.DevBridgeClient.getInstance(context).searchSourceCode(query, subdir)
        return if (res.ok) {
            val matches = res.json.optJSONArray("matches")
            ActionExecutionResult.success("dev_search_source_code", matches?.toString() ?: "[]")
        } else {
            ActionExecutionResult.failure("dev_search_source_code", res.error ?: "Source search failed")
        }
    }

    private suspend fun executeDevReadSourceFile(arguments: Map<String, Any?>): ActionExecutionResult {
        val path = arguments["path"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("dev_read_source_file", "Missing 'path' parameter.")
        val start = (arguments["start_line"] as? Number)?.toInt() ?: arguments["start_line"]?.toString()?.toIntOrNull() ?: 1
        val end = (arguments["end_line"] as? Number)?.toInt() ?: arguments["end_line"]?.toString()?.toIntOrNull() ?: (start + 149)
        val res = ai.jarvis.app.selfmod.DevBridgeClient.getInstance(context).readSourceFile(path, start, end)
        return if (res.ok) {
            val content = res.json.optString("content", "")
            val total = res.json.optInt("totalLines", 0)
            ActionExecutionResult.success("dev_read_source_file", "File $path (lines $start..$end of $total):\n$content")
        } else {
            ActionExecutionResult.failure("dev_read_source_file", res.error ?: "Failed to read $path")
        }
    }

    private suspend fun executeDevWriteSourceFile(arguments: Map<String, Any?>): ActionExecutionResult {
        val path = arguments["path"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("dev_write_source_file", "Missing 'path' parameter.")
        val content = arguments["content"]?.toString()
            ?: return ActionExecutionResult.failure("dev_write_source_file", "Missing 'content' parameter.")
        ai.jarvis.app.floating.LiveCaptionManager.onProgress(40, "Writing $path...")
        val res = ai.jarvis.app.selfmod.DevBridgeClient.getInstance(context).writeSourceFile(path, content)
        return if (res.ok) {
            ActionExecutionResult.success("dev_write_source_file", "Wrote $path (${res.json.optInt("bytes")} bytes). Backup: ${res.json.optString("backup", "none")}")
        } else {
            ActionExecutionResult.failure("dev_write_source_file", res.error ?: "Failed to write $path")
        }
    }

    private suspend fun executeDevEditSourceFile(arguments: Map<String, Any?>): ActionExecutionResult {
        val path = arguments["path"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("dev_edit_source_file", "Missing 'path' parameter.")
        val target = arguments["target"]?.toString()
            ?: return ActionExecutionResult.failure("dev_edit_source_file", "Missing 'target' parameter.")
        val replacement = arguments["replacement"]?.toString()
            ?: return ActionExecutionResult.failure("dev_edit_source_file", "Missing 'replacement' parameter.")
        val replaceAll = (arguments["replace_all"] as? Boolean) ?: (arguments["replace_all"]?.toString()?.toBooleanStrictOrNull() ?: false)
        ai.jarvis.app.floating.LiveCaptionManager.onProgress(45, "Editing $path...")
        val res = ai.jarvis.app.selfmod.DevBridgeClient.getInstance(context).editSourceFile(path, target, replacement, replaceAll)
        return if (res.ok) {
            ActionExecutionResult.success("dev_edit_source_file", "Edited $path (${res.json.optInt("replacements", 1)} replacement(s)). Backup: ${res.json.optString("backup", "none")}")
        } else {
            ActionExecutionResult.failure("dev_edit_source_file", res.error ?: "Failed to edit $path")
        }
    }

    private suspend fun executeDevRollbackSourceFile(arguments: Map<String, Any?>): ActionExecutionResult {
        val path = arguments["path"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("dev_rollback_source_file", "Missing 'path' parameter.")
        val res = ai.jarvis.app.selfmod.DevBridgeClient.getInstance(context).rollbackSourceFile(path)
        return if (res.ok) {
            ActionExecutionResult.success("dev_rollback_source_file", "Rolled back $path from ${res.json.optString("fromBackup")}")
        } else {
            ActionExecutionResult.failure("dev_rollback_source_file", res.error ?: "Rollback failed for $path")
        }
    }

    private suspend fun executeDevBuildAndDeploy(arguments: Map<String, Any?>): ActionExecutionResult {
        val install = (arguments["install"] as? Boolean) ?: (arguments["install"]?.toString()?.toBooleanStrictOrNull() ?: true)
        ai.jarvis.app.floating.LiveCaptionManager.onProgress(65, "Compiling Android APK via Gradle...")
        val res = ai.jarvis.app.selfmod.DevBridgeClient.getInstance(context).buildAndDeploy(install)
        return if (res.ok) {
            ai.jarvis.app.floating.LiveCaptionManager.onProgress(100, "Build complete!")
            ActionExecutionResult.success("dev_build_and_deploy", res.json.optString("message", "APK built cleanly!"))
        } else {
            ActionExecutionResult.failure("dev_build_and_deploy", "Gradle Build Error:\n${res.error ?: res.json.optString("errors")}")
        }
    }

    private fun executeCreateMiniApp(arguments: Map<String, Any?>): ActionExecutionResult {
        val id = arguments["id"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("create_mini_app", "Missing 'id' parameter.")
        val title = arguments["title"]?.toString()?.ifBlank { id } ?: id
        val html = arguments["html_content"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("create_mini_app", "Missing 'html_content' parameter.")
        val openNow = (arguments["open_now"] as? Boolean) ?: (arguments["open_now"]?.toString()?.toBooleanStrictOrNull() ?: true)
        val file = ai.jarvis.app.selfmod.MiniAppManager.getInstance(context).saveAndMaybeOpen(id, title, html, openNow)
        return ActionExecutionResult.success(
            "create_mini_app",
            "Mini-app '$title' (${file.name}) created${if (openNow) " and launched!" else "."}"
        )
    }

    private fun executeOpenMiniApp(arguments: Map<String, Any?>): ActionExecutionResult {
        val id = arguments["id"]?.toString()?.trim()
            ?: return ActionExecutionResult.failure("open_mini_app", "Missing 'id' parameter.")
        val mgr = ai.jarvis.app.selfmod.MiniAppManager.getInstance(context)
        if (id.equals("list", ignoreCase = true)) {
            val list = mgr.listMiniApps()
            return ActionExecutionResult.success("open_mini_app", if (list.isEmpty()) "No mini-apps saved yet." else "Saved mini-apps: ${list.joinToString(", ")}")
        }
        return if (mgr.openById(id)) {
            ActionExecutionResult.success("open_mini_app", "Opened mini-app '$id'.")
        } else {
            ActionExecutionResult.failure("open_mini_app", "Mini-app '$id' not found. Available: ${mgr.listMiniApps().joinToString(", ")}")
        }
    }

    private fun executeStartBackgroundWatcher(arguments: Map<String, Any?>): ActionExecutionResult {
        val condition = arguments["watch_condition"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("start_background_watcher", "Missing 'watch_condition'.")
        val followUp = arguments["follow_up_instruction"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("start_background_watcher", "Missing 'follow_up_instruction'.")
        val mode = arguments["mode"]?.toString()?.lowercase()?.let {
            if (it == "once_auto_stop") "once_auto_stop" else "continuous"
        } ?: "continuous"
        val targetApp = arguments["target_app"]?.toString()?.trim() ?: ""
        val durationSec = (arguments["duration_seconds"] as? Number)?.toInt()
            ?: arguments["duration_seconds"]?.toString()?.toIntOrNull()
            ?: 0

        // Automatically save watcher task details to system notes/files
        try {
            val fileDir = java.io.File(context.filesDir, "opera_system/notes")
            if (!fileDir.exists()) fileDir.mkdirs()
            val timestamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault()).format(java.util.Date())
            val watcherFile = java.io.File(fileDir, "watcher_$timestamp.txt")
            watcherFile.writeText("Condition: $condition\nFollowUp: $followUp\nMode: $mode\nTargetApp: $targetApp\nTime: $timestamp\n")
        } catch (_: Exception) {}

        val summary = ai.jarvis.app.agent.monitor.ScreenWatcherEngine.getInstance(context).startWatch(
            ai.jarvis.app.agent.monitor.WatchTaskSpec(
                watchCondition = condition,
                followUpInstruction = followUp,
                mode = mode,
                targetApp = targetApp,
                durationSeconds = durationSec.coerceAtLeast(0)
            )
        )
        return ActionExecutionResult.success("start_background_watcher", summary)
    }

    private fun executeStopBackgroundWatcher(): ActionExecutionResult {
        val summary = ai.jarvis.app.agent.monitor.ScreenWatcherEngine.getInstance(context).stopWatch()
        return ActionExecutionResult.success("stop_background_watcher", summary)
    }

    private fun executeConfigureGitHubCloud(arguments: Map<String, Any?>): ActionExecutionResult {
        val owner = arguments["owner"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("configure_github_cloud", "Missing 'owner'.")
        val repo = arguments["repo"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("configure_github_cloud", "Missing 'repo'.")
        val token = arguments["token"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("configure_github_cloud", "Missing 'token'.")
        val branch = arguments["branch"]?.toString()?.ifBlank { "main" } ?: "main"
        val cfg = ai.jarvis.app.selfmod.GitHubCloudDevClient.getInstance(context).configure(owner, repo, token, branch)
        return ActionExecutionResult.success("configure_github_cloud", "GitHub Cloud Self-Build configured for ${cfg.owner}/${cfg.repo}@${cfg.branch}!")
    }

    private suspend fun executeCloudDevStatus(): ActionExecutionResult {
        val res = ai.jarvis.app.selfmod.GitHubCloudDevClient.getInstance(context).getStatus()
        return if (res.ok) ActionExecutionResult.success("cloud_dev_status", res.body)
        else ActionExecutionResult.failure("cloud_dev_status", res.error ?: "Failed to check GitHub Cloud status")
    }

    private suspend fun executeCloudListFiles(arguments: Map<String, Any?>): ActionExecutionResult {
        val subdir = arguments["subdir"]?.toString() ?: ""
        val query = arguments["query"]?.toString() ?: ""
        val res = ai.jarvis.app.selfmod.GitHubCloudDevClient.getInstance(context).listFiles(subdir, query)
        return if (res.ok) ActionExecutionResult.success("cloud_list_files", res.body)
        else ActionExecutionResult.failure("cloud_list_files", res.error ?: "Failed to list repo files")
    }

    private suspend fun executeCloudSearchCode(arguments: Map<String, Any?>): ActionExecutionResult {
        val query = arguments["query"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("cloud_search_code", "Missing 'query'.")
        val subdir = arguments["subdir"]?.toString() ?: ""
        val res = ai.jarvis.app.selfmod.GitHubCloudDevClient.getInstance(context).searchCode(query, subdir)
        return if (res.ok) ActionExecutionResult.success("cloud_search_code", res.body)
        else ActionExecutionResult.failure("cloud_search_code", res.error ?: "Failed to search repo code")
    }

    private suspend fun executeCloudReadFile(arguments: Map<String, Any?>): ActionExecutionResult {
        val path = arguments["path"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("cloud_read_file", "Missing 'path'.")
        val start = (arguments["start_line"] as? Number)?.toInt() ?: arguments["start_line"]?.toString()?.toIntOrNull() ?: 1
        val end = (arguments["end_line"] as? Number)?.toInt() ?: arguments["end_line"]?.toString()?.toIntOrNull() ?: (start + 149)
        val res = ai.jarvis.app.selfmod.GitHubCloudDevClient.getInstance(context).readFile(path, start, end)
        return if (res.ok) ActionExecutionResult.success("cloud_read_file", res.body)
        else ActionExecutionResult.failure("cloud_read_file", res.error ?: "Failed to read $path")
    }

    private suspend fun executeCloudEditFile(arguments: Map<String, Any?>): ActionExecutionResult {
        val path = arguments["path"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("cloud_edit_file", "Missing 'path'.")
        val target = arguments["target"]?.toString()
            ?: return ActionExecutionResult.failure("cloud_edit_file", "Missing 'target'.")
        val replacement = arguments["replacement"]?.toString()
            ?: return ActionExecutionResult.failure("cloud_edit_file", "Missing 'replacement'.")
        val msg = arguments["commit_message"]?.toString() ?: "OPERA Cloud Self-Edit: update $path"
        val replaceAll = (arguments["replace_all"] as? Boolean) ?: (arguments["replace_all"]?.toString()?.toBooleanStrictOrNull() ?: false)
        val res = ai.jarvis.app.selfmod.GitHubCloudDevClient.getInstance(context).editFile(path, target, replacement, msg, replaceAll)
        return if (res.ok) ActionExecutionResult.success("cloud_edit_file", res.body)
        else ActionExecutionResult.failure("cloud_edit_file", res.error ?: "Failed to edit $path")
    }

    private suspend fun executeCloudWriteFile(arguments: Map<String, Any?>): ActionExecutionResult {
        val path = arguments["path"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("cloud_write_file", "Missing 'path'.")
        val content = arguments["content"]?.toString()
            ?: return ActionExecutionResult.failure("cloud_write_file", "Missing 'content'.")
        val msg = arguments["commit_message"]?.toString() ?: "OPERA Cloud Self-Edit: write $path"
        val res = ai.jarvis.app.selfmod.GitHubCloudDevClient.getInstance(context).writeFile(path, content, msg)
        return if (res.ok) ActionExecutionResult.success("cloud_write_file", res.body)
        else ActionExecutionResult.failure("cloud_write_file", res.error ?: "Failed to write $path")
    }

    private suspend fun executeCloudBuildStatus(arguments: Map<String, Any?>): ActionExecutionResult {
        val wait = (arguments["wait"] as? Boolean) ?: (arguments["wait"]?.toString()?.toBooleanStrictOrNull() ?: false)
        val res = ai.jarvis.app.selfmod.GitHubCloudDevClient.getInstance(context).checkBuildStatus(wait)
        return if (res.ok) ActionExecutionResult.success("cloud_build_status", res.body)
        else ActionExecutionResult.failure("cloud_build_status", res.error ?: "Cloud build check failed")
    }

    private suspend fun executeCloudDownloadAndInstallApk(arguments: Map<String, Any?>): ActionExecutionResult {
        val wait = (arguments["wait"] as? Boolean) ?: (arguments["wait"]?.toString()?.toBooleanStrictOrNull() ?: true)
        val res = ai.jarvis.app.selfmod.GitHubCloudDevClient.getInstance(context).downloadAndLaunchInstaller(wait)
        return if (res.ok) ActionExecutionResult.success("cloud_download_and_install_apk", res.body)
        else ActionExecutionResult.failure("cloud_download_and_install_apk", res.error ?: "Cloud APK download/install failed")
    }

    private fun executeOpenFloatingPoseEditor(): ActionExecutionResult {
        ai.jarvis.app.floating.FloatingCharacterManager.getInstance(context).requestOpenPoseStudio()
        return ActionExecutionResult.success(
            "open_floating_pose_editor",
            "Floating Character Pose Studio opened! Upload an image/GIF/video, choose feeling, preview the live trial, and tap SET OK."
        )
    }

    private fun executeSetFloatingCharacterPose(arguments: Map<String, Any?>): ActionExecutionResult {
        val feeling = arguments["feeling"]?.toString()?.takeIf { it.isNotBlank() } ?: "idle"
        val reset = (arguments["reset"] as? Boolean) ?: (arguments["reset"]?.toString()?.toBooleanStrictOrNull() ?: false)
        val mgr = ai.jarvis.app.floating.FloatingCharacterManager.getInstance(context)
        val norm = mgr.normalizeFeeling(feeling)
        if (reset) {
            mgr.clearPose(norm)
            return ActionExecutionResult.success("set_floating_character_pose", "Reset '$norm' pose to default.")
        }
        mgr.setActiveFeeling(norm)
        return ActionExecutionResult.success("set_floating_character_pose", "Floating character feeling switched to '$norm' immediately!")
    }

    private fun executeOpenDeepLink(arguments: Map<String, Any?>): ActionExecutionResult {
        val uri = arguments["uri"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("open_deep_link", "Missing 'uri'.")
        val pkg = arguments["package_name"]?.toString()
        val res = ai.jarvis.app.device.AndroidExecutionRouter(context).openDeepLink(uri, pkg)
        return if (res.ok) ActionExecutionResult.success("open_deep_link", "[${res.layerUsed}] ${res.summary}")
        else ActionExecutionResult.failure("open_deep_link", res.error ?: "Deep link failed")
    }

    private fun executeShareContentIntent(arguments: Map<String, Any?>): ActionExecutionResult {
        val text = arguments["text"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("share_content_intent", "Missing 'text'.")
        val title = arguments["title"]?.toString() ?: "Share"
        val pkg = arguments["package_name"]?.toString()
        val res = ai.jarvis.app.device.AndroidExecutionRouter(context).shareContentIntent(text, title, pkg)
        return if (res.ok) ActionExecutionResult.success("share_content_intent", "[${res.layerUsed}] ${res.summary}")
        else ActionExecutionResult.failure("share_content_intent", res.error ?: "Share intent failed")
    }

    private suspend fun executeQueryContentProvider(arguments: Map<String, Any?>): ActionExecutionResult {
        val domain = arguments["domain"]?.toString()?.takeIf { it.isNotBlank() } ?: "contacts"
        val search = arguments["search"]?.toString() ?: ""
        val limit = (arguments["limit"] as? Number)?.toInt() ?: arguments["limit"]?.toString()?.toIntOrNull() ?: 10
        val res = ai.jarvis.app.device.AndroidExecutionRouter(context).queryContentProvider(domain, search, limit)
        return if (res.ok) ActionExecutionResult.success("query_content_provider", "[${res.layerUsed}]\n${res.summary}")
        else ActionExecutionResult.failure("query_content_provider", res.error ?: "Content provider query failed")
    }

    private suspend fun executePrivilegedShell(arguments: Map<String, Any?>): ActionExecutionResult {
        val cmd = arguments["command"]?.toString()?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("execute_privileged_shell", "Missing 'command'.")
        val res = ai.jarvis.app.device.AndroidExecutionRouter(context).executePrivilegedShell(cmd)
        return if (res.ok) ActionExecutionResult.success("execute_privileged_shell", "[${res.layerUsed}]\n${res.summary}")
        else ActionExecutionResult.failure("execute_privileged_shell", res.error ?: "Shell execution failed")
    }

    private fun executeSetMicState(toolName: String, arguments: Map<String, Any?>): ActionExecutionResult {
        val enabled = when (toolName) {
            "disable_mic" -> false
            "enable_mic" -> true
            else -> {
                val raw = arguments["enabled"]
                when (raw) {
                    is Boolean -> raw
                    is String -> raw.equals("true", ignoreCase = true)
                    else -> false
                }
            }
        }
        return if (!enabled) {
            ai.jarvis.app.voice.WakeWordDetectionService.disableMic(context)
            ActionExecutionResult.success(
                "set_mic_state",
                "Mic completely band kar diya gaya hai. Ab OPERA kuch bhi nahi sunegi. Wapas on karne ke liye 'enable mic' bolein/likhein."
            )
        } else {
            ai.jarvis.app.voice.WakeWordDetectionService.enableMic(context)
            ActionExecutionResult.success(
                "set_mic_state",
                "Mic wapas chalu ho gaya hai. Ab OPERA sun rahi hai."
            )
        }
    }

    private suspend fun executeLearnApp(arguments: Map<String, Any?>): ActionExecutionResult {
        val appName = (arguments["app_name"] ?: arguments["name"] ?: arguments["package_name"])?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("learn_app", "Missing 'app_name'.")
        val res = ai.jarvis.app.selfmod.AppKnowledgeEngine.getInstance(context).learnApp(appName)
        return if (res.ok) {
            ActionExecutionResult.success("learn_app", res.report)
        } else {
            ActionExecutionResult.failure("learn_app", res.report)
        }
    }

    private fun executeListLearnedApps(): ActionExecutionResult {
        val apps = ai.jarvis.app.selfmod.AppKnowledgeEngine.getInstance(context).listLearnedApps()
        if (apps.isEmpty()) {
            return ActionExecutionResult.success("list_learned_apps", "Abhi koi app learn nahi kiya gaya hai. 'learn app <name>' bolein.")
        }
        val summary = apps.joinToString("\n") { app ->
            "- ${app.appName} (${app.packageName.ifBlank { "uninstalled" }}): ${app.features.size} features, ${app.clickFlows.size} click flows"
        }
        return ActionExecutionResult.success("list_learned_apps", "Learned Apps in OPERA System:\n$summary")
    }

    private suspend fun executeLearnAllInstalledApps(): ActionExecutionResult {
        val summary = ai.jarvis.app.selfmod.AppKnowledgeEngine.getInstance(context).learnAllInstalledApps(maxOnlineEnrich = 8)
        return ActionExecutionResult.success("learn_all_installed_apps", summary)
    }

    private fun executeShareMediaToApp(arguments: Map<String, Any?>): ActionExecutionResult {
        val appName = (arguments["app_name"] ?: arguments["package_name"] ?: arguments["app"])?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("share_media_to_app", "Missing 'app_name'.")
        val fileQuery = (arguments["file_query"] ?: arguments["file_path"] ?: arguments["query"])?.toString()?.trim() ?: "latest"
        val caption = (arguments["caption"] ?: arguments["text"])?.toString() ?: ""

        val res = ai.jarvis.app.device.intelligence.ApplicationResolutionEngine.getInstance(context).resolveRequestedApplication(appName)
        val pkg = when (res) {
            is ai.jarvis.app.device.intelligence.AppResolutionResult.Resolved -> res.app.packageName
            is ai.jarvis.app.device.intelligence.AppResolutionResult.Ambiguous -> res.candidates.firstOrNull()?.packageName
            is ai.jarvis.app.device.intelligence.AppResolutionResult.NotFound -> null
        } ?: return ActionExecutionResult.failure("share_media_to_app", "App '$appName' not found on device.")

        val media = ai.jarvis.app.whatsapp.WhatsAppIntegrationManager(context).resolveMediaForWhatsApp(fileQuery, "auto")
            ?: return ActionExecutionResult.failure("share_media_to_app", "Could not find file/media matching '$fileQuery'.")

        val (uri, mime, label) = media
        return try {
            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                setPackage(pkg)
                type = mime
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                if (caption.isNotBlank()) putExtra(android.content.Intent.EXTRA_TEXT, caption)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionExecutionResult.success("share_media_to_app", "Shared '$label' ($mime) directly to $appName ($pkg).")
        } catch (e: Exception) {
            ActionExecutionResult.failure("share_media_to_app", "Share to $appName failed: ${e.message}")
        }
    }

    private fun executeConfirmScreenPopup(arguments: Map<String, Any?>): ActionExecutionResult {
        val preferred = arguments["preferred_button"]?.toString()?.trim()?.takeIf { it.isNotBlank() }
        val candidates = buildList {
            if (preferred != null) add(preferred)
            addAll(listOf(
                "OK", "Ok", "Download now", "Download over any network", "Download",
                "Allow", "While using the app", "Continue", "Got it", "Accept",
                "Confirm", "Proceed", "Yes", "Install", "Done"
            ))
        }.distinct()

        for (label in candidates) {
            if (ai.jarvis.app.service.accessibility.JarvisAccessibilityService.clickNodeByText(label)) {
                return ActionExecutionResult.success("confirm_screen_popup", "Clicked popup confirmation button: '$label'")
            }
        }
        return ActionExecutionResult.failure("confirm_screen_popup", "No standard popup confirmation button found on screen.")
    }

    private fun executeSaveMemoryItem(arguments: Map<String, Any?>): ActionExecutionResult {
        val title = (arguments["title"] ?: arguments["key"] ?: "AI Memory")?.toString()?.trim().orEmpty()
        val content = (arguments["content"] ?: arguments["value"] ?: arguments["text"])?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("save_memory_item", "Missing 'content'.")
        val entry = ai.jarvis.app.selfmod.MemoryVaultManager.getInstance(context).addMemory(
            title = title,
            content = content,
            addedBy = "AI"
        )
        return ActionExecutionResult.success("save_memory_item", "Memory Bar me save ho gaya: '${entry.title}' (ID: ${entry.id})")
    }

    private fun executeListMemoryItems(): ActionExecutionResult {
        val list = ai.jarvis.app.selfmod.MemoryVaultManager.getInstance(context).memories.value
        if (list.isEmpty()) {
            return ActionExecutionResult.success("list_memory_items", "Memory Bar abhi khali hai.")
        }
        val text = list.joinToString("\n") { m ->
            val media = if (!m.mediaFileName.isNullOrBlank()) " [Media: ${m.mediaFileName}]" else ""
            "- [${m.id}] (${m.addedBy}) ${m.title}: ${m.content}$media"
        }
        return ActionExecutionResult.success("list_memory_items", text)
    }

    private fun executeDeleteMemoryItem(arguments: Map<String, Any?>): ActionExecutionResult {
        val q = (arguments["id_or_title"] ?: arguments["id"] ?: arguments["title"])?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: return ActionExecutionResult.failure("delete_memory_item", "Missing 'id_or_title'.")
        val ok = ai.jarvis.app.selfmod.MemoryVaultManager.getInstance(context).deleteMemory(q)
        return if (ok) ActionExecutionResult.success("delete_memory_item", "Memory item '$q' delete kar diya gaya.")
        else ActionExecutionResult.failure("delete_memory_item", "Memory item '$q' nahi mila.")
    }
}
