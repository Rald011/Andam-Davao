package com.example.andamdavao.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.andamdavao.BuildConfig
import com.example.andamdavao.ui.AppViewModel
import com.example.andamdavao.ui.AuthState
import com.example.andamdavao.ui.theme.*

@Composable
fun SettingsScreen(
    onBackClicked: () -> Unit,
    onPrivacyClicked: () -> Unit,
    viewModel: AppViewModel = viewModel()
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val authMessage by viewModel.authMessage.collectAsStateWithLifecycle()
    val deleteRequiresPassword by viewModel.deleteRequiresPassword.collectAsStateWithLifecycle()
    val signedIn = authState as? AuthState.SignedIn

    val accountActionInProgress by viewModel.accountActionInProgress.collectAsStateWithLifecycle()
    val accountMessage by viewModel.accountMessage.collectAsStateWithLifecycle()
    val accountMessageIsError by viewModel.accountMessageIsError.collectAsStateWithLifecycle()

    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }
    var showRenameDialog by rememberSaveable { mutableStateOf(false) }
    var renameValue by rememberSaveable { mutableStateOf("") }
    var showPasswordDialog by rememberSaveable { mutableStateOf(false) }
    var currentPassword by rememberSaveable { mutableStateOf("") }
    var newPassword by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var showClearCacheConfirmation by remember { mutableStateOf(false) }
    var cacheCleared by remember { mutableStateOf(false) }

    // A successful rename or password change closes its dialog and leaves the message on the screen.
    LaunchedEffect(accountMessage, accountMessageIsError) {
        if (accountMessage.isNullOrBlank() || accountMessageIsError) return@LaunchedEffect
        if (showRenameDialog) {
            showRenameDialog = false
            renameValue = ""
        }
        if (showPasswordDialog) {
            showPasswordDialog = false
            currentPassword = ""
            newPassword = ""
            confirmPassword = ""
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = TextPrimaryNavy,
        unfocusedTextColor = TextPrimaryNavy,
        disabledTextColor = TextPrimaryNavy,
        focusedContainerColor = SurfaceWhite,
        unfocusedContainerColor = SurfaceWhite,
        disabledContainerColor = LightGrayBackground,
        focusedBorderColor = PrimaryNavy,
        unfocusedBorderColor = TextPrimaryNavy,
        disabledBorderColor = DividerGray,
        focusedLabelColor = TextPrimaryNavy,
        unfocusedLabelColor = TextPrimaryNavy,
        disabledLabelColor = TextPrimaryNavy,
        focusedPlaceholderColor = TextPrimaryNavy,
        unfocusedPlaceholderColor = TextPrimaryNavy,
        cursorColor = PrimaryNavy
    )

    val dialogButtonColors = ButtonDefaults.textButtonColors(
        contentColor = PrimaryNavy,
        disabledContentColor = TextSecondary
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LightGrayBackground)
    ) {
        Surface(
            color = SurfaceWhite,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackClicked) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = PrimaryNavy
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Settings",
                    color = PrimaryNavy,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SettingsCard {
                    SettingsSectionTitle("Account")
                    HorizontalDivider(color = DividerGray)
                    if (signedIn != null) {
                        SettingsRow(
                            title = "Rename",
                            icon = Icons.Default.Edit,
                            onClick = {
                                renameValue = signedIn.displayName
                                viewModel.clearAccountMessage()
                                showRenameDialog = true
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = DividerGray
                        )
                        SettingsRow(
                            title = "Change password",
                            icon = Icons.Default.Lock,
                            onClick = {
                                currentPassword = ""
                                newPassword = ""
                                confirmPassword = ""
                                viewModel.clearAccountMessage()
                                showPasswordDialog = true
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = DividerGray
                        )
                        SettingsRow(
                            title = "Delete account",
                            icon = Icons.Default.Delete,
                            tint = CrimsonRed,
                            textColor = CrimsonRed,
                            onClick = {
                                viewModel.clearDeletePasswordRequirement()
                                viewModel.clearAuthMessage()
                                viewModel.clearAccountMessage()
                                deletePassword = ""
                                showDeleteConfirmation = true
                            }
                        )
                    } else {
                        Text(
                            text = "Sign in to manage your account.",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                    if (accountMessage != null && !deleteRequiresPassword &&
                        !showRenameDialog && !showPasswordDialog) {
                        HorizontalDivider(color = DividerGray)
                        Text(
                            text = accountMessage.orEmpty(),
                            color = if (accountMessageIsError) CrimsonRed else StatusVerifiedGreen,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }
            }

            item {
                SettingsCard {
                    SettingsSectionTitle("Data")
                    HorizontalDivider(color = DividerGray)
                    SettingsRow(
                        title = "Clear cached data",
                        icon = Icons.Default.DeleteSweep,
                        onClick = { showClearCacheConfirmation = true }
                    )
                    if (cacheCleared) {
                        Text(
                            text = "Cached data cleared.",
                            color = StatusVerifiedGreen,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = DividerGray
                    )
                    SettingsRow(
                        title = "Privacy Policy",
                        icon = Icons.Default.PrivacyTip,
                        onClick = onPrivacyClicked
                    )
                }
            }

            item {
                Text(
                    text = "Andam Davao v${BuildConfig.VERSION_NAME}",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )
            }
        }
    }

    if (showDeleteConfirmation) {
        AndamAlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            title = { Text("Delete account?") },
            text = {
                Text("This removes your account, display name, and synced favorites. This cannot be undone.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmation = false
                        viewModel.deleteAccount()
                    },
                    colors = dialogButtonColors
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirmation = false },
                    colors = dialogButtonColors
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (deleteRequiresPassword) {
        AndamAlertDialog(
            onDismissRequest = {
                viewModel.clearDeletePasswordRequirement()
                deletePassword = ""
            },
            title = { Text("Confirm password") },
            text = {
                Column {
                    Text("Re-enter your password to delete this account.")
                    if (authMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = authMessage.orEmpty(),
                            color = CrimsonRed,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = deletePassword,
                        onValueChange = { deletePassword = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAccount(deletePassword)
                        deletePassword = ""
                    },
                    enabled = deletePassword.isNotEmpty(),
                    colors = dialogButtonColors
                ) {
                    Text("Delete account", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.clearDeletePasswordRequirement()
                        deletePassword = ""
                    },
                    colors = dialogButtonColors
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showRenameDialog) {
        AndamAlertDialog(
            onDismissRequest = {
                if (!accountActionInProgress) {
                    showRenameDialog = false
                    renameValue = ""
                    viewModel.clearAccountMessage()
                }
            },
            title = { Text("Rename") },
            text = {
                Column {
                    Text("Choose the name shown on your account.")
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = renameValue,
                        onValueChange = { renameValue = it },
                        label = { Text("Display name") },
                        singleLine = true,
                        enabled = !accountActionInProgress,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Done
                        ),
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (accountMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = accountMessage.orEmpty(),
                            color = if (accountMessageIsError) CrimsonRed else StatusVerifiedGreen,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.updateDisplayName(renameValue) },
                    enabled = !accountActionInProgress && renameValue.isNotBlank(),
                    colors = dialogButtonColors
                ) {
                    if (accountActionInProgress) {
                        CircularProgressIndicator(
                            color = PrimaryNavy,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showRenameDialog = false
                        renameValue = ""
                        viewModel.clearAccountMessage()
                    },
                    enabled = !accountActionInProgress,
                    colors = dialogButtonColors
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showPasswordDialog) {
        AndamAlertDialog(
            onDismissRequest = {
                if (!accountActionInProgress) {
                    showPasswordDialog = false
                    currentPassword = ""
                    newPassword = ""
                    confirmPassword = ""
                    viewModel.clearAccountMessage()
                }
            },
            title = { Text("Change password") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    AccountPasswordField(
                        value = currentPassword,
                        onValueChange = { currentPassword = it },
                        label = "Current password",
                        enabled = !accountActionInProgress,
                        colors = fieldColors
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AccountPasswordField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = "New password",
                        enabled = !accountActionInProgress,
                        colors = fieldColors
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AccountPasswordField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = "Confirm new password",
                        enabled = !accountActionInProgress,
                        colors = fieldColors
                    )
                    if (accountMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = accountMessage.orEmpty(),
                            color = if (accountMessageIsError) CrimsonRed else StatusVerifiedGreen,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.changePassword(currentPassword, newPassword, confirmPassword)
                    },
                    enabled = !accountActionInProgress &&
                        currentPassword.isNotEmpty() &&
                        newPassword.isNotEmpty() &&
                        confirmPassword.isNotEmpty(),
                    colors = dialogButtonColors
                ) {
                    if (accountActionInProgress) {
                        CircularProgressIndicator(
                            color = PrimaryNavy,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text("Update", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPasswordDialog = false
                        currentPassword = ""
                        newPassword = ""
                        confirmPassword = ""
                        viewModel.clearAccountMessage()
                    },
                    enabled = !accountActionInProgress,
                    colors = dialogButtonColors
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showClearCacheConfirmation) {
        AndamAlertDialog(
            onDismissRequest = { showClearCacheConfirmation = false },
            title = { Text("Clear cached data?") },
            text = {
                Text("This removes saved maps, announcements, and weather from this device. Your account and favorites stay.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearCacheConfirmation = false
                        viewModel.clearCachedData()
                        cacheCleared = true
                    },
                    colors = dialogButtonColors
                ) {
                    Text("Clear", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearCacheConfirmation = false },
                    colors = dialogButtonColors
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AndamAlertDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        text = text,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        containerColor = SurfaceWhite,
        titleContentColor = PrimaryNavy,
        textContentColor = PrimaryNavy
    )
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(content = content)
    }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    Text(
        text = title,
        color = PrimaryNavy,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 10.dp)
    )
}

@Composable
private fun SettingsRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    tint: Color = PrimaryNavy,
    textColor: Color = TextPrimaryNavy
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = title,
                color = textColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = "Open",
            tint = TextSecondary
        )
    }
}

@Composable
private fun AccountPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    colors: TextFieldColors
) {
    var visible by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        visualTransformation = if (visible) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) {
                        Icons.Default.VisibilityOff
                    } else {
                        Icons.Default.Visibility
                    },
                    contentDescription = if (visible) "Hide password" else "Show password",
                    tint = TextSecondary
                )
            }
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Next
        ),
        shape = RoundedCornerShape(12.dp),
        colors = colors,
        modifier = Modifier.fillMaxWidth()
    )
}
