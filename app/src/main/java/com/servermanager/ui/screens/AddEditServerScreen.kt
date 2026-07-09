package com.servermanager.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.servermanager.data.model.AuthMethod
import com.servermanager.data.model.Server

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditServerScreen(
    existingServer: Server? = null,
    onSave: (Server) -> Unit,
    onBack: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(existingServer?.name ?: "") }
    var host by rememberSaveable { mutableStateOf(existingServer?.host ?: "") }
    var port by rememberSaveable { mutableStateOf(existingServer?.port?.toString() ?: "22") }
    var username by rememberSaveable { mutableStateOf(existingServer?.username ?: "") }
    var password by rememberSaveable { mutableStateOf(existingServer?.password ?: "") }
    var privateKey by rememberSaveable { mutableStateOf(existingServer?.privateKey ?: "") }
    var authMethodIndex by rememberSaveable { mutableIntStateOf(if (existingServer?.authMethod == AuthMethod.PRIVATE_KEY) 1 else 0) }

    val isEdit = existingServer != null
    val isFormValid = name.isNotBlank() && host.isNotBlank() && username.isNotBlank()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isEdit) "Редактировать сервер" else "Новый сервер") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Название") },
                placeholder = { Text("Мой сервер") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = { Text("Хост") },
                placeholder = { Text("192.168.1.1 или example.com") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = port,
                onValueChange = { port = it.filter { c -> c.isDigit() } },
                label = { Text("Порт") },
                placeholder = { Text("22") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Имя пользователя") },
                placeholder = { Text("root") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Метод аутентификации",
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(modifier = Modifier.height(8.dp))

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = authMethodIndex == 0,
                    onClick = { authMethodIndex = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) {
                    Text("Пароль")
                }
                SegmentedButton(
                    selected = authMethodIndex == 1,
                    onClick = { authMethodIndex = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                ) {
                    Text("SSH-ключ")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (authMethodIndex == 0) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Пароль") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                OutlinedTextField(
                    value = privateKey,
                    onValueChange = { privateKey = it },
                    label = { Text("Приватный ключ (вставьте содержимое)") },
                    placeholder = { Text("-----BEGIN OPENSSH PRIVATE KEY-----\n...") },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    val server = Server(
                        id = existingServer?.id ?: java.util.UUID.randomUUID().toString(),
                        name = name.trim(),
                        host = host.trim(),
                        port = port.toIntOrNull() ?: 22,
                        username = username.trim(),
                        authMethod = if (authMethodIndex == 0) AuthMethod.PASSWORD else AuthMethod.PRIVATE_KEY,
                        password = if (authMethodIndex == 0) password else "",
                        privateKey = if (authMethodIndex == 1) privateKey else "",
                        color = existingServer?.color ?: 0xFF7B1FA2
                    )
                    onSave(server)
                },
                enabled = isFormValid,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isEdit) "Сохранить" else "Добавить сервер")
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}