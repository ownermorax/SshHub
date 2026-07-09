package com.servermanager.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.servermanager.data.model.CommandResult
import com.servermanager.data.model.DiskFile
import com.servermanager.data.model.Server
import com.servermanager.data.model.ServerInfo
import com.servermanager.ssh.SshManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "server_prefs")

/**
 * Репозиторий — единая точка доступа к данным.
 * Хранит конфиги серверов в DataStore, управляет SSH через SshManager.
 */
class ServerRepository(private val context: Context) {

    private val sshManager = SshManager()

    private val serversKey = stringPreferencesKey("servers")

    // ---- Работа с конфигами серверов ----

    /**
     * Получить список всех сохранённых серверов.
     */
    val servers: Flow<List<Server>> = context.dataStore.data.map { prefs ->
        val json = prefs[serversKey] ?: "[]"
        parseServers(json)
    }

    /**
     * Сохранить новый сервер.
     */
    suspend fun saveServer(server: Server) {
        context.dataStore.edit { prefs ->
            val json = prefs[serversKey] ?: "[]"
            val list = parseServers(json).toMutableList()
            // Если сервер с таким id уже есть — заменяем
            val idx = list.indexOfFirst { it.id == server.id }
            if (idx >= 0) {
                list[idx] = server
            } else {
                list.add(server)
            }
            prefs[serversKey] = serializeServers(list)
        }
    }

    /**
     * Удалить сервер.
     */
    suspend fun deleteServer(serverId: String) {
        sshManager.disconnect(serverId)
        context.dataStore.edit { prefs ->
            val json = prefs[serversKey] ?: "[]"
            val list = parseServers(json).filter { it.id != serverId }
            prefs[serversKey] = serializeServers(list)
        }
    }

    /**
     * Получить сервер по ID.
     */
    suspend fun getServer(serverId: String): Server? {
        return servers.first().find { it.id == serverId }
    }

    // ---- SSH ----

    suspend fun connect(server: Server): Result<Unit> = sshManager.connect(server)
    suspend fun disconnect(serverId: String) = sshManager.disconnect(serverId)
    suspend fun disconnectAll() = sshManager.disconnectAll()
    fun isConnected(serverId: String): Boolean = sshManager.isConnected(serverId)

    suspend fun executeCommand(serverId: String, command: String): Result<CommandResult> =
        sshManager.executeCommand(serverId, command)

    suspend fun openShell(serverId: String) = sshManager.openShell(serverId)
    suspend fun writeShell(serverId: String, command: String) = sshManager.writeShell(serverId, command)
    suspend fun closeShell(serverId: String) = sshManager.closeShell(serverId)
    fun getTerminalOutput(serverId: String) = sshManager.getTerminalOutput(serverId)
    val connectionStates = sshManager.connectionStates

    /**
     * Получить базовую информацию о сервере (запуск нескольких команд).
     */
    suspend fun getServerInfo(serverId: String): Result<ServerInfo> {
        val hostname = sshManager.executeCommand(serverId, "hostname")
        val os = sshManager.executeCommand(serverId, "cat /etc/os-release 2>/dev/null | grep PRETTY_NAME | cut -d= -f2")
        val uptime = sshManager.executeCommand(serverId, "uptime -p 2>/dev/null || uptime")
        val cpu = sshManager.executeCommand(serverId, "top -bn1 | grep 'Cpu(s)' | awk '{print \$2}'")
        val cpuTemp = sshManager.executeCommand(serverId, "cat /sys/class/thermal/thermal_zone0/temp 2>/dev/null || echo 'N/A'")
        val mem = sshManager.executeCommand(serverId, "free -h | grep Mem | awk '{print \$3\"/\"\$2}'")
        val disk = sshManager.executeCommand(serverId, "df -h / | tail -1 | awk '{print \$3\"/\"\$2\" (\"\$5\")\"}'")

        val tempRaw = cpuTemp.getOrNull()?.output?.trim() ?: "N/A"
        val tempFormatted = try {
            val millis = tempRaw.toIntOrNull()
            if (millis != null) "${millis / 1000}.${(millis % 1000) / 100}°C" else "N/A"
        } catch (_: Exception) { "N/A" }

        return Result.success(
            ServerInfo(
                hostname = hostname.getOrNull()?.output?.trim() ?: "—",
                os = os.getOrNull()?.output?.trim()?.removeSurrounding("\"") ?: "—",
                uptime = uptime.getOrNull()?.output?.trim() ?: "—",
                cpuUsage = cpu.getOrNull()?.output?.trim() ?: "—",
                cpuTemp = tempFormatted,
                memoryUsage = mem.getOrNull()?.output?.trim() ?: "—",
                diskUsage = disk.getOrNull()?.output?.trim() ?: "—"
            )
        )
    }

    /**
     * Получить информацию о диске (крупнейшие директории).
     * Отдельный метод, т.к. `du` может выполняться долго.
     */
    suspend fun getDiskInfo(serverId: String): Result<List<DiskFile>> {
        val result = sshManager.executeCommand(serverId, "du -sh /* 2>/dev/null | sort -rh | head -10")
        return result.map { parseDiskFiles(it.output) }
    }

    private fun parseDiskFiles(output: String): List<DiskFile> {
        return try {
            output.lines()
                .filter { it.isNotBlank() }
                .mapNotNull { line ->
                    val parts = line.split("\t")
                    if (parts.size >= 2) {
                        val size = parts[0].trim()
                        val name = parts.drop(1).joinToString("\t").trim()
                        val sizeBytes = parseSizeBytes(size)
                        DiskFile(name = name, size = size, sizeBytes = sizeBytes)
                    } else null
                }
                .sortedByDescending { it.sizeBytes }
        } catch (_: Exception) { emptyList() }
    }

    private fun parseSizeBytes(size: String): Long {
        return try {
            val num = size.filter { it.isDigit() || it == '.' }.toDoubleOrNull() ?: return 0
            when {
                size.endsWith("G") -> (num * 1024 * 1024 * 1024).toLong()
                size.endsWith("M") -> (num * 1024 * 1024).toLong()
                size.endsWith("K") -> (num * 1024).toLong()
                size.endsWith("T") -> (num * 1024 * 1024 * 1024 * 1024).toLong()
                else -> num.toLong()
            }
        } catch (_: Exception) { 0 }
    }

    // ---- Сериализация (без внешних зависимостей) ----

    private fun parseServers(json: String): List<Server> {
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                Server(
                    id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                    name = obj.getString("name"),
                    host = obj.getString("host"),
                    port = obj.optInt("port", 22),
                    username = obj.getString("username"),
                    authMethod = if (obj.optString("authMethod") == "PRIVATE_KEY")
                        com.servermanager.data.model.AuthMethod.PRIVATE_KEY
                    else
                        com.servermanager.data.model.AuthMethod.PASSWORD,
                    password = obj.optString("password", ""),
                    privateKey = obj.optString("privateKey", ""),
                    color = obj.optLong("color", 0xFF7B1FA2)
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun serializeServers(servers: List<Server>): String {
        val arr = JSONArray()
        servers.forEach { server ->
            val obj = JSONObject()
            obj.put("id", server.id)
            obj.put("name", server.name)
            obj.put("host", server.host)
            obj.put("port", server.port)
            obj.put("username", server.username)
            obj.put("authMethod", server.authMethod.name)
            obj.put("password", server.password)
            obj.put("privateKey", server.privateKey)
            obj.put("color", server.color)
            arr.put(obj)
        }
        return arr.toString()
    }
}