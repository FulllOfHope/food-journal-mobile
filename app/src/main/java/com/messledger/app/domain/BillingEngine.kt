package com.messledger.app.domain

import com.messledger.app.data.Config
import com.messledger.app.data.DayRule
import com.messledger.app.data.MealRecord
import com.messledger.app.data.MealType
import com.messledger.app.data.VacationRange
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter

object BillingEngine {
    private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    /** The weekday rules the mess follows unless a date says otherwise. */
    fun defaultRule(date: LocalDate): DayRule =
        if (date.dayOfWeek == DayOfWeek.SATURDAY) {
            DayRule(breakfast = true, lunchPortions = 2, dinner = false)
        } else {
            DayRule(breakfast = true, lunchPortions = 1, dinner = true)
        }

    /** True when the date falls inside a saved vacation span. */
    fun isVacation(date: LocalDate, vacations: List<VacationRange>): Boolean =
        vacations.any { it.contains(date) }

    /**
     * The saved override for a date, or the weekday default if none exists.
     * A vacation closes every meal, so no record can be logged, no rebate is
     * spent and the day contributes nothing to the bill.
     */
    fun ruleFor(
        date: LocalDate,
        config: Config,
        vacations: List<VacationRange> = emptyList()
    ): DayRule = when {
        isVacation(date, vacations) -> DayRule(breakfast = false, lunchPortions = 0, dinner = false)
        else -> config.dayRules[date.toString()] ?: defaultRule(date)
    }

    /** One portion of a meal, before tax. Feasts are set per date. */
    fun mealUnitPrice(
        date: LocalDate,
        mealType: MealType,
        config: Config,
        vacations: List<VacationRange> = emptyList()
    ): Float {
        val rule = ruleFor(date, config, vacations)
        return when (mealType) {
            MealType.BREAKFAST -> if (rule.breakfast) config.priceBreakfast else 0f
            MealType.LUNCH -> config.priceLunch * rule.lunchPortions
            MealType.DINNER -> if (rule.dinner) config.priceDinner else 0f
        }
    }

    /**
     * Cost of one day before tax.
     *
     * The mess serves every meal unless you say otherwise, so a meal with no
     * record is billed as eaten. That default is the whole point of the
     * journal: you tick the meals you skipped, not the ones you ate. Days you
     * never opened therefore still cost their full amount.
     *
     * Saturday lunch is two portions and Saturday dinner is closed. Guests are
     * charged on top and never consume a rebate.
     */
    fun daySubtotal(
        date: LocalDate,
        records: Map<MealType, MealRecord>,
        config: Config,
        vacations: List<VacationRange> = emptyList()
    ): Float {
        val rule = ruleFor(date, config, vacations)
        var subtotal = 0.0f

        if (rule.breakfast && records[MealType.BREAKFAST]?.status != false) {
            subtotal += config.priceBreakfast
        }
        if (rule.lunchPortions > 0 && records[MealType.LUNCH]?.status != false) {
            subtotal += config.priceLunch * rule.lunchPortions
        }
        if (rule.dinner && records[MealType.DINNER]?.status != false) {
            subtotal += config.priceDinner
        }

        for (mealType in MealType.values()) {
            val guests = records[mealType]?.guestCount ?: 0
            if (guests > 0) {
                subtotal += mealUnitPrice(date, mealType, config, vacations) * guests
            }
        }

        return subtotal
    }

    /**
     * Cost of one day, including tax.
     */
    fun dayLiability(
        date: LocalDate,
        records: Map<MealType, MealRecord>,
        config: Config,
        vacations: List<VacationRange> = emptyList()
    ): Float {
        val taxMultiplier = 1.0f + (config.taxPercent / 100.0f)
        return daySubtotal(date, records, config, vacations) * taxMultiplier
    }

    /**
     * Calculates total liability based on exact meals eaten, applying tax.
     * Saturday Lunch = 2 portions. Saturday Dinner = 0 portions.
     * Guest portions are billed even when the host's meal was skipped.
     */
    fun calculateLiability(
        records: List<MealRecord>,
        config: Config,
        vacations: List<VacationRange> = emptyList()
    ): Float {
        var subtotal = 0.0f
        for (record in records) {
            val date = LocalDate.parse(record.date, dateFormatter)
            val unitPrice = mealUnitPrice(date, record.mealType, config, vacations)

            if (record.status) {
                subtotal += unitPrice
            }
            subtotal += unitPrice * record.guestCount.coerceAtLeast(0)
        }

        val taxMultiplier = 1.0f + (config.taxPercent / 100.0f)
        return subtotal * taxMultiplier
    }

    /**
     * The billing cycle containing [date]: 3rd of a month through the 2nd of
     * the next. Dates on the 1st or 2nd belong to the previous month's cycle.
     */
    fun cycleRange(date: LocalDate): Pair<LocalDate, LocalDate> {
        val startMonth = if (date.dayOfMonth < 3) date.minusMonths(1) else date
        val start = startMonth.withDayOfMonth(3)
        return start to start.plusMonths(1).minusDays(1)
    }

    /**
     * Group records by cycle and batch.
     * Cycle runs from 3rd of current month to 2nd of next month.
     * Batch 1: 3rd to 17th
     * Batch 2: 18th to 2nd
     */
    fun filterForCycle(records: List<MealRecord>, cycleYear: Int, cycleMonth: Int): List<MealRecord> {
        val startDate = LocalDate.of(cycleYear, cycleMonth, 3)
        val endDate = startDate.plusMonths(1).minusDays(1) // Up to 2nd of next month

        return records.filter {
            val d = LocalDate.parse(it.date, dateFormatter)
            !d.isBefore(startDate) && !d.isAfter(endDate)
        }
    }
    
    fun filterForBatch1(cycleRecords: List<MealRecord>): List<MealRecord> {
        return cycleRecords.filter {
            val d = LocalDate.parse(it.date, dateFormatter)
            d.dayOfMonth in 3..17
        }
    }

    fun filterForBatch2(cycleRecords: List<MealRecord>): List<MealRecord> {
        return cycleRecords.filter {
            val d = LocalDate.parse(it.date, dateFormatter)
            d.dayOfMonth >= 18 || d.dayOfMonth <= 2
        }
    }
}
