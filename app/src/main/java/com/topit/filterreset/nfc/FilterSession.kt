package com.topit.filterreset.nfc

import java.io.IOException
import kotlinx.coroutines.delay

/**
 * Follows one tag for as long as it stays in range.
 *
 * It keeps reading the tag to report whether contact is steady, and runs the
 * reset once the user asks for it. Until then it never sends the password or
 * writes anything.
 */
class FilterSession(
    private val resetter: FilterResetter,
    private val readIntervalMs: Long = 120L,
) {
    /**
     * @param takeRequest returns true once for each reset the user asked for
     * @param onContact called when contact becomes steady (true) or is lost (false)
     */
    suspend fun run(
        link: TagLink,
        takeRequest: () -> Boolean,
        onContact: (Boolean) -> Unit,
        onStep: (ResetStep) -> Unit,
        onResult: (ResetResult) -> Unit,
    ) {
        var goodReads = 0
        try {
            while (true) {
                if (takeRequest()) {
                    val result = resetter.reset(link, onStep)
                    onResult(result)
                    if (result == ResetResult.LOST_CAN_RETRY) return
                }
                if (!FilterResetter.isCandidate(link)) return

                try {
                    val reply = link.transceive(FilterProtocol.readFirstPage())
                    if (reply.size != FilterProtocol.READ_REPLY_SIZE) return
                    if (++goodReads == STEADY_READS) onContact(true)
                } catch (_: IOException) {
                    if (goodReads >= STEADY_READS) onContact(false)
                    goodReads = 0
                    if (!recover(link)) return
                }
                delay(readIntervalMs)
            }
        } finally {
            if (goodReads >= STEADY_READS) onContact(false)
        }
    }

    private suspend fun recover(link: TagLink): Boolean {
        repeat(RECOVERY_ATTEMPTS) {
            if (link.isStillPresent()) return true
            delay(readIntervalMs)
        }
        return false
    }

    companion object {
        const val STEADY_READS = 3
        private const val RECOVERY_ATTEMPTS = 3
    }
}
