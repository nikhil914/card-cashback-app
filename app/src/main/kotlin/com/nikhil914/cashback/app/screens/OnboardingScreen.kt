package com.nikhil914.cashback.app.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.app.ui.AmountField
import com.nikhil914.cashback.app.ui.NumberField
import com.nikhil914.cashback.app.ui.design.ButtonRow
import com.nikhil914.cashback.app.ui.design.Cb
import com.nikhil914.cashback.app.ui.design.CbCard
import com.nikhil914.cashback.app.ui.design.CbType
import com.nikhil914.cashback.app.ui.design.CardChip
import com.nikhil914.cashback.app.ui.design.ChipSize
import com.nikhil914.cashback.app.ui.design.PrimaryButton
import com.nikhil914.cashback.app.ui.design.SecondaryButton
import com.nikhil914.cashback.app.ui.design.SelectField
import com.nikhil914.cashback.app.ui.design.Shapes
import com.nikhil914.cashback.app.ui.design.Space
import com.nikhil914.cashback.app.ui.design.TextLink
import com.nikhil914.cashback.app.ui.design.chip
import com.nikhil914.cashback.app.ui.design.presetColour
import com.nikhil914.cashback.capture.Scheduler
import com.nikhil914.cashback.data.db.UserCardEntity
import com.nikhil914.cashback.engine.Money
import com.nikhil914.cashback.parser.Amounts

/** The user's own cards, pre-selected during onboarding. */
val MY_CARDS = listOf(
    "fab-cashback-credit-card",
    "adcb-365-cashback-credit-card",
    "adcb-traveller-credit-card",
    "enbd-duo-credit-card",
    "enbd-noon-one-credit-card",
    "al-hilal-cashback-credit-card",
    "rakbank-air-arabia-platinum-credit-card",
)

private const val STEPS = 5

/** Limit, statement day and due day typed for one card during setup. */
private data class CardFields(val limit: String = "", val statement: String = "", val due: String = "")

