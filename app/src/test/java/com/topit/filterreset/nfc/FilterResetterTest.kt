package com.topit.filterreset.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FilterResetterTest {

    private val steps = mutableListOf<ResetStep>()
    private fun reset(tag: FakeTag) = FilterResetter(pause = {}).reset(tag, steps::add)
    private fun FakeTag.passwordsSent() = commands.count { it == 0x1B.toByte() }

    @Test
    fun `password matches the published examples`() {
        assertArrayEquals(hex("CD91AFCC"), FilterProtocol.password(hex("04A03CAA1E7080")))
        assertArrayEquals(hex("011853E8"), FilterProtocol.password(hex("12345678901234")))
    }

    @Test
    fun `commands match the published ones`() {
        assertArrayEquals(hex("1B011853E8"), FilterProtocol.authenticate(hex("12345678901234")))
        assertArrayEquals(hex("3008"), FilterProtocol.readCounter())
        assertArrayEquals(hex("A20800000000"), FilterProtocol.clearCounter())
    }

    @Test
    fun `reset clears the counter page and nothing else`() {
        val tag = FakeTag()
        assertEquals(ResetResult.SUCCESS, reset(tag))
        val expected = tag.original.copyOf().also { it.fill(0, 32, 36) }
        assertArrayEquals(expected, tag.memory)
        assertEquals(
            listOf(
                ResetStep.Detected,
                ResetStep.CheckingConnection,
                ResetStep.AccessGranted,
                ResetStep.Usage(30_419_510),
                ResetStep.Resetting,
                ResetStep.Verified,
            ),
            steps,
        )
    }

    @Test
    fun `a counter already at zero is not written`() {
        val tag = FakeTag().also { it.memory.fill(0, 32, 36) }
        assertEquals(ResetResult.SUCCESS, reset(tag))
        assertFalse(0xA2.toByte() in tag.commands)
    }

    @Test
    fun `a refused password is sent once and stops the reset`() {
        val tag = FakeTag(password = hex("FFFFFFFF"))
        assertEquals(ResetResult.DENIED, reset(tag))
        assertEquals(1, tag.passwordsSent())
        assertArrayEquals(tag.original, tag.memory)
    }

    @Test
    fun `silence after the password is not called a refusal and is not retried`() {
        val tag = FakeTag(password = hex("FFFFFFFF"), refusalThrows = true)
        assertEquals(ResetResult.NO_RESPONSE, reset(tag))
        assertEquals(1, tag.passwordsSent())
        assertArrayEquals(tag.original, tag.memory)
    }

    @Test
    fun `losing the tag allows a retry except while the password is pending`() {
        val steady = FilterResetter.STEADY_READS
        for (commands in 0 until steady) {
            val tag = FakeTag(leavesAfter = commands)
            assertEquals(ResetResult.LOST_CAN_RETRY, reset(tag))
            assertEquals(0, tag.passwordsSent())
        }
        assertEquals(ResetResult.LOST, reset(FakeTag(leavesAfter = steady)))
        for (commands in steady + 1..steady + 3) {
            assertEquals(ResetResult.LOST_CAN_RETRY, reset(FakeTag(leavesAfter = commands)))
        }
    }

    @Test
    fun `a brief glitch is recovered while the tag is in range`() {
        val steady = FilterResetter.STEADY_READS
        for (position in (0..steady + 3) - steady) {
            val tag = FakeTag(glitchAt = position)
            assertEquals(ResetResult.SUCCESS, reset(tag))
            assertEquals(0L, FilterProtocol.usageSeconds(tag.memory.copyOfRange(32, 36)))
        }
    }

    @Test
    fun `a write that did not stick is not reported as success`() {
        assertEquals(ResetResult.NOT_RESET, reset(FakeTag(ignoreWrites = true)))
        assertFalse(ResetStep.Verified in steps)
    }

    @Test
    fun `other kinds of tags are left alone`() {
        val card = FakeTag(isMemoryTag = false)
        val shortUid = FakeTag(uid = hex("04A03CAA"))
        for (tag in listOf(card, shortUid)) {
            assertEquals(ResetResult.UNSUPPORTED, reset(tag))
            assertEquals(emptyList<Byte>(), tag.commands)
        }
    }
}
