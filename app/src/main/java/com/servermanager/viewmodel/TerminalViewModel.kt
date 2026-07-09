package com.servermanager.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.servermanager.ServerManagerApp
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TerminalUiState(
    val output: String = "",
    val isConnected: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null
)

class TerminalViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as ServerManagerApp).repository
    private var outputCollector: Job? = null

    private val _uiState = MutableStateFlow(TerminalUiState())
    val uiState: StateFlow<TerminalUiState> = _uiState.asStateFlow()

    fun connect(serverId: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)

            // Если нет SSH-сессии — сначала подключаемся
            if (!repository.isConnected(serverId)) {
                val server = repository.getServer(serverId)
                if (server == null) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = "Сервер не найден"
                    )
                    return@launch
                }
                val connectResult = repository.connect(server)
                if (connectResult.isFailure) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = connectResult.exceptionOrNull()?.message
                    )
                    return@launch
                }
            }

            val result = repository.openShell(serverId)
            if (result.isSuccess) {
                _uiState.value = _uiState.value.copy(
                    isConnected = true,
                    isLoading = false,
                    output = "",
                    error = null
                )
                // Собираем вывод терминала (только для этого сервера)
                outputCollector?.cancel()
                outputCollector = viewModelScope.launch {
                    repository.getTerminalOutput(serverId).collect { text ->
                        _uiState.value = _uiState.value.copy(
                            output = _uiState.value.output + text
                        )
                    }
                }
            } else {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = result.exceptionOrNull()?.message
                )
            }
        }
    }

    fun sendCommand(serverId: String, command: String) {
        if (command.isBlank() || !_uiState.value.isConnected) return
        viewModelScope.launch {
            val result = repository.writeShell(serverId, command)
            if (result.isFailure) {
                _uiState.value = _uiState.value.copy(
                    error = "Ошибка отправки: ${result.exceptionOrNull()?.message}"
                )
            }
        }
    }

    fun disconnect(serverId: String) {
        outputCollector?.cancel()
        viewModelScope.launch {
            repository.closeShell(serverId)
            _uiState.value = TerminalUiState(isConnected = false)
        }
    }

    fun clearOutput() {
        _uiState.value = _uiState.value.copy(output = "")
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    override fun onCleared() {
        super.onCleared()
        outputCollector?.cancel()
    }
}