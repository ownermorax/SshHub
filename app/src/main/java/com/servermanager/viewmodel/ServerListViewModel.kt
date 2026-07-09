package com.servermanager.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.servermanager.ServerManagerApp
import com.servermanager.data.model.Server
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ServerListUiState(
    val servers: List<Server> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

class ServerListViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as ServerManagerApp).repository

    private val _uiState = MutableStateFlow(ServerListUiState())
    val uiState: StateFlow<ServerListUiState> = _uiState.asStateFlow()

    init {
        loadServers()
    }

    private fun loadServers() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)

            // Объединяем поток списка серверов с потоком состояний подключения
            repository.servers.combine(repository.connectionStates) { servers, connStates ->
                servers.map { s ->
                    s.copy(isConnected = connStates[s.id] == true)
                }
            }.collect { updatedServers ->
                _uiState.value = ServerListUiState(
                    servers = updatedServers,
                    isLoading = false
                )
            }
        }
    }

    fun connectToServer(server: Server) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            val result = repository.connect(server)
            if (result.isSuccess) {
                refreshServers()
            } else {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = result.exceptionOrNull()?.message
                )
            }
        }
    }

    fun disconnectFromServer(serverId: String) {
        viewModelScope.launch {
            repository.disconnect(serverId)
            refreshServers()
        }
    }

    fun deleteServer(serverId: String) {
        viewModelScope.launch {
            repository.deleteServer(serverId)
        }
    }

    fun saveServer(server: Server) {
        viewModelScope.launch {
            repository.saveServer(server)
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    private suspend fun refreshServers() {
        val servers = repository.servers.first()
        val connStates = repository.connectionStates.first()
        _uiState.value = _uiState.value.copy(
            servers = servers.map { s ->
                s.copy(isConnected = connStates[s.id] == true)
            },
            isLoading = false
        )
    }
}