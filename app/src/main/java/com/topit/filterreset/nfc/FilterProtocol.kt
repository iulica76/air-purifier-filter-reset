package com.topit.filterreset.nfc

import java.security.MessageDigest

/**
 * The commands understood by the NFC tag (NTAG21x family) found on the filter.
 *
 * The purifier stores the filter usage in a single 4-byte page. Writing zeros
 * there makes the filter read as new. That page is the only one this app writes.
 */
object FilterProtocol {

    const val UID_LENGTH = 7
    const val PAGE_SIZE = 4

    /** A READ always returns four consecutive pages. */
    const val READ_REPLY_SIZE = 16

    /** A successful PWD_AUTH returns a 2-byte acknowledgement. */
    const val AUTH_REPLY_SIZE = 2

    private const val CMD_READ: Byte = 0x30
    private const val CMD_WRITE = 0xA2.toByte()
    private const val CMD_PWD_AUTH: Byte = 0x1B

    private const val FIRST_PAGE: Byte = 0x00
    private const val COUNTER_PAGE: Byte = 0x08

    private const val ACK: Byte = 0x0A

    /** Derives the tag password from its UID: four bytes picked out of the UID's SHA-1. */
    fun password(uid: ByteArray): ByteArray {
        require(uid.size == UID_LENGTH) { "Expected a $UID_LENGTH-byte UID" }
        val hash = MessageDigest.getInstance("SHA-1").digest(uid)
        val start = hash[0].toInt() and 0xFF
        return intArrayOf(0, 5, 13, 17)
            .map { offset -> hash[(start + offset) % hash.size] }
            .toByteArray()
    }

    fun authenticate(uid: ByteArray): ByteArray = byteArrayOf(CMD_PWD_AUTH) + password(uid)

    fun readFirstPage(): ByteArray = byteArrayOf(CMD_READ, FIRST_PAGE)

    fun readCounter(): ByteArray = byteArrayOf(CMD_READ, COUNTER_PAGE)

    fun clearCounter(): ByteArray = byteArrayOf(CMD_WRITE, COUNTER_PAGE) + ByteArray(PAGE_SIZE)

    fun isAck(reply: ByteArray): Boolean = reply.size == 1 && reply[0] == ACK

    /** Usage in seconds, stored least significant byte first. */
    fun usageSeconds(reply: ByteArray): Long =
        (0 until PAGE_SIZE).sumOf { i -> (reply[i].toLong() and 0xFF) shl (8 * i) }
}
