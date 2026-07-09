package com.servermanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.servermanager.data.model.DiskFile
import com.servermanager.data.model.ServerInfo
import com.servermanager.ui.components.ServerInfoRow
import com.servermanager.ui.theme.StatusConnected
import com.servermanager.ui.theme.StatusDisconnected
import com.servermanager.ui.theme.StatusWarning
import com.servermanager.viewmodel.DashboardViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    serverId: String,
    onBack: () -> Unit,
    onOpenTerminal: (String) -> Unit,
    viewModel: DashboardViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showDiskDialog by remember { mutableStateOf(false) }

    LaunchedEffect(serverId) {
        viewModel.loadServer(serverId)
    }

    LaunchedEffect(uiState.error) {
        uiState.error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    // Диалог с информацией о диске
    if (showDiskDialog) {
        AlertDialog(
            onDismissRequest = { showDiskDialog = false },
            title = { Text("Диск — крупнейшие директории") },
            text = {
                if (uiState.isDiskLoading) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(100.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (uiState.diskFiles.isEmpty()) {
                    Text("Нет данных. Нажмите «Загрузить»")
                } else {
                    DiskChartCard(diskFiles = uiState.diskFiles)
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.loadDiskInfo() }) {
                    Text("Загрузить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiskDialog = false }) {
                    Text("Закрыть")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(uiState.server?.name ?: "Панель управления") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    Button(
                        onClick = {
                            if (uiState.isConnected) viewModel.disconnect()
                            else viewModel.connect()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (uiState.isConnected) StatusDisconnected else StatusConnected
                        )
                    ) {
                        Text(if (uiState.isConnected) "Отключиться" else "Подключиться")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        if (uiState.isLoading) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(16.dp))
                Text("Загрузка...")
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                ConnectionStatusCard(isConnected = uiState.isConnected)

                Spacer(modifier = Modifier.height(16.dp))

                if (uiState.isConnected && uiState.serverInfo != null) {
                    ServerInfoCard(serverInfo = uiState.serverInfo!!)

                    Spacer(modifier = Modifier.height(16.dp))

                    QuickActionsCard(
                        onRefresh = { viewModel.refreshInfo() },
                        onOpenTerminal = { uiState.server?.let { onOpenTerminal(it.id) } },
                        onOpenDisk = { showDiskDialog = true }
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectionStatusCard(isConnected: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isConnected) StatusConnected.copy(alpha = 0.1f)
            else StatusDisconnected.copy(alpha = 0.1f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Computer,
                contentDescription = null,
                tint = if (isConnected) StatusConnected else StatusDisconnected,
                modifier = Modifier.padding(end = 12.dp)
            )
            Column {
                Text(
                    text = if (isConnected) "Подключено" else "Не подключено",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isConnected) StatusConnected else StatusDisconnected
                )
                Text(
                    text = if (isConnected) "Обновление каждую секунду" else "Нажмите «Подключиться»",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ServerInfoCard(serverInfo: ServerInfo) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Text(
                text = "Информация о сервере",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            ServerInfoRow(label = "Hostname", value = serverInfo.hostname)
            ServerInfoRow(label = "ОС", value = serverInfo.os)
            ServerInfoRow(label = "Uptime", value = serverInfo.uptime)

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Ресурсы",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            ResourceRow(icon = Icons.Default.Memory, label = "CPU", value = serverInfo.cpuUsage)
            ResourceRow(icon = Icons.Default.AcUnit, label = "Темп.", value = serverInfo.cpuTemp)
            ResourceRow(icon = Icons.Default.Storage, label = "RAM", value = serverInfo.memoryUsage)
            ResourceRow(icon = Icons.Default.Storage, label = "Диск", value = serverInfo.diskUsage)
        }
    }
}

@Composable
private fun ResourceRow(icon: ImageVector, label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(60.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun DiskChartCard(diskFiles: List<DiskFile>) {
    if (diskFiles.isEmpty()) return

    Column(modifier = Modifier.fillMaxWidth()) {
        val maxSize = diskFiles.maxOfOrNull { it.sizeBytes }?.toFloat() ?: 1f

        diskFiles.forEach { file ->
            val fraction = if (maxSize > 0) file.sizeBytes / maxSize else 0f
            DiskFileBar(file = file, fraction = fraction)
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun DiskFileBar(file: DiskFile, fraction: Float) {
    val barColor = when {
        fraction > 0.7f -> StatusDisconnected
        fraction > 0.4f -> StatusWarning
        else -> MaterialTheme.colorScheme.primary
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .height(14.dp)
                )
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
            Text(
                text = file.size,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun QuickActionsCard(
    onRefresh: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenDisk: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Быстрые действия",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onRefresh,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Обновить")
                }
                Button(
                    onClick = onOpenTerminal,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Computer, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Терминал")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenDisk,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Диск")
                }
            }
        }
    }
}