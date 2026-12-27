package com.topit.filterreset.nfc

import android.nfc.Tag
import android.nfc.tech.NfcA
import java.io.Closeable
import java.io.IOException

/** An open connection to a tag. Kept as an interface so the reset can be tested without NFC. */
interface TagLink {
    val uid: ByteArray

    /** True for simple memory tags like the filter's; false for bank cards, transit cards, etc. */
    val isMemoryTag: Boolean

    @Throws(IOException::class)
    fun transceive(command: ByteArray): ByteArray

    /** Reselects the tag and checks that it still answers. */
    fun isStillPresent(): Boolean
}

class NfcTagLink private constructor(private val nfcA: NfcA) : TagLink, Closeable {

    override val uid: ByteArray = nfcA.tag.id
    override val isMemoryTag: Boolean = nfcA.sak.toInt() == 0

    override fun transceive(command: ByteArray): ByteArray = guarded { nfcA.transceive(command) }

    override fun isStillPresent(): Boolean = try {
        guarded {
            nfcA.close()
            nfcA.connect()
            nfcA.transceive(FilterProtocol.readFirstPage()).size == FilterProtocol.READ_REPLY_SIZE
        }
    } catch (_: IOException) {
        false
    }

    override fun close() {
        try {
            nfcA.close()
        } catch (_: IOException) {
            // Already out of range, nothing left to release.
        } catch (_: SecurityException) {
            // Same, as reported by newer Android versions.
        }
    }

    companion object {
        /** Connects to [tag], or throws [IOException] if it is no longer in range. */
        @Throws(IOException::class)
        fun open(tag: Tag): NfcTagLink {
            val nfcA = NfcA.get(tag) ?: throw IOException("Not an NfcA tag")
            guarded { nfcA.connect() }
            return NfcTagLink(nfcA)
        }

        /**
         * Android reports a tag that left the field in several ways, including
         * SecurityException ("tag is out of date"). Treat them all as I/O errors.
         */
        private inline fun <T> guarded(block: () -> T): T = try {
            block()
        } catch (e: SecurityException) {
            throw IOException(e)
        } catch (e: IllegalStateException) {
            throw IOException(e)
        }
    }
}
