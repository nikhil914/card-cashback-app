package com.nikhil914.cashback.engine

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

enum class BillState { NO_STATEMENT, DUE, PARTLY_PAID, PAID_IN_FULL, CREDIT }

data class BillInput(
    val statementDate: LocalDate?,
    val dueDate: LocalDate?,
    /** "Amount to avoid interest" or "total amount due" from the latest statement. */
    val amountToAvoidInterest: BigDecimal?,
    val minimumDue: BigDecimal?,
    val paymentsSinceStatement: BigDecimal,
    val purchasesSinceStatement: BigDecimal,
    val monthlyInterestPct: Double?,
    val lateFeeAed: BigDecimal?,
)

data class BillStatus(
    val state: BillState,
    val remaining: BigDecimal,
    val minimumRemaining: BigDecimal,
    val credit: BigDecimal,
    val dueDate: LocalDate?,
    val nextBillSoFar: BigDecimal,
    /** Interest for one month if only the minimum is paid. */
    val interestIfMinimumOnly: BigDecimal?,
    val lateFeeAed: BigDecimal?,
) {
    fun daysToDue(today: LocalDate): Long? = dueDate?.let { java.time.temporal.ChronoUnit.DAYS.between(today, it) }
}

object Bills {
    fun status(input: BillInput): BillStatus {
        val owed = input.amountToAvoidInterest
        if (owed == null) {
            return BillStatus(
                BillState.NO_STATEMENT, Money.ZERO, Money.ZERO, Money.ZERO, input.dueDate,
                input.purchasesSinceStatement, null, input.lateFeeAed,
            )
        }
        val paid = input.paymentsSinceStatement
        val diff = owed - paid
        val remaining = diff.atLeastZero()
        val credit = (paid - owed).atLeastZero()
        val minLeft = ((input.minimumDue ?: Money.ZERO) - paid).atLeastZero()
        val state = when {
            credit.signum() > 0 -> BillState.CREDIT
            remaining.signum() == 0 -> BillState.PAID_IN_FULL
            paid.signum() > 0 -> BillState.PARTLY_PAID
            else -> BillState.DUE
        }
        val interest = input.monthlyInterestPct?.let { rate ->
            val unpaidAfterMin = (owed - (input.minimumDue ?: Money.ZERO)).atLeastZero()
            Money.pct(unpaidAfterMin, rate)
        }
        return BillStatus(state, remaining, minLeft, credit, input.dueDate, input.purchasesSinceStatement, interest, input.lateFeeAed)
    }

    /**
     * Amount to pay before the statement date so the reported balance is at or under
     * [targetPct] of the credit limit.
     */
    fun payBeforeStatement(balance: BigDecimal, creditLimit: BigDecimal, targetPct: Int): BigDecimal {
        val target = creditLimit.multiply(BigDecimal(targetPct)).divide(BigDecimal(100), 2, RoundingMode.DOWN)
        return (balance - target).atLeastZero()
    }

    fun utilisationPct(balance: BigDecimal, creditLimit: BigDecimal): Int =
        if (creditLimit.signum() <= 0) 0
        else balance.multiply(BigDecimal(100)).divide(creditLimit, 0, RoundingMode.HALF_UP).toInt()
}
