package com.nikhil914.cashback.app.update

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.app.ui.design.Cb
import com.nikhil914.cashback.app.ui.design.CbType
import com.nikhil914.cashback.app.ui.design.Space
import com.nikhil914.cashback.data.repo.AppUpdate
import com.nikhil914.cashback.data.repo.AppUpdates
import com.nikhil914.cashback.data.repo.UpdateCheck
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class UpdateUi(
    val shown: AppUpdate? = null,
    /** Download progress in percent while downloading. */
    val progress: Int? = null,
    val error: Int? = null,
)

@HiltViewModel
class UpdateViewModel @Inject constructor(private val updates: AppUpdates) : ViewModel() {
    private val _ui = MutableStateFlow(UpdateUi())
    val ui: StateFlow<UpdateUi> = _ui.asStateFlow()
    val currentVersion: String get() = updates.currentVersion

    /** Throttled check when the app opens; shows the prompt only for a version not skipped. */
    fun checkOnOpen() = viewModelScope.launch {
        val r = updates.check()
        if (r is UpdateCheck.Available && _ui.value.shown == null) _ui.value = UpdateUi(shown = r.update)
    }

    /** Check now, from Settings or the notification. [onResult] gets a message when there is nothing to show. */
    fun checkNow(onResult: (Int?) -> Unit = {}) = viewModelScope.launch {
        when (val r = updates.check(force = true)) {
            is UpdateCheck.Available -> { _ui.value = UpdateUi(shown = r.update); onResult(null) }
            is UpdateCheck.Failed -> onResult(R.string.update_check_failed)
            else -> onResult(R.string.up_to_date)
        }
    }

    fun later() { _ui.value = UpdateUi() }

    fun skip() = viewModelScope.launch {
        _ui.value.shown?.let { updates.skip(it) }
        _ui.value = UpdateUi()
    }

    fun install(context: Context) {
        val update = _ui.value.shown ?: return
        if (_ui.value.progress != null) return
        if (!updates.canInstall()) {
            _ui.value = _ui.value.copy(error = R.string.update_allow_installs)
            context.startActivity(updates.allowInstallsIntent())
            return
        }
        _ui.value = _ui.value.copy(progress = 0, error = null)
        viewModelScope.launch {
            val apk = updates.download(update) { p -> _ui.value = _ui.value.copy(progress = p) }
            if (apk == null) {
                _ui.value = _ui.value.copy(progress = null, error = R.string.update_failed)
            } else {
                _ui.value = _ui.value.copy(progress = null)
                runCatching { context.startActivity(updates.installIntent(apk)) }
                    .onFailure { _ui.value = _ui.value.copy(error = R.string.update_failed) }
            }
        }
    }
}

@Composable
fun UpdatePrompt(vm: UpdateViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val update = ui.shown ?: return
    val context = LocalContext.current
    AlertDialog(
        containerColor = Cb.colors.surface1,
        onDismissRequest = { if (ui.progress == null) vm.later() },
        title = { Text(stringResource(R.string.update_title)) },
        text = {
            Column {
                Text(stringResource(R.string.update_body, update.version, vm.currentVersion), style = CbType.body, color = Cb.colors.textPrimary)
                if (update.notes.isNotBlank()) {
                    Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()).padding(top = Space.s)) {
                        Text(update.notes.replace("#", "").trim(), style = CbType.caption, color = Cb.colors.textSecondary)
                    }
                }
                ui.progress?.let { p ->
                    Text(stringResource(R.string.update_downloading, p), style = CbType.caption, color = Cb.colors.textSecondary, modifier = Modifier.padding(top = Space.s))
                    LinearProgressIndicator(progress = { p / 100f }, modifier = Modifier.padding(top = Space.xs))
                }
                ui.error?.let { Text(stringResource(it), style = CbType.caption, color = Cb.colors.risk, modifier = Modifier.padding(top = Space.s)) }
            }
        },
        confirmButton = {
            TextButton(enabled = ui.progress == null, onClick = { vm.install(context) }) { Text(stringResource(R.string.update_now)) }
        },
        dismissButton = {
            if (ui.progress == null) {
                Column {
                    TextButton(onClick = { vm.later() }) { Text(stringResource(R.string.update_later)) }
                    TextButton(onClick = { vm.skip() }) { Text(stringResource(R.string.update_skip)) }
                }
            }
        },
    )
}
