package com.nikhil914.cashback.app.screens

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.nikhil914.cashback.app.R
import com.nikhil914.cashback.app.ai.AiStatus
import com.nikhil914.cashback.app.ai.Answer
import com.nikhil914.cashback.app.ui.TextInput
import com.nikhil914.cashback.app.ui.design.ButtonRow
import com.nikhil914.cashback.app.ui.design.Cb
import com.nikhil914.cashback.app.ui.design.CbCard
import com.nikhil914.cashback.app.ui.design.CbFilterChip
import com.nikhil914.cashback.app.ui.design.CbType
import com.nikhil914.cashback.app.ui.design.Meaning
import com.nikhil914.cashback.app.ui.design.MoneyMode
import com.nikhil914.cashback.app.ui.design.MoneyText
import com.nikhil914.cashback.app.ui.design.PrimaryButton
import com.nikhil914.cashback.app.ui.design.ScreenTitle
import com.nikhil914.cashback.app.ui.design.SectionHeader
import com.nikhil914.cashback.app.ui.design.Space
import kotlinx.coroutines.launch

@Composable
fun AiStatusLine(status: AiStatus, enabled: Boolean) {
    val text = when {
        !enabled -> R.string.ai_status_off
        status == AiStatus.AVAILABLE -> R.string.ai_status_ready
        status == AiStatus.DOWNLOADING || status == AiStatus.DOWNLOADABLE -> R.string.ai_status_downloading
        else -> R.string.ai_status_missing
    }
    Text(stringResource(text), style = CbType.caption, color = Cb.colors.textSecondary)
}

@Composable
fun AskScreen(nav: NavHostController, vm: AppViewModel = hiltViewModel()) {
    var question by rememberSaveable { mutableStateOf("") }
    var answer by remember { mutableStateOf<Answer?>(null) }
    var busy by remember { mutableStateOf(false) }
    val status by vm.nano.status.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val ask: (String) -> Unit = { q ->
        question = q
        busy = true
        scope.launch {
            answer = runCatching { vm.ask(q) }.getOrNull()
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.screen)) {
        ScreenTitle(stringResource(R.string.ask_title))
        AiStatusLine(status, ui.onDeviceAi)
        Spacer(Modifier.height(Space.s))
        TextInput(stringResource(R.string.ask_hint), question, { question = it })
        ButtonRow {
            PrimaryButton(stringResource(if (busy) R.string.working else R.string.ask_button), { ask(question) }, enabled = !busy && question.isNotBlank())
        }
        if (answer == null) {
            SectionHeader(stringResource(R.string.ask_examples_title))
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                listOf(R.string.ask_example_1, R.string.ask_example_2, R.string.ask_example_3).forEach { id ->
                    val t = stringResource(id)
                    CbFilterChip(false, t, { ask(t) })
                }
            }
        }
        answer?.let { a ->
            Spacer(Modifier.height(Space.betweenCards))
            CbCard {
                Text(a.text, style = CbType.body, color = Cb.colors.textPrimary)
            }
            if (a.ranked.size > 1) {
                SectionHeader(stringResource(R.string.ask_ranked))
                CbCard {
                    a.ranked.forEach { r ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(r.cardName, style = CbType.bodyStrong, color = Cb.colors.textPrimary)
                                Text(r.reason, style = CbType.caption, color = Cb.colors.textSecondary)
                            }
                            MoneyText(r.deltaAed, style = CbType.bodyStrong, mode = MoneyMode.FILS, meaning = Meaning.EARNED)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(Space.xl))
    }
}
