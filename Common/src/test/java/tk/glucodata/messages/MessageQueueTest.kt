package tk.glucodata.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MessageQueueTest {
    private var now = 0L
    private val queue = MessageQueue { now }

    private fun shownFor(ms: Long) {
        now += ms
        queue.shown(queue.current.value!!.id, ms)
    }

    private val text get() = queue.current.value?.text

    @Test
    fun aMessageStaysUntilItWasOnScreenLongEnough() {
        queue.add("Saved")
        now += 60_000 // nobody was looking
        assertEquals("Saved", text)
        shownFor(MessageQueue.MIN_SHOWN_MS - 1)
        assertEquals("Saved", text)
        shownFor(1)
        assertNull(text)
    }

    @Test
    fun longTextsStayLonger() {
        queue.add("x".repeat(100))
        shownFor(5_900)
        assertEquals(100, text?.length)
        shownFor(200)
        assertNull(text)
    }

    @Test
    fun accessibilitySettingsCanExtendTheTime() {
        queue.add("Saved")
        now += 20_000
        queue.shown(queue.current.value!!.id, 20_000) { _, _ -> 30_000 }
        assertEquals("Saved", text)
    }

    @Test
    fun messagesComeOneAfterTheOtherAndHurryWhenMoreAreWaiting() {
        queue.add("first")
        queue.add("second")
        shownFor(MessageQueue.HURRIED_MS)
        assertEquals("second", text)
        shownFor(MessageQueue.HURRIED_MS)
        assertEquals("second", text)
    }

    @Test
    fun anActionGetsTimeToBeUsedEvenWithMoreWaiting() {
        queue.add("deleted", "Undo") {}
        queue.add("second")
        shownFor(MessageQueue.HURRIED_MS)
        assertEquals("deleted", text)
        shownFor(MessageQueue.HURRIED_ACTION_MS)
        assertEquals("second", text)
    }

    @Test
    fun repeatedMessagesAreShownOnce() {
        queue.add("Turn on Bluetooth")
        shownFor(3_000)
        queue.add("Turn on Bluetooth")
        shownFor(3_000)
        assertEquals("Turn on Bluetooth", text)
        shownFor(1_000)
        assertNull(text)
    }

    @Test
    fun equalTextsWithAnActionAreDifferentMessages() {
        var undone = 0
        queue.add("deleted", "Undo") { undone = 1 }
        queue.add("deleted", "Undo") { undone = 2 }
        queue.finish(queue.current.value!!.id)
        queue.current.value!!.action!!.run()
        assertEquals(2, undone)
    }

    @Test
    fun whatNobodySawInTimeIsNotReplayed() {
        queue.add("old")
        now += MessageQueue.STALE_AFTER_MS + 1
        queue.dropStale()
        assertNull(text)
    }

    @Test
    fun anOutdatedMessageDoesNotHoldUpANewOne() {
        queue.add("old")
        now += MessageQueue.STALE_AFTER_MS + 1
        queue.add("new")
        assertEquals("new", text)
    }

    @Test
    fun waitingForItsTurnDoesNotMakeAMessageStale() {
        queue.add("x".repeat(200), "Undo") {}
        queue.add("second")
        repeat(3) { shownFor(1_000) }
        now += MessageQueue.STALE_AFTER_MS - 1
        queue.dropStale()
        shownFor(MessageQueue.HURRIED_ACTION_MS)
        assertEquals("second", text)
    }

    @Test
    fun finishingAnotherMessageLeavesTheCurrentOneAlone() {
        queue.add("first")
        val first = queue.current.value!!.id
        queue.finish(first)
        queue.add("second")
        queue.finish(first)
        queue.shown(first, 60_000)
        assertEquals("second", text)
    }
}
