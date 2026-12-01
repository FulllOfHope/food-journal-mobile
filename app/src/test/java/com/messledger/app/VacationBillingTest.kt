package com.messledger.app

import com.messledger.app.data.Config
import com.messledger.app.data.DayRule
import com.messledger.app.data.MealRecord
import com.messledger.app.data.MealType
import com.messledger.app.data.VacationRange
import com.messledger.app.domain.BillingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Vacation days close the mess completely without disturbing normal days. */
class VacationBillingTest {

    private val config = Config(
        priceBreakfast = 10f,
        priceLunch = 20f,
        priceDinner = 30f,
        taxPercent = 0f,
        allowedMisses = 25
    )
    private val first = LocalDate.of(2026, 10, 10)
    private val middle = LocalDate.of(2026, 10, 12)
    private val last = LocalDate.of(2026, 10, 14)
    private val nearby = LocalDate.of(2026, 10, 15)
    private val holiday = listOf(VacationRange.of(first, last))

    @Test
    fun reversedDatesBecomeAnInclusiveSpan() {
        val range = VacationRange.of(last, first)

        assertEquals(first.toString(), range.start)
        assertEquals(last.toString(), range.end)
        assertTrue(range.contains(first))
        assertTrue(range.contains(middle))
        assertTrue(range.contains(last))
        assertFalse(range.contains(nearby))
    }

    @Test
    fun overlappingAndAdjacentSpansAreMerged() {
        val merged = VacationRange.normalise(
            listOf(
                VacationRange.of(first, middle),
                VacationRange.of(middle, last),
                VacationRange.of(nearby, nearby.plusDays(2))
            )
        )

        assertEquals(1, merged.size)
        assertEquals(first, merged.first().first)
        assertEquals(nearby.plusDays(2), merged.first().last)
    }

    @Test
    fun aVacationClosesEveryMealAndOverridesAnySavedRule() {
        val withRule = config.copy(
            dayRules = mapOf(
                middle.toString() to DayRule(breakfast = true, lunchPortions = 2, dinner = true)
            )
        )
        val rule = BillingEngine.ruleFor(middle, withRule, holiday)

        assertFalse(rule.breakfast)
        assertEquals(0, rule.lunchPortions)
        assertFalse(rule.dinner)
        assertEquals(0f, BillingEngine.dayLiability(middle, emptyMap(), withRule, holiday), 0.001f)
    }

    @Test
    fun vacationDaysChargeNothingEvenWithGuests() {
        val records = mapOf(
            MealType.BREAKFAST to MealRecord(middle.toString(), MealType.BREAKFAST, true, null, 0L, 3),
            MealType.LUNCH to MealRecord(middle.toString(), MealType.LUNCH, false, null, 0L, 2)
        )

        assertEquals(0f, BillingEngine.dayLiability(middle, records, config, holiday), 0.001f)
    }

    @Test
    fun aDayJustOutsideTheVacationStillBillsNormally() {
        val rule = BillingEngine.ruleFor(nearby, config, holiday)

        assertTrue(rule.breakfast)
        assertEquals(1, rule.lunchPortions)
        assertTrue(rule.dinner)
        assertEquals(60f, BillingEngine.dayLiability(nearby, emptyMap(), config, holiday), 0.001f)
    }

    @Test
    fun recordsLeftOverFromBeforeTheHolidayAreNotBilled() {
        val records = listOf(
            MealRecord(middle.toString(), MealType.BREAKFAST, true, null, 0L, 0),
            MealRecord(middle.toString(), MealType.LUNCH, true, null, 0L, 2),
            MealRecord(nearby.toString(), MealType.DINNER, true, null, 0L, 0)
        )

        // The holiday contributes nothing; only the following day's dinner remains.
        assertEquals(30f, BillingEngine.calculateLiability(records, config, holiday), 0.001f)
    }
}
