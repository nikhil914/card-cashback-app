package com.nikhil914.cashback.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nikhil914.cashback.data.repo.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class MainState(val loaded: Boolean = false, val onboarded: Boolean = false)

@HiltViewModel
class MainViewModel @Inject constructor(settings: SettingsRepository) : ViewModel() {
    val state: StateFlow<MainState> = settings.settings
        .map { MainState(true, it.onboarded) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, MainState())
}
