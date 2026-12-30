package app.homebanking.tracker.capture

import android.app.Application
import android.app.Notification
import android.os.Bundle
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class NotificationTextTest {
    private fun read(extras: Bundle) = extras.firstText(Notification.EXTRA_BIG_TEXT, Notification.EXTRA_TEXT)

    @Test
    fun emptyLongTextDoesNotHideTheShortOne() {
        val extras = Bundle().apply {
            putCharSequence(Notification.EXTRA_BIG_TEXT, " ")
            putCharSequence(Notification.EXTRA_TEXT, "Hai speso 12,50 €")
        }
        assertEquals("Hai speso 12,50 €", read(extras))
    }

    @Test
    fun missingWrongOrHugeValuesAreHandled() {
        assertEquals("", read(Bundle()))
        assertEquals("", read(Bundle().apply { putInt(Notification.EXTRA_TEXT, 5) }))
        assertEquals(2_000, read(Bundle().apply { putCharSequence(Notification.EXTRA_TEXT, "a".repeat(50_000)) }).length)
    }
}
