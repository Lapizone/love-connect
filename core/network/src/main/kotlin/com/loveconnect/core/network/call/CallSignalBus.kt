package com.loveconnect.core.network.call

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * In-process emergency signaling bus connecting FCM push (`CALL_ENDED`) directly to
 * `WebRtcCallManager` so a remote hangup terminates an active/ringing call immediately even if
 * the RTDB listener was briefly throttled or backgrounded.
 */
object CallSignalBus {
    private val _endedCallIds = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val endedCallIds: SharedFlow<String> = _endedCallIds.asSharedFlow()

    fun emitCallEnded(callId: String) {
        if (callId.isNotBlank()) {
            _endedCallIds.tryEmit(callId)
        }
    }
}
