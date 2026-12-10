package com.nikhil914.cashback.app.screens

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.nikhil914.cashback.app.Routes
import com.nikhil914.cashback.app.ui.NumberField
import com.nikhil914.cashback.app.ui.SectionTitle
import com.nikhil914.cashback.app.ui.SwitchRow
import com.nikhil914.cashback.app.ui.TextInput

@Composable
fun SettingsScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val scan by vm.scanProgress.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var message by remember { mutableStateOf<String?>(null) }
    var url by remember(s.catalogUrl) { mutableStateOf(s.catalogUrl) }
    var senders by remember(s.senderAllowlist) { mutableStateOf(s.senderAllowlist.sorted().joinToString(", ")) }
    var target by remember(s.creditTargetPct) { mutableStateOf(s.creditTargetPct.toString()) }
    var showApps by remember { mutableStateOf(false) }
    var backupMode by remember { mutableStateOf<String?>(null) }
    var pendingImport by remember { mutableStateOf<ByteArray?>(null) }
    var pendingExportUri by remember { mutableStateOf<Uri?>(null) }

    val importCatalog = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        if (text != null) vm.importCatalog(text) { message = it }
    }
    val exportBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) { pendingExportUri = uri; backupMode = "export" }
    }
    val importBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        pendingImport = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        if (pendingImport != null) backupMode = "import"
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)
        message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

        SectionTitle("Security")
        SwitchRow("App lock (fingerprint, face or screen lock)", s.appLock) { v -> vm.setSetting { setAppLock(v) } }

        SectionTitle("Card catalog")
        TextInput("Catalog URL (optional)", url, { url = it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.setSetting { setCatalogUrl(url) }; vm.checkCatalog { message = it } }) { Text("Check now") }
            OutlinedButton(onClick = { importCatalog.launch(arrayOf("application/json", "*/*")) }) { Text("Import file") }
        }

        SectionTitle("Capture")
        TextInput("Bank SMS senders (comma separated)", senders, { senders = it }, singleLine = false)
        TextButton(onClick = {
            vm.setSetting { setSenders(senders.split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet()) }
            message = "Senders saved"
        }) { Text("Save senders") }
        Text("Bank apps read for alerts: ${s.packageAllowlist.joinToString().ifBlank { "none" }}", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { showApps = true }) { Text("Choose bank apps") }
            OutlinedButton(onClick = { context.startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) { Text("Notification access") }
        }
        OutlinedButton(enabled = !scan.running, onClick = { vm.fullScan { n -> message = "Rescan done: $n new items" } }) {
            Text(if (scan.running) "Scanning ${scan.done}/${scan.total}" else "Rescan inbox")
        }

        SectionTitle("Credit score")
        NumberField("Target balance on statement date (% of limit)", target, { target = it.take(3) })
        TextButton(onClick = { target.toIntOrNull()?.let { v -> vm.setSetting { setCreditTarget(v) } } }) { Text("Save target") }

        SectionTitle("Alerts")
        SwitchRow("Bill due (5 days and 1 day before)", s.alertBills) { v -> vm.setSetting { setAlert("bills", v) } }
        SwitchRow("Statement date (3 days before)", s.alertStatementDate) { v -> vm.setSetting { setAlert("statement", v) } }
        SwitchRow("Below minimum spend near month end", s.alertMinSpend) { v -> vm.setSetting { setAlert("min", v) } }
        SwitchRow("Cap reached", s.alertCapReached) { v -> vm.setSetting { setAlert("cap", v) } }
        SwitchRow("Offer ending", s.alertOffers) { v -> vm.setSetting { setAlert("offers", v) } }
        SwitchRow("Card rules changed", s.alertRulesChanged) { v -> vm.setSetting { setAlert("rules", v) } }
        SwitchRow("Annual fee due", s.alertAnnualFee) { v -> vm.setSetting { setAlert("fee", v) } }

        SectionTitle("Backup")
        Text("Encrypted with a passphrase you choose. Keep the passphrase; it cannot be recovered.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { exportBackup.launch("cashback-backup.cbk") }) { Text("Export") }
            OutlinedButton(onClick = { importBackup.launch(arrayOf("*/*")) }) { Text("Restore") }
        }

        SectionTitle("Debug")
        TextButton(onClick = { nav.navigate(Routes.WAKES) }) { Text("Wake-up log") }
        TextButton(onClick = {
            context.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
        }) { Text("App info") }
    }

    if (showApps) {
        val pm = context.packageManager
        val apps = remember {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_ALL)
                .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                .distinctBy { it.first }
                .sortedBy { it.second.lowercase() }
        }
        var chosen by remember { mutableStateOf(s.packageAllowlist) }
        AlertDialog(
            onDismissRequest = { showApps = false },
            title = { Text("Bank apps") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    apps.forEach { (pkg, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = pkg in chosen, onCheckedChange = { on -> chosen = if (on) chosen + pkg else chosen - pkg })
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val v = chosen
                    vm.setSetting { setPackages(v) }
                    showApps = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showApps = false }) { Text("Cancel") } },
        )
    }

    backupMode?.let { mode ->
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { backupMode = null },
            title = { Text(if (mode == "export") "Backup passphrase" else "Passphrase for this backup") },
            text = {
                OutlinedTextField(pass, { pass = it }, label = { Text("Passphrase") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
            },
            confirmButton = {
                TextButton(enabled = pass.length >= 8, onClick = {
                    val chars = pass.toCharArray()
                    if (mode == "export") {
                        val uri = pendingExportUri
                        vm.exportBackup(chars) { bytes ->
                            if (bytes != null && uri != null) {
                                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                                message = "Backup saved"
                            } else {
                                message = "Backup failed"
                            }
                        }
                    } else {
                        pendingImport?.let { data -> vm.importBackup(data, chars) { message = it } }
                    }
                    backupMode = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { backupMode = null }) { Text("Cancel") } },
        )
    }
}
