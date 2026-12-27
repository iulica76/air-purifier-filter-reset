package com.topit.filterreset.nfc

import java.io.IOException

/** Progress reported while a reset is running. */
sealed interface ResetStep {
    data object Detected : ResetStep
    data object CheckingConnection : ResetStep
    data object AccessGranted : ResetStep
    data class Usage(val seconds: Long) : ResetStep
    data object AlreadyZero : ResetStep
    data object Resetting : ResetStep
    data object Verified : ResetStep
}

enum class ResetResult {
    SUCCESS,

    /** Contact was lost at a point where trying again automatically is safe. */
    LOST_CAN_RETRY,

    /** Contact was lost while sending the password; the user decides whether to retry. */
    LOST,

    /** The tag is in range but stayed silent when given the password. */
    NO_RESPONSE,

    /** The tag explicitly refused the password. */
    DENIED,
    UNSUPPORTED,
    NOT_RESET,
}

/**
 * Runs the whole reset: wait for steady contact, authenticate, read the usage,
 * clear it, read it back.
 *
 * Tags can be configured to lock permanently after several wrong passwords, so
 * the password is never sent again automatically unless the tag has accepted it.
 */
class FilterResetter(private val pause: () -> Unit = { Thread.sleep(CHECK_INTERVAL_MS) }) {

    fun reset(link: TagLink, onStep: (ResetStep) -> Unit): ResetResult {
        if (!isCandidate(link)) return ResetResult.UNSUPPORTED
        onStep(ResetStep.Detected)

        // A brief glitch does not make Android announce the tag again, so while
        // it is still in range the retry has to happen here.
        repeat(MAX_ATTEMPTS) {
            val result = attempt(link, onStep)
            if (result != ResetResult.LOST_CAN_RETRY || !link.isStillPresent()) return result
        }
        return ResetResult.NOT_RESET
    }

    private fun attempt(link: TagLink, onStep: (ResetStep) -> Unit): ResetResult {
        onStep(ResetStep.CheckingConnection)
        try {
            if (!isSteady(link)) return ResetResult.UNSUPPORTED
        } catch (_: IOException) {
            // The password has not been sent yet, so starting over is safe.
            return ResetResult.LOST_CAN_RETRY
        }

        val reply = try {
            link.transceive(FilterProtocol.authenticate(link.uid))
        } catch (_: IOException) {
            // Either poor contact or a refusal that the phone does not report as such.
            return if (link.isStillPresent()) ResetResult.NO_RESPONSE else ResetResult.LOST
        }
        if (reply.size != FilterProtocol.AUTH_REPLY_SIZE) return ResetResult.DENIED
        onStep(ResetStep.AccessGranted)

        return try {
            clearAndVerify(link, onStep)
        } catch (_: IOException) {
            ResetResult.LOST_CAN_RETRY
        }
    }

    /**
     * Reads the tag several times over about half a second, which gives the user time to
     * settle the phone. Throws if contact breaks; returns false if the tag refuses to be read.
     */
    private fun isSteady(link: TagLink): Boolean {
        repeat(STEADY_READS) {
            val reply = link.transceive(FilterProtocol.readFirstPage())
            if (reply.size != FilterProtocol.READ_REPLY_SIZE) return false
            pause()
        }
        return true
    }

    private fun clearAndVerify(link: TagLink, onStep: (ResetStep) -> Unit): ResetResult {
        val usage = readUsage(link) ?: return ResetResult.NOT_RESET
        onStep(ResetStep.Usage(usage))
        if (usage == 0L) {
            onStep(ResetStep.AlreadyZero)
            return ResetResult.SUCCESS
        }

        onStep(ResetStep.Resetting)
        if (!FilterProtocol.isAck(link.transceive(FilterProtocol.clearCounter()))) {
            return ResetResult.NOT_RESET
        }

        // Only a successful read-back counts as success.
        if (readUsage(link) != 0L) return ResetResult.NOT_RESET
        onStep(ResetStep.Verified)
        return ResetResult.SUCCESS
    }

    private fun readUsage(link: TagLink): Long? {
        val reply = link.transceive(FilterProtocol.readCounter())
        if (reply.size != FilterProtocol.READ_REPLY_SIZE) return null
        return FilterProtocol.usageSeconds(reply)
    }

    companion object {
        const val STEADY_READS = 5

        /** Whether the tag is of the kind used on filters. The password settles the rest. */
        fun isCandidate(link: TagLink): Boolean =
            link.isMemoryTag && link.uid.size == FilterProtocol.UID_LENGTH

        private const val CHECK_INTERVAL_MS = 100L
        private const val MAX_ATTEMPTS = 3
    }
}
