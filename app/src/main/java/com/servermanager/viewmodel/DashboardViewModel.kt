package com.servermanager.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.servermanager.ServerManagerApp
import com.servermanager.data.model.DiskFile
import com.servermanager.data.model.Server
import com.servermanager.data.model.ServerInfo
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DashboardUiState(
    val server: Server? = null,
    val serverInfo: ServerInfo? = null,
    val isLoading: Boolean = false,
    val isConnected: Boolean = false,
    val error: String? = null,
    val diskFiles: List<DiskFile> = emptyList(),
    val isDiskLoading: Boolean = false
)

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as ServerManagerApp).repository

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private var autoRefreshJob: Job? = null
    private var currentServerId: String? = null

    fun loadServer(serverId: String) {
        currentServerId = serverId
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            try {
                val server = repository.getServer(serverId)
                if (server != null) {
                    val connected = repository.isConnected(serverId)
                    _uiState.value = _uiState.value.copy(
                        server = server,
                        isConnected = connected,
                        isLoading = false
                    )
                    if (connected) {
                        startAutoRefresh(serverId)
                    }
                } else {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = "Сервер не найден"
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message
                )
            }
        }
    }

    fun connect() {
        val server = _uiState.value.server ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            val result = repository.connect(server)
            if (result.isSuccess) {
                _uiState.value = _uiState.value.copy(
                    isConnected = true,
                    isLoading = false,
                    error = null
                )
                startAutoRefresh(server.id)
            } else {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = result.exceptionOrNull()?.message
                )
            }
        }
    }

    fun disconnect() {
        val serverId = _uiState.value.server?.id ?: return
        stopAutoRefresh()
        viewModelScope.launch {
            repository.disconnect(serverId)
            _uiState.value = _uiState.value.copy(
                isConnected = false,
                serverInfo = null
            )
        }
    }

    fun refreshInfo() {
        val serverId = _uiState.value.server?.id ?: return
        viewModelScope.launch {
            loadServerInfo(serverId)
        }
    }

    fun loadDiskInfo() {
        val serverId = _uiState.value.server?.id ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isDiskLoading = true)
            val result = repository.getDiskInfo(serverId)
            if (result.isSuccess) {
                _uiState.value = _uiState.value.copy(
                    diskFiles = result.getOrDefault(emptyList()),
                    isDiskLoading = false
                )
            } else {
                _uiState.value = _uiState.value.copy(
                    isDiskLoading = false,
                    error = result.exceptionOrNull()?.message
                )
            }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    override fun onCleared() {
        super.onCleared()
        stopAutoRefresh()
    }

    // ---- Приватные методы ----

    private fun startAutoRefresh(serverId: String) {
        stopAutoRefresh()
        autoRefreshJob = viewModelScope.launch {
            while (true) {
                delay(1000) // каждую секунду
                loadServerInfo(serverId)
            }
        }
    }

    private fun stopAutoRefresh() {
        autoRefreshJob?.cancel()
        autoRefreshJob = null
    }

    private suspend fun loadServerInfo(serverId: String) {
        val result = repository.getServerInfo(serverId)
        if (result.isSuccess) {
            _uiState.value = _uiState.value.copy(
                serverInfo = result.getOrNull(),
                isLoading = false,
                error = null
            )
        } else {
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                error = result.exceptionOrNull()?.message
            )
        }
    }
}