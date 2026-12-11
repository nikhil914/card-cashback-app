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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.ui.res.stringResource
import com.nikhil914.cashback.app.BuildConfig
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.app.update.UpdateViewModel
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import com.nikhil914.cashback.app.Routes
import com.nikhil914.cashback.app.ui.NumberField
import com.nikhil914.cashback.app.ui.SwitchRow
import com.nikhil914.cashback.app.ui.TextInput
import com.nikhil914.cashback.app.ui.ThemeMode
import com.nikhil914.cashback.app.ui.label
import com.nikhil914.cashback.app.ui.design.ButtonRow
import com.nikhil914.cashback.app.ui.design.Cb
import com.nikhil914.cashback.app.ui.design.CbCard
import com.nikhil914.cashback.app.ui.design.CbType
import com.nikhil914.cashback.app.ui.design.ScreenTitle
import com.nikhil914.cashback.app.ui.design.SecondaryButton
import com.nikhil914.cashback.app.ui.design.SectionHeader
import com.nikhil914.cashback.app.ui.design.Segmented
import com.nikhil914.cashback.app.ui.design.SelectField
import com.nikhil914.cashback.app.ui.design.Space
import com.nikhil914.cashback.app.ui.design.TextLink
import com.nikhil914.cashback.engine.model.Category

