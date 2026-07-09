package com.servermanager.data.model

/**
 * Модель сервера для SSH-подключения.
 */
data class Server(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    val host: String,
    val port: Int = 22,
    val username: String,
    val authMethod: AuthMethod = AuthMethod.PASSWORD,
    val password: String = "",
    val privateKey: String = "",
    val color: Long = 0xFF7B1FA2,
    val isConnected: Boolean = false
)

enum class AuthMethod {
    PASSWORD,
    PRIVATE_KEY
}

/**
 * Результат выполнения команды на сервере.
 */
data class CommandResult(
    val output: String,
    val error: String,
    val exitCode: Int
)

/**
 * Базовая информация о сервере (uptime, OS и т.д.)
 */
data class ServerInfo(
    val hostname: String,
    val os: String,
    val uptime: String,
    val cpuUsage: String,
    val cpuTemp: String,
    val memoryUsage: String,
    val diskUsage: String
)

data class DiskFile(
    val name: String,
    val size: String,
    val sizeBytes: Long = 0
)