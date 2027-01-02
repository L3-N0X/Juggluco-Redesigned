package tk.glucodata.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import tk.glucodata.Applic
import tk.glucodata.Natives
import tk.glucodata.R
import tk.glucodata.ui.data.GlucoseRepository

@Composable
fun TurnServerSettingsScreen(
    repository: GlucoseRepository,
    onNavigateBack: () -> Unit
) {
    val hasServer = remember {
        try { Natives.TurnServerNR() > 0 } catch (_: Throwable) { false }
    }

    var hostname by remember {
        mutableStateOf(try { if (hasServer) Natives.getTurnHost(0) ?: "" else "" } catch (_: Throwable) { "" })
    }
    var port by remember {
        mutableStateOf(try { if (hasServer) (Natives.getTurnPort(0).takeIf { it > 0 }?.toString() ?: "3478") else "3478" } catch (_: Throwable) { "3478" })
    }
    var username by remember {
        mutableStateOf(try { if (hasServer) Natives.getTurnUser(0) ?: "" else "" } catch (_: Throwable) { "" })
    }
    var password by remember {
        mutableStateOf(try { if (hasServer) Natives.getTurnPassword(0) ?: "" else "" } catch (_: Throwable) { "" })
    }
    // Nothing is wrong with a form nobody tried to save yet.
    var saveAttempted by remember { mutableStateOf(false) }
    val hostnameWrong = hostname.isBlank()
    val portWrong = port.toIntOrNull()?.let { it in 1..65535 } != true
    var showPassword by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    SettingsDetailScaffold(
        title = stringResource(R.string.settings_title_turn_server),
        onNavigateBack = onNavigateBack
    ) {
        // TURN SERVER ENDPOINT
        SettingsSection(title = stringResource(R.string.loc_turn_endpoint)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                OutlinedTextField(
                    value = hostname,
                    onValueChange = { hostname = it },
                    label = { Text(stringResource(R.string.loc_server_hostname)) },
                    placeholder = { Text(stringResource(R.string.loc_hostname_example)) },
                    isError = saveAttempted && hostnameWrong,
                    supportingText = if (saveAttempted && hostnameWrong) {
                        { Text(stringResource(R.string.loc_valid_hostname)) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = port,
                    onValueChange = { port = it },
                    label = { Text(stringResource(R.string.loc_turn_port)) },
                    isError = saveAttempted && portWrong,
                    supportingText = if (saveAttempted && portWrong) {
                        { Text(stringResource(R.string.loc_turn_port_range)) }
                    } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // TURN CREDENTIALS
        SettingsSection(title = stringResource(R.string.loc_authentication_credentials)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(stringResource(R.string.loc_username)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.password)) },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = stringResource(R.string.loc_action_toggle_password)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(14.dp))

                if (showDeleteConfirm) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = stringResource(R.string.loc_delete_turn_title),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = { showDeleteConfirm = false }) {
                                    Text(stringResource(R.string.cancel))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Button(
                                    onClick = {
                                        try {
                                            Natives.deleteTurnServer(0)
                                            Applic.showMessage(R.string.loc_turn_removed)
                                            onNavigateBack()
                                        } catch (_: Throwable) {
                                            Applic.showMessage(R.string.loc_action_failed)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.onError)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            saveAttempted = true
                            val p = port.toIntOrNull()
                            if (hostnameWrong || portWrong || p == null) return@Button

                            try {
                                Natives.setTurnHost(0, hostname.trim())
                                Natives.setTurnPort(0, p)
                                Natives.setTurnUser(0, username.trim())
                                Natives.setTurnPassword(0, password)
                                Applic.showMessage(R.string.loc_turn_saved)
                                onNavigateBack()
                            } catch (_: Throwable) {
                                Applic.showMessage(R.string.loc_error_saving)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.save), fontWeight = FontWeight.Bold)
                    }

                    if (hasServer && !showDeleteConfirm) {
                        OutlinedButton(
                            onClick = { showDeleteConfirm = true },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = stringResource(R.string.loc_action_delete),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // INFO
        SettingsInfoCard(
            text = stringResource(R.string.loc_turn_info),
            icon = Icons.Default.Info
        )
    }
}
