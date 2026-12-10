package com.nikhil914.cashback.capture

import com.nikhil914.cashback.data.repo.PortfolioSnapshot
import com.nikhil914.cashback.data.repo.Settings
import com.nikhil914.cashback.data.db.OfferEntity
import com.nikhil914.cashback.engine.BillState
import com.nikhil914.cashback.engine.Bills
import com.nikhil914.cashback.engine.Money
import com.nikhil914.cashback.engine.Nudges
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

data class Alert(val key: String, val channel: String, val title: String, val text: String)

/** Works out which reminders and alerts are due today. Each has a key so it is shown only once. */
object AlertPlanner {
    private val dayFmt = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

    fun plan(s: PortfolioSnapshot, settings: Settings, offers: List<OfferEntity>, today: LocalDate = s.today): List<Alert> {
        val out = ArrayList<Alert>()
        for (c in s.cards.filter { it.entity.isActive }) {
            val bill = c.bill
            val due = bill.dueDate
            if (settings.alertBills && due != null && bill.remaining.signum() > 0 &&
                (bill.state == BillState.DUE || bill.state == BillState.PARTLY_PAID)
            ) {
                val days = ChronoUnit.DAYS.between(today, due)
                if (days == 5L || days == 1L) {
                    val fee = bill.lateFeeAed?.let { " Late fee ${Money.formatShort(it)}." } ?: ""
                    out += Alert(
                        "due-${c.entity.id}-$due-$days", "bills", "${c.name}: pay by ${due.format(dayFmt)}",
                        "${Money.formatShort(bill.remaining)} left to avoid interest.$fee",
                    )
                }
            }
            val stmt = c.nextStatementDate
            val limit = c.entity.creditLimitFils?.let(Money::fromFils)
            val balance = c.balance
            if (settings.alertStatementDate && stmt != null && limit != null && balance != null &&
                ChronoUnit.DAYS.between(today, stmt) == 3L
            ) {
                val pay = Bills.payBeforeStatement(balance, limit, settings.creditTargetPct)
                val pct = Bills.utilisationPct(balance, limit)
                val tail = if (pay.signum() > 0) "Pay ${Money.formatShort(pay)} now to report under ${settings.creditTargetPct}%." else "Already under ${settings.creditTargetPct}%."
                out += Alert(
                    "stmt-${c.entity.id}-$stmt", "statement", "${c.name}: statement on ${stmt.format(dayFmt)}",
                    "Balance ${Money.formatShort(balance)} ($pct% of limit). $tail",
                )
            }
            val t = c.tracker
            if (c.usable && t != null) {
                if (settings.alertMinSpend && t.moreToUnlock.signum() > 0 && !t.minimumMeasuredLastPeriod &&
                    ChronoUnit.DAYS.between(today, c.period.lastDay) == 3L
                ) {
                    out += Alert(
                        "min-${c.entity.id}-${c.period.start}", "spend", "${c.name}: ${Money.formatShort(t.moreToUnlock)} to unlock",
                        "Spend ${Money.formatShort(t.moreToUnlock)} more by ${c.period.lastDay.format(dayFmt)} or this month earns nothing.",
                    )
                }
                // Early heads-up: close to unlocking the minimum, or close to the cap.
                for (n in Nudges.thresholds(c.entity.id, c.name, c.period.start.toString(), t)) {
                    val on = if (n.key.startsWith("near-min")) settings.alertMinSpend else settings.alertCapReached
                    if (on) out += Alert(n.key, "spend", n.title, n.text)
                }
                if (settings.alertCapReached && t.capLeftAed != null && t.capLeftAed!!.signum() == 0) {
                    out += Alert(
                        "cap-${c.entity.id}-${c.period.start}", "spend", "${c.name}: cashback cap reached",
                        "Use another card for the rest of the month.",
                    )
                }
            }
        }
        if (settings.alertOffers) {
            for (o in offers) {
                val end = o.endDate?.let(LocalDate::ofEpochDay) ?: continue
                if (ChronoUnit.DAYS.between(today, end) == 1L) {
                    val code = o.promoCode?.let { " Code $it." } ?: ""
                    out += Alert("offer-${o.id}", "offers", "Offer ends tomorrow: ${o.merchant ?: o.sender}", "${o.value ?: ""} ${o.offerType.lowercase().replace('_', ' ')}.$code".trim())
                }
            }
        }
        return out
    }
}
