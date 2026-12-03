package ai.jarvis.app.telephony

import android.content.Context
import android.os.Build
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class CallStateManager(private val context: Context) {

    companion object {
        private const val TAG = "CallStateManager"
    }

    private val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager

    private val _callStateFlow = MutableStateFlow(CallMetadata(null, null, state = CallState.IDLE))
    val callStateFlow: StateFlow<CallMetadata> = _callStateFlow.asStateFlow()

    private var onCallRingingListener: ((String?) -> Unit)? = null
    private var onCallActiveListener: (() -> Unit)? = null
    private var onCallDisconnectedListener: (() -> Unit)? = null

    fun setCallListeners(
        onRinging: (String?) -> Unit,
        onActive: () -> Unit,
        onDisconnected: () -> Unit
    ) {
        this.onCallRingingListener = onRinging
        this.onCallActiveListener = onActive
        this.onCallDisconnectedListener = onDisconnected
        registerListener()
    }

    private fun registerListener() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                telephonyManager.registerTelephonyCallback(
                    context.mainExecutor,
                    object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                        override fun onCallStateChanged(state: Int) {
                            handleCallStateChange(state, null)
                        }
                    }
                )
            } else {
                @Suppress("DEPRECATION")
                telephonyManager.listen(object : PhoneStateListener() {
                    @Deprecated("Deprecated in Java")
                    override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                        handleCallStateChange(state, phoneNumber)
                    }
                }, PhoneStateListener.LISTEN_CALL_STATE)
            }
            Log.i(TAG, "Telephony call state listener registered.")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register call listener (permission check needed): ${e.message}")
        }
    }

    private fun handleCallStateChange(state: Int, incomingNumber: String?) {
        when (state) {
            TelephonyManager.CALL_STATE_RINGING -> {
                Log.i(TAG, "Incoming call ringing: $incomingNumber")
                _callStateFlow.value = CallMetadata(incomingNumber, null, state = CallState.RINGING)
                onCallRingingListener?.invoke(incomingNumber)
            }
            TelephonyManager.CALL_STATE_OFFHOOK -> {
                Log.i(TAG, "Call answered / active")
                _callStateFlow.value = _callStateFlow.value.copy(state = CallState.ACTIVE)
                onCallActiveListener?.invoke()
            }
            TelephonyManager.CALL_STATE_IDLE -> {
                Log.i(TAG, "Call idle / disconnected")
                _callStateFlow.value = CallMetadata(null, null, state = CallState.IDLE)
                onCallDisconnectedListener?.invoke()
            }
        }
    }
}
