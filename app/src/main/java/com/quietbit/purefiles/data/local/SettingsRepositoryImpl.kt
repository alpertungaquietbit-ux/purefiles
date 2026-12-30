package com.quietbit.purefiles.data.local

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.quietbit.purefiles.domain.model.AppLanguage
import com.quietbit.purefiles.domain.model.AppThemeMode
import com.quietbit.purefiles.domain.model.FileSortField
import com.quietbit.purefiles.domain.model.SortOrder
import com.quietbit.purefiles.domain.model.UserSettings
import com.quietbit.purefiles.domain.model.ViewMode
import com.quietbit.purefiles.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.pureFilesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "purefiles_preferences"
)

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : SettingsRepository {

    private object Keys {
        val VIEW_MODE = stringPreferencesKey("view_mode")
        val SORT_FIELD = stringPreferencesKey("sort_field")
        val SORT_ORDER = stringPreferencesKey("sort_order")
        val SHOW_HIDDEN = booleanPreferencesKey("show_hidden")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val MIDNIGHT_ICON = booleanPreferencesKey("midnight_icon")
        val PRO_UNLOCKED = booleanPreferencesKey("pro_unlocked")
    }

    override val settingsFlow: Flow<UserSettings> = context.pureFilesDataStore.data.map { prefs ->
        UserSettings(
            viewMode = prefs[Keys.VIEW_MODE]?.let {
                runCatching { ViewMode.valueOf(it) }.getOrNull()
            } ?: ViewMode.LIST,
            sortField = prefs[Keys.SORT_FIELD]?.let {
                runCatching { FileSortField.valueOf(it) }.getOrNull()
            } ?: FileSortField.NAME,
            sortOrder = prefs[Keys.SORT_ORDER]?.let {
                runCatching { SortOrder.valueOf(it) }.getOrNull()
            } ?: SortOrder.ASCENDING,
            showHiddenFiles = prefs[Keys.SHOW_HIDDEN] ?: false,
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { AppThemeMode.valueOf(it) }.getOrNull()
            } ?: AppThemeMode.SYSTEM,
            language = prefs[Keys.LANGUAGE]?.let {
                runCatching { AppLanguage.valueOf(it) }.getOrNull()
            } ?: AppLanguage.SYSTEM,
            useMidnightIcon = prefs[Keys.MIDNIGHT_ICON] ?: false,
            isProUnlocked = prefs[Keys.PRO_UNLOCKED] ?: false
        )
    }

    override suspend fun setViewMode(mode: ViewMode) {
        context.pureFilesDataStore.edit { it[Keys.VIEW_MODE] = mode.name }
    }

    override suspend fun setSort(field: FileSortField, order: SortOrder) {
        context.pureFilesDataStore.edit {
            it[Keys.SORT_FIELD] = field.name
            it[Keys.SORT_ORDER] = order.name
        }
    }

    override suspend fun setShowHiddenFiles(show: Boolean) {
        context.pureFilesDataStore.edit { it[Keys.SHOW_HIDDEN] = show }
    }

    override suspend fun setThemeMode(mode: AppThemeMode) {
        context.pureFilesDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    override suspend fun setLanguage(language: AppLanguage) {
        context.pureFilesDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    override suspend fun setUseMidnightIcon(enabled: Boolean) {
        context.pureFilesDataStore.edit { it[Keys.MIDNIGHT_ICON] = enabled }
        runCatching { applyLauncherIconAlias(enabled) }
    }

    override suspend fun setProUnlocked(unlocked: Boolean) {
        context.pureFilesDataStore.edit { it[Keys.PRO_UNLOCKED] = unlocked }
    }

    private fun applyLauncherIconAlias(useMidnight: Boolean) {
        val pm = context.packageManager
        val pkg = context.packageName
        val defaultAlias = ComponentName(pkg, "$pkg.DefaultLauncherAlias")
        val midnightAlias = ComponentName(pkg, "$pkg.MidnightLauncherAlias")

        pm.setComponentEnabledSetting(
            midnightAlias,
            if (useMidnight) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )
        pm.setComponentEnabledSetting(
            defaultAlias,
            if (useMidnight) PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            else PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )
    }
}
