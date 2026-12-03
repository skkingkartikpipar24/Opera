package ai.jarvis.app.telephony

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat

class CallCapabilityDetector(private val context: Context) {

    fun detectCapabilities(): TelephonyCapabilities {
        val hasPhoneState = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val hasAnswerCalls = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        val isDefaultDialer = telecom?.defaultDialerPackage == context.packageName

        // Cellular audio injection policy:
        // On standard Android 10+ (including Android 14 / ColorOS 14), 3rd party apps CANNOT directly
        // inject digital audio into the cellular baseband downlink/uplink stream unless set as the Default Phone App / InCallService.
        // However, speakerphone acoustic bridging (playing through speakerphone & listening via microphone) IS 100% technically supported!
        val canDirectInject = isDefaultDialer
        val isSpeakerBridge = true

        val limitation = if (!canDirectInject) {
            "Android 14 restricts direct cellular digital audio injection to default dialer applications. Two-way AI live calls are performed via the authorized Speakerphone Audio Bridge."
        } else {
            "Default dialer access active. Full telephony control authorized."
        }

        return TelephonyCapabilities(
            canDetectIncomingCalls = hasPhoneState,
            canControlCalls = hasAnswerCalls,
            canInjectCellularAudioDirectly = canDirectInject,
            isSpeakerphoneBridgeSupported = isSpeakerBridge,
            limitationReport = limitation
        )
    }
}