@Composable
fun SettingsScreen(
    nav: NavHostController,
    vm: AppViewModel = hiltViewModel(),
    updates: UpdateViewModel = hiltViewModel(LocalActivity.current as ComponentActivity),
) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val scan by vm.scanProgress.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var message by remember { mutableStateOf<String?>(null) }
    var updateNote by remember { mutableStateOf<Int?>(null) }
    var url by remember(s.catalogUrl) { mutableStateOf(s.catalogUrl) }
    var senders by remember(s.senderAllowlist) { mutableStateOf(s.senderAllowlist.sorted().joinToString(", ")) }
    var target by remember(s.creditTargetPct) { mutableStateOf(s.creditTargetPct.toString()) }
    var showApps by remember { mutableStateOf(false) }
    var backupMode by remember { mutableStateOf<String?>(null) }
    var pendingImport by remember { mutableStateOf<ByteArray?>(null) }
    var pendingExportUri by remember { mutableStateOf<Uri?>(null) }
    val savedText = stringResource(R.string.saved)
    val backupSaved = stringResource(R.string.backup_saved)
    val backupFailed = stringResource(R.string.backup_failed)
    val rescanText = stringResource(R.string.rescan_done)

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

    val ui by vm.ui.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.screen)) {
        ScreenTitle(stringResource(R.string.settings))
        message?.let { Text(it, style = CbType.body, color = Cb.colors.action) }

        SectionHeader(stringResource(R.string.set_security))
        CbCard {
            SwitchRow(stringResource(R.string.app_lock), s.appLock, { v -> vm.setSetting { setAppLock(v) } })
        }

        SectionHeader(stringResource(R.string.set_capture))
        CbCard {
            TextInput(stringResource(R.string.sms_senders), senders, { senders = it }, singleLine = false)
            TextLink(stringResource(R.string.save_senders), {
                vm.setSetting { setSenders(senders.split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet()) }
                message = savedText
            })
            Text(stringResource(R.string.bank_apps_read, s.packageAllowlist.joinToString().ifBlank { "-" }), style = CbType.caption, color = Cb.colors.textSecondary)
            ButtonRow {
                SecondaryButton(stringResource(R.string.choose_bank_apps), { showApps = true })
                SecondaryButton(stringResource(R.string.notification_access), { context.startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) })
            }
            ButtonRow {
                SecondaryButton(
                    if (scan.running) stringResource(R.string.scanning_progress, scan.done, scan.total) else stringResource(R.string.rescan_inbox),
                    { vm.fullScan { n -> message = rescanText.format(n) } },
                    enabled = !scan.running,
                )
            }
        }

        SectionHeader(stringResource(R.string.ai_section))
        CbCard {
            val aiStatus by vm.nano.status.collectAsStateWithLifecycle()
            AiStatusLine(aiStatus, ui.onDeviceAi)
            SwitchRow(stringResource(R.string.ai_on_device), ui.onDeviceAi, { v -> vm.setUi { setOnDeviceAi(v) } }, caption = stringResource(R.string.ai_on_device_caption))
            SwitchRow(stringResource(R.string.ai_cloud), ui.cloudAi, { v -> vm.setUi { setCloudAi(v) } }, caption = stringResource(R.string.ai_cloud_caption))
            if (ui.cloudAi) {
                var key by remember(ui.cloudApiKey) { mutableStateOf(ui.cloudApiKey) }
                TextInput(stringResource(R.string.ai_cloud_key), key, { key = it })
                TextLink(stringResource(R.string.ai_save_key), { vm.setUi { setCloudApiKey(key) }; message = savedText })
                TextLink(stringResource(R.string.ai_cloud_get_key), {
                    context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://aistudio.google.com/apikey")))
                })
            }
            SwitchRow(stringResource(R.string.ai_missed_nudge), ui.missedNudge, { v -> vm.setUi { setMissedNudge(v) } })
            val doneText = stringResource(R.string.ai_done)
            TextLink(stringResource(R.string.ai_run_now), { vm.runSmartNow { message = doneText } })
        }

        SectionHeader(stringResource(R.string.set_alerts))
        CbCard {
            SwitchRow(stringResource(R.string.alert_post_purchase), ui.postPurchaseNote, { v -> vm.setUi { setPostPurchaseNote(v) } }, caption = stringResource(R.string.alert_post_purchase_caption))
            SwitchRow(stringResource(R.string.alert_bills), s.alertBills, { v -> vm.setSetting { setAlert("bills", v) } })
            SwitchRow(stringResource(R.string.alert_statement), s.alertStatementDate, { v -> vm.setSetting { setAlert("statement", v) } })
            SwitchRow(stringResource(R.string.alert_min), s.alertMinSpend, { v -> vm.setSetting { setAlert("min", v) } })
            SwitchRow(stringResource(R.string.alert_cap), s.alertCapReached, { v -> vm.setSetting { setAlert("cap", v) } })
            SwitchRow(stringResource(R.string.alert_offers), s.alertOffers, { v -> vm.setSetting { setAlert("offers", v) } })
            SwitchRow(stringResource(R.string.alert_rules), s.alertRulesChanged, { v -> vm.setSetting { setAlert("rules", v) } })
            SwitchRow(stringResource(R.string.alert_fee), s.alertAnnualFee, { v -> vm.setSetting { setAlert("fee", v) } })
            NumberField(stringResource(R.string.credit_target), target, { target = it.take(3) })
            TextLink(stringResource(R.string.save_target), { target.toIntOrNull()?.let { v -> vm.setSetting { setCreditTarget(v) }; message = savedText } })
        }

        SectionHeader(stringResource(R.string.set_data))
        CbCard {
            Text(stringResource(R.string.backup_hint), style = CbType.caption, color = Cb.colors.textSecondary)
            ButtonRow {
                SecondaryButton(stringResource(R.string.export), { exportBackup.launch("cashback-backup.cbk") })
                SecondaryButton(stringResource(R.string.restore), { importBackup.launch(arrayOf("*/*")) })
            }
        }

        SectionHeader(stringResource(R.string.set_catalog))
        CbCard {
            TextInput(stringResource(R.string.catalog_url), url, { url = it })
            ButtonRow {
                SecondaryButton(stringResource(R.string.check_now), { vm.setSetting { setCatalogUrl(url) }; vm.checkCatalog { message = it } })
                SecondaryButton(stringResource(R.string.import_file), { importCatalog.launch(arrayOf("application/json", "*/*")) })
            }
        }

        SectionHeader(stringResource(R.string.set_appearance))
        CbCard {
            Text(stringResource(R.string.theme), style = CbType.label, color = Cb.colors.textSecondary)
            Segmented(
                listOf(ThemeMode.DARK to stringResource(R.string.theme_dark), ThemeMode.LIGHT to stringResource(R.string.theme_light), ThemeMode.SYSTEM to stringResource(R.string.theme_system)),
                ui.theme,
                { m -> vm.setUi { setTheme(m) } },
            )
            SwitchRow(stringResource(R.string.reduce_motion), ui.reduceMotion, { v -> vm.setUi { setReduceMotion(v) } })
            Text(stringResource(R.string.pay_with_tiles), style = CbType.label, color = Cb.colors.textSecondary, modifier = Modifier.padding(top = Space.s))
            ui.payWith.forEachIndexed { i, cat ->
                SelectField(stringResource(R.string.tile_n, i + 1), Category.entries.map { it to it.label() }, cat, { c ->
                    val list = ui.payWith.toMutableList()
                    val other = list.indexOf(c)
                    if (other >= 0) list[other] = cat
                    list[i] = c
                    vm.setUi { setPayWith(list) }
                })
            }
        }

        SectionHeader(stringResource(R.string.set_updates))
        CbCard {
            Text(stringResource(R.string.app_version, updates.currentVersion), style = CbType.body, color = Cb.colors.textPrimary)
            updateNote?.let { Text(stringResource(it), style = CbType.caption, color = Cb.colors.textSecondary) }
            ButtonRow {
                SecondaryButton(stringResource(R.string.check_updates), { updateNote = null; updates.checkNow { res -> updateNote = res } })
            }
        }

        SectionHeader(stringResource(R.string.set_debug))
        Column(verticalArrangement = Arrangement.spacedBy(Space.s), modifier = Modifier.padding(bottom = Space.xl)) {
            LinkRow(Icons.Filled.History, stringResource(R.string.wake_log)) { nav.navigate(Routes.WAKES) }
            LinkRow(Icons.Filled.Refresh, stringResource(R.string.run_setup_again)) { nav.navigate(Routes.ONBOARDING) }
            LinkRow(Icons.Filled.Info, stringResource(R.string.app_info)) {
                context.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
            }
            if (BuildConfig.DEBUG) LinkRow(Icons.Filled.Palette, stringResource(R.string.design_gallery)) { nav.navigate(Routes.GALLERY) }
        }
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
            containerColor = Cb.colors.surface1,
            onDismissRequest = { showApps = false },
            title = { Text(stringResource(R.string.bank_apps)) },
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
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { showApps = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    backupMode?.let { mode ->
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            containerColor = Cb.colors.surface1,
            onDismissRequest = { backupMode = null },
            title = { Text(stringResource(if (mode == "export") R.string.backup_passphrase else R.string.restore_passphrase)) },
            text = {
                OutlinedTextField(pass, { pass = it }, label = { Text(stringResource(R.string.passphrase)) }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
            },
            confirmButton = {
                TextButton(enabled = pass.length >= 8, onClick = {
                    val chars = pass.toCharArray()
                    if (mode == "export") {
                        val uri = pendingExportUri
                        vm.exportBackup(chars) { bytes ->
                            if (bytes != null && uri != null) {
                                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                                message = backupSaved
                            } else {
                                message = backupFailed
                            }
                        }
                    } else {
                        pendingImport?.let { data -> vm.importBackup(data, chars) { message = it } }
                    }
                    backupMode = null
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { backupMode = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