@SuppressLint("BatteryLife")
@Composable
fun OnboardingScreen(onDone: () -> Unit, vm: AppViewModel = hiltViewModel()) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableStateOf(0) }
    val scan by vm.scanProgress.collectAsStateWithLifecycle()
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    var scanned by rememberSaveable { mutableStateOf(false) }
    var smsGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED)
    }
    var notifGranted by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        smsGranted = res[Manifest.permission.READ_SMS] == true
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifGranted = it }
    val mapping = remember { mutableStateMapOf<Long, String?>() }
    val fields = remember { mutableStateMapOf<Long, CardFields>() }
    val addMine = remember { mutableStateMapOf<String, Boolean>() }
    val finish = {
        vm.setSetting { setOnboarded(true) }
        Scheduler.ensureDaily(context)
        onDone()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.xl, vertical = Space.l)) {
        StepIndicator(step)
        Spacer(Modifier.height(Space.xl))
        when (step) {
            0 -> {
                Text(stringResource(R.string.ob_welcome_title), style = CbType.headline, color = Cb.colors.textPrimary)
                Spacer(Modifier.height(Space.s))
                Text(stringResource(R.string.ob_welcome_body), style = CbType.body, color = Cb.colors.textSecondary)
            }
            1 -> {
                Text(stringResource(R.string.ob_permissions_title), style = CbType.headline, color = Cb.colors.textPrimary)
                Spacer(Modifier.height(Space.m))
                PermissionCard(stringResource(R.string.ob_sms_title), stringResource(R.string.ob_sms_body), smsGranted) {
                    smsLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
                }
                Spacer(Modifier.height(Space.betweenCards))
                PermissionCard(stringResource(R.string.ob_notif_title), stringResource(R.string.ob_notif_body), notifGranted) {
                    if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
                Spacer(Modifier.height(Space.betweenCards))
                CbCard {
                    Text(stringResource(R.string.ob_listener_title), style = CbType.bodyStrong, color = Cb.colors.textPrimary)
                    Text(stringResource(R.string.ob_listener_body), style = CbType.body, color = Cb.colors.textSecondary, modifier = Modifier.padding(top = 4.dp))
                    Text(stringResource(R.string.ob_restricted), style = CbType.caption, color = Cb.colors.unlock, modifier = Modifier.padding(top = Space.s))
                    ButtonRow {
                        SecondaryButton(stringResource(R.string.app_info), {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                        })
                        PrimaryButton(stringResource(R.string.allow), { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) })
                    }
                }
            }
            2 -> {
                Text(stringResource(R.string.ob_scan_title), style = CbType.headline, color = Cb.colors.textPrimary)
                Spacer(Modifier.height(Space.s))
                Text(stringResource(R.string.ob_scan_body), style = CbType.body, color = Cb.colors.textSecondary)
                Spacer(Modifier.height(Space.l))
                CbCard {
                    when {
                        !smsGranted -> Text(stringResource(R.string.ob_scan_no_sms), style = CbType.body, color = Cb.colors.textSecondary)
                        scan.running || scanned -> {
                            Text(stringResource(R.string.ob_scan_progress, scan.done, scan.total), style = CbType.bodyStrong, color = Cb.colors.textPrimary)
                            com.nikhil914.cashback.app.ui.design.StackedBar(
                                listOf(Cb.colors.action to java.math.BigDecimal(scan.done), Cb.colors.surface3 to java.math.BigDecimal((scan.total - scan.done).coerceAtLeast(0))),
                                Modifier.padding(vertical = Space.s),
                            )
                            Text(stringResource(R.string.ob_scan_found, scan.found), style = CbType.title, color = Cb.colors.earned)
                        }
                        else -> PrimaryButton(stringResource(R.string.scan_inbox), { vm.fullScan { scanned = true } })
                    }
                }
            }
            3 -> {
                Text(stringResource(R.string.ob_cards_title), style = CbType.headline, color = Cb.colors.textPrimary)
                Text(stringResource(R.string.ob_cards_body), style = CbType.body, color = Cb.colors.textSecondary, modifier = Modifier.padding(top = Space.s, bottom = Space.m))
                val detected = snap?.cards.orEmpty().map { it.entity }
                detected.forEach { c ->
                    val options = catalog.cards.filter { it.bank.equals(c.bank, true) }
                    if (c.id !in mapping) mapping[c.id] = c.catalogCardId ?: options.singleOrNull()?.id
                    if (c.id !in fields) {
                        fields[c.id] = CardFields(
                            c.creditLimitFils?.let { Money.fromFils(it).toPlainString() }.orEmpty(),
                            c.statementDay?.toString().orEmpty(),
                            c.dueDay?.toString().orEmpty(),
                        )
                    }
                    CbCard(Modifier.padding(bottom = Space.betweenCards)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CardChip(c.copy(catalogCardId = mapping[c.id]).chip(), ChipSize.MEDIUM)
                            Spacer(Modifier.width(Space.m))
                            Text(c.nickname, style = CbType.bodyStrong, color = Cb.colors.textPrimary)
                        }
                        SelectField(
                            stringResource(R.string.which_card_is_this),
                            listOf<Pair<String?, String>>(null to stringResource(R.string.not_sure_yet)) + options.map { it.id to it.name },
                            mapping[c.id],
                            { mapping[c.id] = it },
                        )
                        val f = fields[c.id] ?: CardFields()
                        AmountField(stringResource(R.string.credit_limit), f.limit, { fields[c.id] = f.copy(limit = it) })
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                            NumberField(stringResource(R.string.statement_day), f.statement, { fields[c.id] = f.copy(statement = it.take(2)) }, Modifier.weight(1f))
                            NumberField(stringResource(R.string.due_day), f.due, { fields[c.id] = f.copy(due = it.take(2)) }, Modifier.weight(1f))
                        }
                    }
                }
                val linked = mapping.values.filterNotNull().toSet() + detected.mapNotNull { it.catalogCardId }
                val missing = catalog.cards.filter { it.id in MY_CARDS && it.id !in linked }
                if (missing.isNotEmpty()) {
                    Text(stringResource(R.string.also_add), style = CbType.label, color = Cb.colors.textSecondary, modifier = Modifier.padding(vertical = Space.s))
                    missing.forEach { card ->
                        if (card.id !in addMine) addMine[card.id] = true
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(
                                checked = addMine[card.id] == true,
                                onCheckedChange = { addMine[card.id] = it },
                                colors = CheckboxDefaults.colors(checkedColor = Cb.colors.action, checkmarkColor = Cb.colors.onAction),
                            )
                            CardChip(UserCardEntity(catalogCardId = card.id, bank = card.bank, nickname = card.name).chip(), ChipSize.SMALL)
                            Spacer(Modifier.width(Space.s))
                            Text(card.name, style = CbType.body, color = Cb.colors.textPrimary)
                        }
                    }
                }
                ButtonRow {
                    PrimaryButton(stringResource(R.string.save_cards), {
                        detected.forEach { c ->
                            val chosen = mapping[c.id]
                            val f = fields[c.id] ?: CardFields()
                            val name = if (chosen != null && chosen != c.catalogCardId) {
                                (catalog.cards.firstOrNull { it.id == chosen }?.name?.removeSuffix(" Credit Card") ?: c.nickname) + (c.last4?.let { " ••$it" } ?: "")
                            } else {
                                c.nickname
                            }
                            vm.saveCard(
                                c.copy(
                                    catalogCardId = chosen ?: c.catalogCardId,
                                    nickname = name,
                                    colour = if (c.colour != 0) c.colour else presetColour(chosen ?: c.catalogCardId, c.id),
                                    creditLimitFils = Amounts.parse(f.limit)?.let(Money::toFils) ?: c.creditLimitFils,
                                    statementDay = f.statement.toIntOrNull()?.coerceIn(1, 31) ?: c.statementDay,
                                    dueDay = f.due.toIntOrNull()?.coerceIn(1, 31) ?: c.dueDay,
                                ),
                            )
                        }
                        missing.filter { addMine[it.id] == true }.forEach { card ->
                            vm.saveCard(
                                UserCardEntity(
                                    catalogCardId = card.id, bank = card.bank, nickname = card.name.removeSuffix(" Credit Card"),
                                    colour = presetColour(card.id, 0),
                                ),
                            )
                        }
                        step = 4
                    })
                }
            }
            else -> {
                Text(stringResource(R.string.ob_battery_title), style = CbType.headline, color = Cb.colors.textPrimary)
                Spacer(Modifier.height(Space.s))
                Text(stringResource(R.string.ob_battery_body), style = CbType.body, color = Cb.colors.textSecondary)
                Spacer(Modifier.height(Space.l))
                val pm = context.getSystemService(PowerManager::class.java)
                val exempt = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
                PermissionCard(stringResource(R.string.ob_battery_card), stringResource(R.string.ob_battery_card_body), exempt) {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")))
                }
            }
        }
        Spacer(Modifier.height(Space.xl))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (step > 0) TextLink(stringResource(R.string.back), { step-- })
            Spacer(Modifier.weight(1f))
            if (step < STEPS - 1) {
                TextLink(stringResource(R.string.skip), { step++ }, color = Cb.colors.textSecondary)
                if (step != 3) PrimaryButton(stringResource(R.string.next), { step++ })
            } else {
                PrimaryButton(stringResource(R.string.finish), { finish() })
            }
        }
        if (step < STEPS - 1) {
            TextLink(stringResource(R.string.finish_later), { finish() }, color = Cb.colors.textSecondary)
        }
    }
}

@Composable
private fun StepIndicator(step: Int) {
    val desc = stringResource(R.string.step_of, step + 1, STEPS)
    Row(Modifier.fillMaxWidth().semantics { contentDescription = desc }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(STEPS) { i ->
            Box(
                Modifier.weight(1f).height(4.dp).clip(Shapes.pill)
                    .background(if (i <= step) Cb.colors.action else Cb.colors.surface3),
            )
        }
    }
    Text(desc, style = CbType.caption, color = Cb.colors.textSecondary, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun PermissionCard(title: String, body: String, granted: Boolean, onAllow: () -> Unit) {
    CbCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = CbType.bodyStrong, color = Cb.colors.textPrimary, modifier = Modifier.weight(1f))
            if (granted) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Cb.colors.earned)
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.allowed), style = CbType.label, color = Cb.colors.earned)
            }
        }
        Text(body, style = CbType.body, color = Cb.colors.textSecondary, modifier = Modifier.padding(top = 4.dp))
        if (!granted) ButtonRow { PrimaryButton(stringResource(R.string.allow), onAllow) }
    }
}
