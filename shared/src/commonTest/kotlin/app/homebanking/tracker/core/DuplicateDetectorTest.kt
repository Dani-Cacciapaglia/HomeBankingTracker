package app.homebanking.tracker.core

import kotlin.test.Test
import kotlin.test.assertEquals

class DuplicateDetectorTest {
    private fun expense(
        source: Source,
        merchant: String? = "Esselunga",
        minute: Int = 0,
        cents: Long = 1250,
        card: String? = null,
        key: String = "$source-$minute",
    ) = ExpenseCandidate(source, key, minute * 60_000L, Payment(Money(cents, "EUR"), merchant, card))

    private val wallet = expense(Source.WALLET)

    @Test
    fun sameMerchantFromTwoSourcesIsDuplicate() {
        assertEquals(Match.DUPLICATE, DuplicateDetector.compare(wallet, expense(Source.BANK, "ESSELUNGA S.P.A. 0123 MILANO", 2)))
    }

    @Test
    fun virtualCardNumberDoesNotSplitTheExpense() {
        assertEquals(
            Match.DUPLICATE,
            DuplicateDetector.compare(expense(Source.WALLET, card = "1111"), expense(Source.BANK, card = "2222")),
        )
    }

    @Test
    fun differentMerchantsAreAskedToThePerson() {
        assertEquals(Match.DOUBTFUL, DuplicateDetector.compare(wallet, expense(Source.BANK, "SUMUP *MARIO", 1)))
        assertEquals(Match.DOUBTFUL, DuplicateDetector.compare(wallet, expense(Source.BANK, null, 1)))
    }

    @Test
    fun twoEqualPurchasesFromOneSourceStayTwo() {
        assertEquals(Match.DISTINCT, DuplicateDetector.compare(wallet, expense(Source.WALLET, minute = 3)))
    }

    @Test
    fun updatedNotificationIsDoubtful() {
        assertEquals(
            Match.DOUBTFUL,
            DuplicateDetector.compare(expense(Source.WALLET, key = "x"), expense(Source.WALLET, minute = 1, key = "x")),
        )
    }

    @Test
    fun differentAmountOrDistantTimeIsDistinct() {
        assertEquals(Match.DISTINCT, DuplicateDetector.compare(wallet, expense(Source.BANK, cents = 1300)))
        assertEquals(Match.DISTINCT, DuplicateDetector.compare(wallet, expense(Source.BANK, minute = 25 * 60)))
        assertEquals(Match.DISTINCT, DuplicateDetector.compare(wallet, expense(Source.BANK, "Bar", minute = 11)))
    }

    @Test
    fun lateNotificationsAreAskedToThePerson() {
        assertEquals(Match.DOUBTFUL, DuplicateDetector.compare(wallet, expense(Source.BANK, minute = 11)))
        assertEquals(
            Match.DOUBTFUL,
            DuplicateDetector.compare(expense(Source.BANK, key = "x"), expense(Source.BANK, minute = 60, key = "x")),
        )
    }
}
