package com.topit.filterreset.nfc

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class FilterSessionTest {

    private val contact = mutableListOf<Boolean>()
    private val results = mutableListOf<ResetResult>()

    /** Follows [tag] until it leaves, asking for one reset as soon as [pressWhen] allows it. */
    private fun follow(tag: FakeTag, pressWhen: () -> Boolean) = runBlocking {
        var pressed = false
        FilterSession(FilterResetter(pause = {}), readIntervalMs = 0).run(
            link = tag,
            takeRequest = { (!pressed && pressWhen()).also { if (it) pressed = true } },
            onContact = contact::add,
            onStep = {},
            onResult = results::add,
        )
    }

    @Test
    fun `without a request the tag is only read`() {
        val tag = FakeTag(leavesAfter = 20)
        follow(tag, pressWhen = { false })
        assertEquals(setOf<Byte>(0x30), tag.commands.toSet())
        assertArrayEquals(tag.original, tag.memory)
        assertEquals(listOf(true, false), contact)
        assertEquals(emptyList<ResetResult>(), results)
    }

    @Test
    fun `a request during steady contact resets the filter`() {
        val tag = FakeTag(leavesAfter = 40)
        follow(tag, pressWhen = { contact.lastOrNull() == true })
        assertEquals(listOf(ResetResult.SUCCESS), results)
        assertEquals(listOf(true, false), contact)
    }

    @Test
    fun `a request made before contact is served at once`() {
        follow(FakeTag(leavesAfter = 40), pressWhen = { true })
        assertEquals(listOf(ResetResult.SUCCESS), results)
    }

    @Test
    fun `contact that is too short is not reported`() {
        follow(FakeTag(leavesAfter = FilterSession.STEADY_READS - 1), pressWhen = { false })
        assertEquals(emptyList<Boolean>(), contact)
    }

    @Test
    fun `a brief glitch turns the light off and on again`() {
        follow(FakeTag(leavesAfter = 20, glitchAt = 8), pressWhen = { false })
        assertEquals(listOf(true, false, true, false), contact)
    }

    @Test
    fun `other cards never show as ready`() {
        val card = FakeTag(isMemoryTag = false)
        follow(card, pressWhen = { false })
        assertEquals(emptyList<Boolean>(), contact)
        assertEquals(emptyList<Byte>(), card.commands)
    }
}
