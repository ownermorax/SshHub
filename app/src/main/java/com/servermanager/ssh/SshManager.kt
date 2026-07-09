package com.servermanager.ssh

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.servermanager.data.model.AuthMethod
import com.servermanager.data.model.CommandResult
import com.servermanager.data.model.Server
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream

/**
 * Менеджер SSH-соединений.
 * Потокобезопасен — все операции на Dispatchers.IO.
 */
class SshManager {

    private val jsch = JSch()

    private val _sessions = mutableMapOf<String, Session>()

    private val _shellChannels = mutableMapOf<String, ChannelShell>()
    private val _shellOutputs = mutableMapOf<String, OutputStream>()
    private val _shellReaderThreads = mutableMapOf<String, Thread>()

    // Изолированный поток вывода на каждый сервер
    private val _terminalOutputs = mutableMapOf<String, MutableSharedFlow<String>>()

    /**
     * Получить поток вывода терминала для конкретного сервера.
     */
    fun getTerminalOutput(serverId: String): SharedFlow<String> {
        return _terminalOutputs.getOrPut(serverId) {
            MutableSharedFlow(replay = 64, extraBufferCapacity = 256)
        }
    }

    private val _connectionStates = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val connectionStates: StateFlow<Map<String, Boolean>> = _connectionStates

    /**
     * Подключиться к серверу.
     */
    suspend fun connect(server: Server): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val session = createSession(server)
            session.connect(10000) // таймаут 10 сек

            _sessions[server.id] = session
            _connectionStates.value = _connectionStates.value + (server.id to true)

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(SshException("Не удалось подключиться к ${server.host}: ${e.message}", e))
        }
    }

    /**
     * Отключиться от сервера.
     */
    suspend fun disconnect(serverId: String) = withContext(Dispatchers.IO) {
        closeShell(serverId)
        _sessions.remove(serverId)?.disconnect()
        _connectionStates.value = _connectionStates.value + (serverId to false)
        _terminalOutputs.remove(serverId)
    }

    /**
     * Выполнить команду и получить результат.
     */
    suspend fun executeCommand(serverId: String, command: String): Result<CommandResult> =
        withContext(Dispatchers.IO) {
            val session = _sessions[serverId]
                ?: return@withContext Result.failure(SshException("Нет активного подключения"))

            try {
                val channel = session.openChannel("exec") as ChannelExec
                channel.setCommand(command)

                val output = StringBuilder()
                val error = StringBuilder()

                val inputStream = channel.inputStream
                val errorStream = channel.errStream

                channel.connect(5000)

                // Читаем stdout
                val reader = inputStream.bufferedReader()
                reader.forEachLine { output.appendLine(it) }

                // Читаем stderr
                val errReader = errorStream.bufferedReader()
                errReader.forEachLine { error.appendLine(it) }

                channel.disconnect()

                Result.success(
                    CommandResult(
                        output = output.toString(),
                        error = error.toString(),
                        exitCode = channel.exitStatus
                    )
                )
            } catch (e: Exception) {
                Result.failure(SshException("Ошибка выполнения команды: ${e.message}", e))
            }
        }

    /**
     * Открыть интерактивный shell-терминал.
     * outputStream извлекается строго ПОСЛЕ channel.connect() — это критично для JSch.
     */
    suspend fun openShell(serverId: String): Result<OutputStream> = withContext(Dispatchers.IO) {
        val session = _sessions[serverId]
            ?: return@withContext Result.failure(SshException("Нет активного подключения"))

        try {
            if (_shellChannels.containsKey(serverId)) {
                closeShell(serverId)
            }

            val channel = session.openChannel("shell") as ChannelShell
            channel.setPtyType("xterm-256color")
            channel.setPtySize(120, 35, 320, 140)

            // InputStream можно брать до connect
            val inputStream = channel.inputStream

            channel.connect(5000)

            // ВАЖНО: outputStream берётся ПОСЛЕ connect — иначе JSch может вернуть мёртвый стрим
            val outputStream = channel.outputStream

            // Запускаем чтение вывода в фоне
            launchOutputReader(serverId, inputStream)

            _shellChannels[serverId] = channel
            _shellOutputs[serverId] = outputStream

            Result.success(outputStream)
        } catch (e: Exception) {
            Result.failure(SshException("Ошибка открытия shell: ${e.message}", e))
        }
    }

    /**
     * Отправить команду в открытый shell.
     */
    suspend fun writeShell(serverId: String, command: String) = withContext(Dispatchers.IO) {
        val outputStream = _shellOutputs[serverId]
            ?: return@withContext Result.failure(SshException("Shell не открыт"))

        try {
            outputStream.write((command + "\r\n").toByteArray())
            outputStream.flush()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(SshException("Ошибка записи в shell: ${e.message}", e))
        }
    }

    /**
     * Закрыть интерактивный shell.
     */
    suspend fun closeShell(serverId: String) = withContext(Dispatchers.IO) {
        // Прерываем поток чтения
        _shellReaderThreads.remove(serverId)?.interrupt()

        // Закрываем OutputStream и канал
        _shellOutputs.remove(serverId)?.close()
        _shellChannels.remove(serverId)?.disconnect()
    }

    /**
     * Проверить, активно ли соединение.
     */
    fun isConnected(serverId: String): Boolean {
        return _sessions[serverId]?.isConnected == true
    }

    /**
     * Отключить все активные соединения.
     */
    suspend fun disconnectAll() = withContext(Dispatchers.IO) {
        _sessions.keys.toList().forEach { disconnect(it) }
    }

    // ---- Приватные методы ----

    private fun createSession(server: Server): Session {
        val session = jsch.getSession(server.username, server.host, server.port)

        when (server.authMethod) {
            AuthMethod.PASSWORD -> {
                session.setPassword(server.password)
            }
            AuthMethod.PRIVATE_KEY -> {
                jsch.addIdentity("server-${server.id}", server.privateKey.toByteArray(), null, null)
            }
        }

        // Отключаем проверку host key (для простоты; в production — свой StrictHostKeyChecking)
        session.setConfig("StrictHostKeyChecking", "no")

        return session
    }

    private fun launchOutputReader(serverId: String, inputStream: InputStream) {
        val flow = _terminalOutputs.getOrPut(serverId) { MutableSharedFlow(replay = 64, extraBufferCapacity = 256) }

        val thread = Thread {
            try {
                val reader = inputStream.bufferedReader()
                reader.forEachLine { line ->
                    flow.tryEmit(line + "\n")
                }
            } catch (_: Exception) {
                // Канал закрыт или поток прерван — игнорируем
            }
        }.apply {
            isDaemon = true
            name = "ssh-reader-$serverId"
            start()
        }

        _shellReaderThreads[serverId] = thread
    }
}

class SshException(message: String, cause: Throwable? = null) : Exception(message, cause)