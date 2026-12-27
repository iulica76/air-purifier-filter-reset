package com.topit.filterreset.nfc

import java.io.IOException

internal fun hex(value: String) = value.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

/** A small in-memory stand-in for the filter's tag. */
internal class FakeTag(
    override val uid: ByteArray = hex("04A03CAA1E7080"),
    override val isMemoryTag: Boolean = true,
    private val password: ByteArray = hex("CD91AFCC"),
    private val refusalThrows: Boolean = false,
    private val ignoreWrites: Boolean = false,
    /** Number of commands answered before the tag leaves the field. */
    private val leavesAfter: Int = Int.MAX_VALUE,
    /** Position of a single command that fails while the tag stays in range. */
    private var glitchAt: Int = -1,
) : TagLink {
    val memory = ByteArray(45 * 4) { it.toByte() }.also { hex("362AD001").copyInto(it, 8 * 4) }
    val original = memory.copyOf()
    val commands = mutableListOf<Byte>()
    private var authenticated = false

    override fun transceive(command: ByteArray): ByteArray {
        if (commands.size >= leavesAfter) throw IOException("Tag lost")
        if (commands.size == glitchAt) {
            glitchAt = -1
            throw IOException("Glitch")
        }
        commands += command[0]
        val nak = byteArrayOf(0)
        return when (command[0]) {
            0x1B.toByte() -> {
                authenticated = command.drop(1) == password.toList()
                if (authenticated) hex("0000") else if (refusalThrows) throw IOException("NAK") else nak
            }
            0x30.toByte() -> memory.copyOfRange(command[1] * 4, command[1] * 4 + 16)
            0xA2.toByte() -> if (authenticated) {
                if (!ignoreWrites) command.copyInto(memory, command[1] * 4, 2)
                byteArrayOf(0x0A)
            } else nak
            else -> nak
        }
    }

    override fun isStillPresent() = commands.size < leavesAfter
}
