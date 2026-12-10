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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nikhil914.cashback.app.ui.InfoCard
import com.nikhil914.cashback.app.ui.Picker
import com.nikhil914.cashback.capture.Scheduler
import com.nikhil914.cashback.data.db.UserCardEntity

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
    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        smsGranted = res[Manifest.permission.READ_SMS] == true
        step = 1
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { step = 2 }
    val mapping = remember { mutableStateMapOf<Long, String?>() }
    val addMine = remember { mutableStateMapOf<String, Boolean>() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Text("Set up", style = MaterialTheme.typography.headlineMedium)
        Text("Step ${step + 1} of 5", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(16.dp))
        when (step) {
            0 -> {
                Text("Read bank SMS", style = MaterialTheme.typography.titleLarge)
                Text("The app reads past and new alerts from your banks to track spend, bills and offers. Messages never leave this phone.")
                Spacer(Modifier.height(16.dp))
                Button(onClick = { smsLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)) }) { Text("Allow SMS access") }
                TextButton(onClick = { step = 1 }) { Text("Skip, I'll enter spend by hand") }
            }
            1 -> {
                Text("Reminders", style = MaterialTheme.typography.titleLarge)
                Text("Bill due dates, statement-date balance and offers ending.")
                Spacer(Modifier.height(16.dp))
                if (Build.VERSION.SDK_INT >= 33) {
                    Button(onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Allow notifications") }
                } else {
                    Button(onClick = { step = 2 }) { Text("Next") }
                }
                TextButton(onClick = { step = 2 }) { Text("Skip") }
            }
            2 -> {
                Text("Bank app alerts", style = MaterialTheme.typography.titleLarge)
                Text("Al Hilal sends alerts only as app notifications. Allow notification access so the app can read them. Only the bank apps you pick in Settings are read; all other notifications are ignored.")
                Spacer(Modifier.height(8.dp))
                Text(
                    "Android marks this as a restricted setting for apps not installed from Play. If the switch is greyed out: open App info, tap the ⋮ menu, choose \"Allow restricted settings\", then come back.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                }) { Text("Open App info") }
                Button(onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) { Text("Open notification access") }
                TextButton(onClick = { step = 3 }) { Text("Next") }
            }
            3 -> {
                Text("Your cards", style = MaterialTheme.typography.titleLarge)
                if (smsGranted && !scanned && !scan.running) {
                    Button(onClick = { vm.fullScan { scanned = true } }) { Text("Scan inbox") }
                }
                if (scan.running) {
                    Text("Reading messages ${scan.done} of ${scan.total}")
                    LinearProgressIndicator(
                        progress = { if (scan.total > 0) scan.done.toFloat() / scan.total else 0f },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    )
                }
                if (scanned) Text("Found ${scan.found} items.")
                val detected = snap?.cards.orEmpty().map { it.entity }
                if (detected.isNotEmpty()) {
                    Text("Cards found in messages. Pick which card each one is:", modifier = Modifier.padding(top = 12.dp))
                    detected.forEach { c ->
                        val options = catalog.cards.filter { it.bank.equals(c.bank, true) }
                        val default = c.catalogCardId ?: options.singleOrNull()?.id
                        if (c.id !in mapping) mapping[c.id] = default
                        InfoCard {
                            Text(c.nickname, fontWeight = FontWeight.SemiBold)
                            Picker("Card", listOf<Pair<String?, String>>(null to "Not sure yet") + options.map { it.id to it.name }, mapping[c.id], { mapping[c.id] = it })
                        }
                    }
                }
                val linked = mapping.values.filterNotNull().toSet() + detected.mapNotNull { it.catalogCardId }
                val missing = catalog.cards.filter { it.id in MY_CARDS && it.id !in linked }
                if (missing.isNotEmpty()) {
                    Text("Also add these cards:", modifier = Modifier.padding(top = 12.dp))
                    missing.forEach { card ->
                        if (card.id !in addMine) addMine[card.id] = true
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = addMine[card.id] == true, onCheckedChange = { addMine[card.id] = it })
                            Text(card.name)
                        }
                    }
                }
                Text("Set each card's limit, statement day and due day later on its card page.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                Button(modifier = Modifier.padding(top = 16.dp), onClick = {
                    detected.forEach { c ->
                        val chosen = mapping[c.id]
                        if (chosen != null && chosen != c.catalogCardId) {
                            val name = catalog.cards.firstOrNull { it.id == chosen }?.name?.removeSuffix(" Credit Card") ?: c.nickname
                            vm.saveCard(c.copy(catalogCardId = chosen, nickname = name + (c.last4?.let { " ••$it" } ?: "")))
                        }
                    }
                    missing.filter { addMine[it.id] == true }.forEach { card ->
                        vm.saveCard(UserCardEntity(catalogCardId = card.id, bank = card.bank, nickname = card.name.removeSuffix(" Credit Card")))
                    }
                    step = 4
                }) { Text("Save cards") }
            }
            else -> {
                Text("Battery", style = MaterialTheme.typography.titleLarge)
                Text("The app does not run in the background. It wakes only when a bank SMS arrives and once a day. Exempting it from battery optimisation keeps Android from blocking the SMS receiver.")
                Spacer(Modifier.height(16.dp))
                val pm = context.getSystemService(PowerManager::class.java)
                if (pm?.isIgnoringBatteryOptimizations(context.packageName) != true) {
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")))
                    }) { Text("Allow") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 16.dp)) {
                    Button(onClick = {
                        vm.setSetting { setOnboarded(true) }
                        Scheduler.ensureDaily(context)
                        onDone()
                    }) { Text("Finish") }
                }
            }
        }
    }
}
