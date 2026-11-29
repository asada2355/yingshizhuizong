package com.example.yingshizhuizong.ui.screens.settings

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.yingshizhuizong.data.BackupManager
import com.example.yingshizhuizong.data.BackupResult
import com.example.yingshizhuizong.data.RestoreResult
import com.example.yingshizhuizong.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/** 备份/恢复的临时反馈 */
sealed interface BackupUiState {
    data object Idle : BackupUiState
    data object Working : BackupUiState
    data class Exported(val result: BackupResult) : BackupUiState
    data class Restored(val result: RestoreResult) : BackupUiState
    data class Error(val message: String) : BackupUiState
}

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val settings = SettingsRepository(application)

    val reminderDays: StateFlow<Int> = settings.reminderDaysFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1)

    val openTrailerExternally: StateFlow<Boolean> = settings.openTrailerExternallyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _backupState = MutableStateFlow<BackupUiState>(BackupUiState.Idle)
    val backupState: StateFlow<BackupUiState> = _backupState.asStateFlow()

    fun setReminderDays(days: Int) {
        viewModelScope.launch { settings.setReminderDays(days) }
    }

    fun setOpenTrailerExternally(value: Boolean) {
        viewModelScope.launch { settings.setOpenTrailerExternally(value) }
    }

    /** 导出看单到缓存文件；成功后 UI 会拿到文件用于分享 */
    fun exportBackup() {
        if (_backupState.value is BackupUiState.Working) return
        viewModelScope.launch {
            _backupState.value = BackupUiState.Working
            runCatching { BackupManager.export(getApplication()) }
                .onSuccess { _backupState.value = BackupUiState.Exported(it) }
                .onFailure { _backupState.value = BackupUiState.Error(it.message ?: "导出失败") }
        }
    }

    /** 从用户选择的 JSON 导入 */
    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            _backupState.value = BackupUiState.Working
            runCatching { BackupManager.restore(getApplication(), uri) }
                .onSuccess { _backupState.value = BackupUiState.Restored(it) }
                .onFailure { _backupState.value = BackupUiState.Error(it.message ?: "导入失败") }
        }
    }

    fun clearBackupState() {
        _backupState.value = BackupUiState.Idle
    }

    /** 清理导出的临时文件（分享完成后可删） */
    fun cleanupFile(file: File) {
        runCatching { file.delete() }
    }
}