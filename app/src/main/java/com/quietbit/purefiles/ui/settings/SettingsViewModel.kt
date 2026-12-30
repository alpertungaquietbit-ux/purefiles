package com.quietbit.purefiles.ui.settings

import android.app.Activity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quietbit.purefiles.domain.model.AppLanguage
import com.quietbit.purefiles.domain.model.AppThemeMode
import com.quietbit.purefiles.domain.model.UserSettings
import com.quietbit.purefiles.domain.model.ViewMode
import com.quietbit.purefiles.domain.repository.BillingRepository
import com.quietbit.purefiles.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val proPrice: String = "$4.99",
    val coffeePrice: String = "$2.99",
    val message: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val billingRepository: BillingRepository
) : ViewModel() {

    private val messageFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settingsFlow,
        billingRepository.proPrice,
        billingRepository.coffeePrice,
        messageFlow
    ) { settings, proPrice, coffeePrice, msg ->
        SettingsUiState(
            settings = settings,
            proPrice = proPrice,
            coffeePrice = coffeePrice,
            message = msg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            settingsRepository.setLanguage(language)
            val locales = if (language == AppLanguage.SYSTEM) {
                LocaleListCompat.getEmptyLocaleList()
            } else {
                LocaleListCompat.forLanguageTags(language.tag)
            }
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }

    fun setDefaultGridView(useGrid: Boolean) {
        viewModelScope.launch {
            settingsRepository.setViewMode(if (useGrid) ViewMode.GRID else ViewMode.LIST)
        }
    }

    fun setShowHiddenFiles(show: Boolean) {
        viewModelScope.launch { settingsRepository.setShowHiddenFiles(show) }
    }

    fun setMidnightIcon(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setUseMidnightIcon(enabled) }
    }

    fun purchasePro(activity: Activity?) {
        viewModelScope.launch {
            billingRepository.purchasePro { activity }
                .onFailure { err -> messageFlow.value = err.message }
        }
    }

    fun purchaseCoffee(activity: Activity?) {
        viewModelScope.launch {
            billingRepository.purchaseCoffeeTip { activity }
                .onFailure { err -> messageFlow.value = err.message }
        }
    }

    fun restorePurchases() {
        viewModelScope.launch { billingRepository.refreshPurchases() }
    }

    fun consumeMessage() {
        messageFlow.value = null
    }
}
