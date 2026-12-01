package com.idm.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.idm.app.DownloadApp
import com.idm.app.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

class DownloadViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as DownloadApp).container
    val coordinator = container.coordinator

    val downloads = coordinator.downloads
    val settings = container.settings.state

    private val _pendingShare = MutableStateFlow<String?>(null)
    val pendingShare: StateFlow<String?> = _pendingShare

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun submitSharedUrl(url: String) {
        _pendingShare.value = url
    }

    fun consumeShare(): String? {
        val value = _pendingShare.value
        _pendingShare.value = null
        return value
    }

    fun add(url: String, name: String?, priority: Int) = viewModelScope.launch {
        runCatching { coordinator.enqueue(url, name, priority) }
    }

    fun pause(id: Long) = coordinator.pause(id)
    fun resume(id: Long) = coordinator.resume(id)
    fun retry(id: Long) = coordinator.retry(id)
    fun cancel(id: Long) = coordinator.cancel(id)
    fun delete(id: Long) = coordinator.delete(id)
    fun clearFinished() = coordinator.clearFinished()

    fun exportToPublic(id: Long) = viewModelScope.launch {
        coordinator.exportToPublic(id)
            .onSuccess {
                _messages.emit(getApplication<Application>().getString(R.string.exported_public))
            }
            .onFailure { error ->
                _messages.emit(
                    getApplication<Application>().getString(
                        R.string.export_failed,
                        error.message ?: error.javaClass.simpleName
                    )
                )
            }
    }

    fun setSegments(value: Int) {
        container.settings.setSegments(value)
        coordinator.settingsChanged()
    }

    fun setConcurrent(value: Int) {
        container.settings.setMaxConcurrent(value)
        coordinator.settingsChanged()
    }

    fun setWifiOnly(value: Boolean) {
        container.settings.setWifiOnly(value)
        coordinator.settingsChanged()
    }

    fun setAllowHttp(value: Boolean) {
        container.settings.setAllowHttp(value)
        coordinator.settingsChanged()
    }
}
