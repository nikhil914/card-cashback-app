package com.nikhil914.cashback.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.nikhil914.cashback.app.MainActivity
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.app.prefs.UiPrefs
import com.nikhil914.cashback.app.screens.rowCashback
import com.nikhil914.cashback.app.ui.design.MoneyMode
import com.nikhil914.cashback.app.ui.design.moneyString
import com.nikhil914.cashback.data.db.AppDatabase
import com.nikhil914.cashback.data.repo.ChangeBus
import com.nikhil914.cashback.data.repo.Portfolio
import com.nikhil914.cashback.engine.CashbackEngine
import com.nikhil914.cashback.engine.Nudges
import com.nikhil914.cashback.capture.Alert
import com.nikhil914.cashback.capture.Notifier
import com.nikhil914.cashback.data.repo.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import java.math.BigDecimal
import javax.inject.Inject
import javax.inject.Singleton

/**
 * After a captured purchase is saved, posts one quiet note with the cashback it earned.
 * Runs only on the existing new-transaction event; does nothing when the toggle is off.
 */
@Singleton
class PostPurchaseNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bus: ChangeBus,
    private val db: AppDatabase,
    private val portfolio: Portfolio,
    private val uiPrefs: UiPrefs,
    private val notifier: Notifier,
    private val settings: SettingsRepository,
) {
    private val seen = context.getSharedPreferences("post_purchase", Context.MODE_PRIVATE)

    fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.channel_purchase), NotificationManager.IMPORTANCE_LOW),
        )
    }

    fun start(scope: CoroutineScope) {
        bus.changes.filter { it == "TRANSACTION" }.onEach { runCatching { handle() } }.launchIn(scope)
    }

    private suspend fun handle() {
        val prefs = uiPrefs.current()
        if (!prefs.postPurchaseNote && !prefs.missedNudge) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val t = db.transactions().observeRecent(1).first().firstOrNull() ?: return
        val last = seen.getLong("last", 0L)
        if (t.id <= last) return
        seen.edit().putLong("last", t.id).apply()
        if (t.type != "PURCHASE" || t.source == "MANUAL" || t.userCardId == null || t.needsReview) return

        val snap = portfolio.snapshot()
        val card = snap.cards.firstOrNull { it.entity.id == t.userCardId } ?: return
        smartNudges(snap, card, t, prefs.missedNudge)
        if (!prefs.postPurchaseNote) return
        val amount = com.nikhil914.cashback.engine.Money.fromFils(t.amountFils)
        val parts = ArrayList<String>()
        val merchant = t.merchantName ?: t.merchantRaw
        parts += if (merchant != null) {
            context.getString(R.string.note_title_merchant, moneyString(amount), merchant, card.name)
        } else {
            context.getString(R.string.note_title, moneyString(amount), card.name)
        }
        val cb = rowCashback(snap, listOf(t))[t.id]
        if (cb != null) parts += moneyString(cb.amount, signed = true)
        capLeftText(card, t)?.let { parts += it }

        val open = Intent(Intent.ACTION_VIEW, Uri.parse("cashback://txn/${t.id}"), context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(context, t.id.toInt(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_card)
            .setColor(ContextCompat.getColor(context, R.color.earned))
            .setContentTitle(parts.first())
            .setContentText(parts.drop(1).joinToString(" · "))
            .setContentIntent(pi)
            .addAction(0, context.getString(R.string.fix), pi)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTE_ID, n) }
    }

    /** Right after the purchase: a better card for next time, and "nearly unlocked" or "nearly capped" heads-ups. */
    private suspend fun smartNudges(
        snap: com.nikhil914.cashback.data.repo.PortfolioSnapshot,
        card: com.nikhil914.cashback.data.repo.CardView,
        t: com.nikhil914.cashback.data.db.TransactionEntity,
        missed: Boolean,
    ) {
        if (missed && card.usable) {
            Portfolio.toSpend(t)?.let { spend ->
                Nudges.missedCashback(spend, card.entity.id, snap.usableHeld, snap.offers)?.let { n ->
                    notifier.show(Alert(n.key, "spend", n.title, n.text))
                }
            }
        }
        val tracker = card.tracker ?: return
        if (!card.usable) return
        val s = settings.current()
        for (n in Nudges.thresholds(card.entity.id, card.name, card.period.start.toString(), tracker)) {
            val on = if (n.key.startsWith("near-min")) s.alertMinSpend else s.alertCapReached
            if (on) notifier.show(Alert(n.key, "spend", n.title, n.text))
        }
    }

    private fun capLeftText(card: com.nikhil914.cashback.data.repo.CardView, t: com.nikhil914.cashback.data.db.TransactionEntity): String? {
        val held = card.held ?: return null
        val spend = Portfolio.toSpend(t) ?: return null
        val ctx = held.context
        val r = CashbackEngine.earn(ctx, held.spends)
        val tier = r.tierIndex?.let { ctx.rule.tiers.getOrNull(it) }
        val m = CashbackEngine.match(ctx, tier, spend)
        val bucketLeft: BigDecimal? = r.bucket(m.key)?.capLeft
        return when {
            bucketLeft != null -> context.getString(R.string.note_cap_left_cat, m.label.lowercase(), moneyString(bucketLeft, MoneyMode.WHOLE))
            card.tracker?.capLeftAed != null -> context.getString(R.string.note_cap_left, moneyString(card.tracker!!.capLeftAed!!, MoneyMode.WHOLE))
            else -> null
        }
    }

    companion object {
        const val CHANNEL = "purchase"
        private const val NOTE_ID = 4100
    }
}
