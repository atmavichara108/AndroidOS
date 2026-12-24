package ru.rudra.androidos.pa.domain.intent

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecurrenceTest {

    @Test
    fun `null attr parses to no rule`() {
        assertNull(RecurrenceRule.parse(null))
    }

    @Test
    fun `legacy true falls back to weekly`() {
        val rule = RecurrenceRule.parse("true")
        assertEquals(RecurrencePeriod.WEEKLY, rule?.period)
    }

    @Test
    fun `period values parse round trip`() {
        RecurrencePeriod.entries.forEach { period ->
            val rule = RecurrenceRule.parse(period.attrValue)
            assertEquals(period, rule?.period)
            assertEquals(period.attrValue, rule?.toAttrValue())
        }
    }

    @Test
    fun `unknown attr parses to no rule`() {
        assertNull(RecurrenceRule.parse("иногда"))
    }

    @Test
    fun `nextDue advances by period`() {
        val start = LocalDate.of(2026, 12, 24)
        assertEquals(LocalDate.of(2026, 12, 25), RecurrenceRule.of(RecurrencePeriod.DAILY).nextDue(start))
        assertEquals(LocalDate.of(2026, 12, 31), RecurrenceRule.of(RecurrencePeriod.WEEKLY).nextDue(start))
        assertEquals(LocalDate.of(2027, 1, 24), RecurrenceRule.of(RecurrencePeriod.MONTHLY).nextDue(start))
    }

    @Test
    fun `monthly handles month end`() {
        val rule = RecurrenceRule.of(RecurrencePeriod.MONTHLY)
        assertEquals(LocalDate.of(2026, 2, 28), rule.nextDue(LocalDate.of(2026, 1, 31)))
    }
}
