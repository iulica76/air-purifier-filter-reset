package com.topit.filterreset

import android.app.Application
import android.nfc.Tag
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.topit.filterreset.nfc.FilterResetter
import com.topit.filterreset.nfc.FilterSession
import com.topit.filterreset.nfc.NfcTagLink
import com.topit.filterreset.nfc.ResetResult
import com.topit.filterreset.nfc.ResetStep
import java.io.IOException
import java.time.LocalTime
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class Phase { IDLE, WAITING, WORKING, SUCCESS, ERROR }

enum class NfcStatus { READY, OFF, MISSING }

enum class LogKind { INFO, SUCCESS, ERROR }

data class LogLine(val id: Long, val time: LocalTime, val text: String, val kind: LogKind)

data class UiState(
    val phase: Phase = Phase.IDLE,
    val nfc: NfcStatus = NfcStatus.READY,
    val log: List<LogLine> = emptyList(),
    /** True while the phone has steady contact with a tag. */
    val inContact: Boolean = false,
) {
    /** A reset can only start with a tag in place; a pending one can always be cancelled. */
    val canPress: Boolean
        get() = nfc == NfcStatus.READY && when (phase) {
            Phase.WORKING -> false
            Phase.WAITING -> true
            else -> inContact
        }
}

class ResetViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()

    /** True from pressing the button until a tag takes the request. Nothing is written otherwise. */
    private val armed = AtomicBoolean(false)

    private val session = FilterSession(FilterResetter())

    /** Only one tag is followed at a time; a new one waits for the previous to finish. */
    private val sessionLock = Mutex()

    @Volatile
    private var sessionJob: Job? = null

    /** The filter that was just reset, so its success message is not cleared too early. */
    private var lastResetUid: List<Byte>? = null

    /** Silent refusals in a row; the advice changes after the first one. */
    private var noResponseCount = 0

    /**
     * Screen updates, applied in order with a short pause between them. The reset
     * itself is too fast to follow, so only its display is slowed down, not the work.
     */
    private val updates = Channel<(UiState) -> UiState>(Channel.UNLIMITED)
    private var nextLogId = 0L

    init {
        viewModelScope.launch {
            for (update in updates) {
                _state.update(update)
                delay(LINE_DELAY_MS)
            }
        }
    }

    fun onNfcStatus(status: NfcStatus) {
        if (status != NfcStatus.READY && armed.getAndSet(false)) {
            post(R.string.log_cancelled, phase = Phase.IDLE)
        }
        _state.update { it.copy(nfc = status) }
    }

    fun onButtonPressed() {
        if (!_state.value.canPress) return
        when (_state.value.phase) {
            Phase.WAITING -> if (armed.getAndSet(false)) post(R.string.log_cancelled, phase = Phase.IDLE)
            else -> if (armed.compareAndSet(false, true)) {
                // The tag's session picks the request up right away. Switching the phase
                // here, not through the queue, keeps a double tap from asking twice.
                _state.update { it.copy(phase = Phase.WORKING) }
            }
        }
    }

    /** Called by the system on a background thread whenever a tag comes into range. */
    fun onTagDiscovered(tag: Tag) {
        sessionJob?.cancel()
        sessionJob = viewModelScope.launch(Dispatchers.IO) {
            sessionLock.withLock { follow(tag) }
        }
    }

    /** Stops following the tag when the app is no longer visible. */
    fun onHidden() {
        sessionJob?.cancel()
    }

    private suspend fun follow(tag: Tag) {
        val link = try {
            NfcTagLink.open(tag)
        } catch (_: IOException) {
            return // Gone already. A pending request stays pending for the next contact.
        }
        link.use {
            val uid = link.uid.toList()
            session.run(
                link = link,
                takeRequest = { armed.compareAndSet(true, false) },
                onContact = { inContact -> onContact(uid, inContact) },
                onStep = ::onStep,
                onResult = { result ->
                    if (result == ResetResult.SUCCESS) lastResetUid = uid
                    finish(result)
                },
            )
        }
        // The button may have been pressed just as contact broke.
        if (armed.get() && _state.value.phase != Phase.WAITING) {
            post(R.string.log_waiting, phase = Phase.WAITING)
        }
    }

    private fun onContact(uid: List<Byte>, inContact: Boolean) = _state.update { state ->
        // A new filter, or another try after an error, starts from a fresh button.
        val startOver = inContact &&
            (state.phase == Phase.ERROR || (state.phase == Phase.SUCCESS && uid != lastResetUid))
        state.copy(inContact = inContact, phase = if (startOver) Phase.IDLE else state.phase)
    }

    private fun onStep(step: ResetStep) = when (step) {
        ResetStep.Detected -> post(R.string.log_detected, phase = Phase.WORKING)
        ResetStep.CheckingConnection -> post(R.string.log_checking)
        ResetStep.AccessGranted -> post(R.string.log_granted)
        is ResetStep.Usage -> {
            val hours = step.seconds / SECONDS_PER_HOUR
            post(R.string.log_usage, args = arrayOf(format(hours), format(hours / HOURS_PER_DAY)))
        }
        ResetStep.AlreadyZero -> post(R.string.log_already_zero)
        ResetStep.Resetting -> post(R.string.log_resetting)
        ResetStep.Verified -> post(R.string.log_verified)
    }

    private fun finish(result: ResetResult) {
        noResponseCount = if (result == ResetResult.NO_RESPONSE) noResponseCount + 1 else 0
        showResult(result)
    }

    private fun showResult(result: ResetResult) = when (result) {
        ResetResult.SUCCESS -> post(R.string.log_done, LogKind.SUCCESS, Phase.SUCCESS)
        ResetResult.LOST_CAN_RETRY -> {
            // No password was refused, so the next contact may simply try again.
            armed.set(true)
            post(R.string.log_lost_retry, LogKind.ERROR, Phase.WAITING)
        }
        ResetResult.LOST -> post(R.string.log_lost, LogKind.ERROR, Phase.ERROR)
        ResetResult.NO_RESPONSE -> {
            val text = if (noResponseCount > 1) R.string.log_no_response_again else R.string.log_no_response
            post(text, LogKind.ERROR, Phase.ERROR)
        }
        ResetResult.DENIED -> post(R.string.log_denied, LogKind.ERROR, Phase.ERROR)
        ResetResult.UNSUPPORTED -> post(R.string.log_unsupported, LogKind.ERROR, Phase.ERROR)
        ResetResult.NOT_RESET -> post(R.string.log_not_reset, LogKind.ERROR, Phase.ERROR)
    }

    /** Queues a log line, stamped with the time it really happened, and optionally a new phase. */
    private fun post(
        textRes: Int,
        kind: LogKind = LogKind.INFO,
        phase: Phase? = null,
        args: Array<String> = emptyArray(),
    ) {
        val time = LocalTime.now()
        val text = getApplication<Application>().getString(textRes, *args)
        updates.trySend { state ->
            val line = LogLine(nextLogId++, time, text, kind)
            state.copy(phase = phase ?: state.phase, log = (state.log + line).takeLast(MAX_LOG_LINES))
        }
    }

    private fun format(value: Long): String = String.format(Locale.US, "%,d", value)

    private companion object {
        const val LINE_DELAY_MS = 220L
        const val MAX_LOG_LINES = 200
        const val SECONDS_PER_HOUR = 3600L
        const val HOURS_PER_DAY = 24L
    }
}
