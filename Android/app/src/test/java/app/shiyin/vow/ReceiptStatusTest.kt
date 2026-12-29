package app.shiyin.vow

import app.shiyin.vow.data.History
import app.shiyin.vow.data.Record
import app.shiyin.vow.ui.Next
import app.shiyin.vow.ui.paperLines
import app.shiyin.vow.ui.receiptStatus
import app.shiyin.vow.ui.useTopTabs
import org.junit.Assert.*
import org.junit.Test

class ReceiptStatusTest {
    @Test fun onlyTabletWindowsUseTopTabsInBothOrientations() {
        assertFalse(useTopTabs(411f, 914f))
        assertFalse(useTopTabs(914f, 411f))
        assertFalse(useTopTabs(599f, 900f))
        assertTrue(useTopTabs(600f, 840f))
        assertTrue(useTopTabs(1024f, 768f))
        assertTrue(useTopTabs(768f, 1024f))
    }

    @Test fun writingSpaceTracksTheWindowAndTextSize() {
        assertEquals(4, paperLines(640f, 72f, 40f, true, false))
        assertEquals(5, paperLines(770f, 72f, 40f, false, false))
        assertEquals(8, paperLines(914f, 72f, 40f, false, false))
        assertEquals(11, paperLines(1320f, 72f, 40f, false, false))
        assertEquals(3, paperLines(914f, 72f, 58f, true, true))
    }

    @Test fun saveAgainOnlyAfterSavingAnAuthorizedReceipt() {
        val original = Record(sample(), History(checkedAt = 1))
        val saved = original.copy(history = original.history.copy(savedAt = 2))
        fun status(item: Record, owner: Boolean = true) = receiptStatus(item, null, Origin.BOOK, owner)
        assertEquals(Next.SAVE, status(original).next)
        assertEquals("再存一份", status(saved).next?.label)
        assertNull(status(saved, owner = false).next)
        assertEquals(Next.REVIEW, status(saved.copy(history = History(savedAt = 2))).next)
        assertEquals(Next.RESULTS, status(saved.copy(history = saved.history.copy(conflict = true))).next)
    }
}
