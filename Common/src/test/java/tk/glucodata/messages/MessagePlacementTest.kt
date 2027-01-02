package tk.glucodata.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessagePlacementTest {
    @Test
    fun theLowerEdgeIsUsedWhenItIsFree() {
        assertEquals(MessagePlacement(900), placeMessage(0, 1000, 100, listOf(TouchBand(0, 900))))
    }

    @Test
    fun aButtonAtTheBottomSendsTheMessageToTheTop() {
        assertEquals(MessagePlacement(50), placeMessage(50, 1000, 100, listOf(TouchBand(880, 960))))
    }

    @Test
    fun aFullScreenIsMadeSmallerSoNothingIsCovered() {
        val touchable = listOf(TouchBand(50, 200), TouchBand(880, 1000))
        val placement = placeMessage(50, 1000, 100, touchable)
        assertEquals(900, placement.barTop)
        touchable.forEach {
            val bottom = placement.contentTop + (it.bottom - placement.contentTop) * placement.contentScale
            assertTrue("$bottom", bottom <= placement.barTop + 0.01f)
        }
    }

    @Test
    fun theKeyboardCountsAsTheLowerEdge() {
        // The keyboard takes everything below 500; the button under it cannot be covered.
        assertEquals(MessagePlacement(400), placeMessage(0, 500, 100, listOf(TouchBand(100, 300), TouchBand(880, 960))))
    }
}
