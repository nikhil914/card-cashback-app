package com.nikhil914.cashback.engine

import com.nikhil914.cashback.engine.model.Period
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

val DUBAI: ZoneId = ZoneId.of("Asia/Dubai")

/** Half-open date range [start, endExclusive) in Asia/Dubai local dates. */
data class PeriodRange(val start: LocalDate, val endExclusive: LocalDate) {
    val startInstant: Instant get() = start.atStartOfDay(DUBAI).toInstant()
    val endInstant: Instant get() = endExclusive.atStartOfDay(DUBAI).toInstant()
    val lastDay: LocalDate get() = endExclusive.minusDays(1)

    operator fun contains(instant: Instant): Boolean = !instant.isBefore(startInstant) && instant.isBefore(endInstant)
    operator fun contains(date: LocalDate): Boolean = !date.isBefore(start) && date.isBefore(endExclusive)

    fun daysLeft(today: LocalDate): Long = if (today >= endExclusive) 0 else ChronoUnit.DAYS.between(today, endExclusive)

    fun daysTotal(): Long = ChronoUnit.DAYS.between(start, endExclusive)
}

object Periods {
    fun localDate(instant: Instant): LocalDate = instant.atZone(DUBAI).toLocalDate()

    fun calendarMonth(date: LocalDate): PeriodRange {
        val ym = YearMonth.from(date)
        return PeriodRange(ym.atDay(1), ym.plusMonths(1).atDay(1))
    }

    /**
     * Statement cycle that contains [date]. The cycle starts on the statement date itself,
     * so a transaction dated on the statement date belongs to the next cycle.
     */
    fun statementCycle(date: LocalDate, statementDay: Int): PeriodRange {
        val thisMonth = statementDateIn(YearMonth.from(date), statementDay)
        val start = if (date >= thisMonth) thisMonth else statementDateIn(YearMonth.from(date).minusMonths(1), statementDay)
        val end = statementDateIn(YearMonth.from(start).plusMonths(1), statementDay)
        return PeriodRange(start, end)
    }

    fun statementDateIn(month: YearMonth, statementDay: Int): LocalDate =
        month.atDay(statementDay.coerceIn(1, month.lengthOfMonth()))

    fun periodFor(date: LocalDate, period: Period, statementDay: Int?): PeriodRange =
        if (period == Period.STATEMENT_CYCLE && statementDay != null) statementCycle(date, statementDay) else calendarMonth(date)

    fun previous(range: PeriodRange, period: Period, statementDay: Int?): PeriodRange =
        periodFor(range.start.minusDays(1), period, statementDay)

    /** Next date on or after [from] that falls on [day] of a month (clamped to month length). */
    fun nextDayOfMonth(from: LocalDate, day: Int): LocalDate {
        val candidate = statementDateIn(YearMonth.from(from), day)
        return if (candidate >= from) candidate else statementDateIn(YearMonth.from(from).plusMonths(1), day)
    }
}
