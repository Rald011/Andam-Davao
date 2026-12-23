package com.example.andamdavao.ui.screens

import android.app.Activity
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.andamdavao.BuildConfig
import com.example.andamdavao.R
import com.example.andamdavao.data.local.ThemeMode
import com.example.andamdavao.ui.AppViewModel
import com.example.andamdavao.ui.AuthState
import com.example.andamdavao.ui.theme.*
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    onBackClicked: () -> Unit,
    onPrivacyClicked: () -> Unit,
    viewModel: AppViewModel = viewModel()
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val authMessage by viewModel.authMessage.collectAsStateWithLifecycle()
    val deleteRequiresPassword by viewModel.deleteRequiresPassword.collectAsStateWithLifecycle()
    val hasPassword by viewModel.hasPassword.collectAsStateWithLifecycle()
    val emailVerified by viewModel.emailVerified.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val signedIn = authState as? AuthState.SignedIn

    val accountActionInProgress by viewModel.accountActionInProgress.collectAsStateWithLifecycle()
    val accountMessage by viewModel.accountMessage.collectAsStateWithLifecycle()
    val accountMessageIsError by viewModel.accountMessageIsError.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    @Suppress("LocalContextGetResourceValueCall")
    val webClientId = remember(context) {
        context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
            .takeIf { it != 0 }
            ?.let { context.getString(it) }
            .orEmpty()
    }

    val googleNotSetUp = stringResource(R.string.sign_in_google_not_set_up)
    val googleNoIdToken = stringResource(R.string.sign_in_google_no_id_token)
    val googleNoAccount = stringResource(R.string.sign_in_google_no_account)
    val googleFailed = stringResource(R.string.sign_in_google_failed)

    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }
    var showRenameDialog by rememberSaveable { mutableStateOf(false) }
    var renameValue by rememberSaveable { mutableStateOf("") }
    var showPasswordDialog by rememberSaveable { mutableStateOf(false) }
    var showSetPasswordDialog by rememberSaveable { mutableStateOf(false) }
    var currentPassword by rememberSaveable { mutableStateOf("") }
    var newPassword by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var showClearCacheConfirmation by remember { mutableStateOf(false) }
    var cacheCleared by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshAccountState()
    }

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
        if (showSetPasswordDialog) {
            showSetPasswordDialog = false
            newPassword = ""
            confirmPassword = ""
        }
    }

    val startGoogleDelete: () -> Unit = {
        if (webClientId.isBlank()) {
            viewModel.showAccountError(googleNotSetUp)
        } else {
            val activity = context as? Activity
            if (activity == null) {
                viewModel.showAccountError(googleNotSetUp)
            } else {
                scope.launch {
                    try {
                        val request = GetCredentialRequest.Builder()
                            .addCredentialOption(
                                GetGoogleIdOption.Builder()
                                    .setFilterByAuthorizedAccounts(false)
                                    .setServerClientId(webClientId)
                                    .setAutoSelectEnabled(false)
                                    .build()
                            )
                            .build()
                        val credential = credentialManager.getCredential(activity, request).credential
                        if (credential is CustomCredential &&
                            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                        ) {
                            val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                            viewModel.deleteAccount(googleIdToken = googleCredential.idToken)
                        } else {
                            viewModel.showAccountError(googleNoIdToken)
                        }
                    } catch (e: GetCredentialCancellationException) {
                        // User closed the account picker. Nothing to report.
                    } catch (e: NoCredentialException) {
                        viewModel.showAccountError(googleNoAccount)
                    } catch (e: GetCredentialException) {
                        viewModel.showAccountError(googleFailed)
                    } catch (e: Exception) {
                        viewModel.showAccountError(googleFailed)
                    }
                }
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        disabledTextColor = MaterialTheme.colorScheme.onSurface,
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        disabledContainerColor = MaterialTheme.colorScheme.background,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.onSurface,
        disabledBorderColor = MaterialTheme.colorScheme.outline,
        focusedLabelColor = MaterialTheme.colorScheme.onSurface,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurface,
        disabledLabelColor = MaterialTheme.colorScheme.onSurface,
        focusedPlaceholderColor = MaterialTheme.colorScheme.onSurface,
        unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurface,
        cursorColor = MaterialTheme.colorScheme.primary
    )

    val dialogButtonColors = ButtonDefaults.textButtonColors(
        contentColor = MaterialTheme.colorScheme.onSurface,
        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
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
                        contentDescription = stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.settings_title),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 20.sp,
                    lineHeight = 27.sp,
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
                    SettingsSectionTitle(stringResource(R.string.settings_section_account))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    if (signedIn != null) {
                        SettingsRow(
                            title = stringResource(R.string.settings_rename),
                            icon = Icons.Default.Edit,
                            onClick = {
                                renameValue = signedIn.displayName
                                viewModel.clearAccountMessage()
                                showRenameDialog = true
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outline
                        )
                        SettingsRow(
                            title = stringResource(
                                if (hasPassword) {
                                    R.string.settings_change_password
                                } else {
                                    R.string.settings_set_password
                                }
                            ),
                            icon = Icons.Default.Lock,
                            onClick = {
                                currentPassword = ""
                                newPassword = ""
                                confirmPassword = ""
                                viewModel.clearAccountMessage()
                                if (hasPassword) {
                                    showPasswordDialog = true
                                } else {
                                    showSetPasswordDialog = true
                                }
                            }
                        )
                        if (hasPassword && !emailVerified) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outline
                            )
                            SettingsRow(
                                title = stringResource(R.string.settings_verify_email),
                                icon = Icons.Default.Email,
                                onClick = {
                                    viewModel.clearAccountMessage()
                                    viewModel.sendEmailVerification()
                                }
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outline
                        )
                        SettingsRow(
                            title = stringResource(R.string.settings_delete_account),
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
                            text = stringResource(R.string.settings_sign_in_prompt),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                    if (accountMessage != null && !deleteRequiresPassword &&
                        !showRenameDialog && !showPasswordDialog && !showSetPasswordDialog) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Text(
                            text = accountMessage.orEmpty(),
                            color = if (accountMessageIsError) CrimsonRed else StatusVerifiedGreen,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }
            }

            item {
                SettingsCard {
                    SettingsSectionTitle(stringResource(R.string.settings_section_theme))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    SettingsRow(
                        title = stringResource(R.string.settings_theme_system),
                        icon = Icons.Default.BrightnessAuto,
                        selected = themeMode == ThemeMode.SYSTEM,
                        onClick = { viewModel.setThemeMode(ThemeMode.SYSTEM) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outline
                    )
                    SettingsRow(
                        title = stringResource(R.string.settings_theme_light),
                        icon = Icons.Default.LightMode,
                        selected = themeMode == ThemeMode.LIGHT,
                        onClick = { viewModel.setThemeMode(ThemeMode.LIGHT) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outline
                    )
                    SettingsRow(
                        title = stringResource(R.string.settings_theme_dark),
                        icon = Icons.Default.DarkMode,
                        selected = themeMode == ThemeMode.DARK,
                        onClick = { viewModel.setThemeMode(ThemeMode.DARK) }
                    )
                }
            }

            item {
                SettingsCard {
                    SettingsSectionTitle(stringResource(R.string.settings_section_data))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    SettingsRow(
                        title = stringResource(R.string.settings_clear_cached_data),
                        icon = Icons.Default.DeleteSweep,
                        onClick = { showClearCacheConfirmation = true }
                    )
                    if (cacheCleared) {
                        Text(
                            text = stringResource(R.string.settings_cache_cleared),
                            color = StatusVerifiedGreen,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outline
                    )
                    SettingsRow(
                        title = stringResource(R.string.privacy_policy),
                        icon = Icons.Default.PrivacyTip,
                        onClick = onPrivacyClicked
                    )
                }
            }

            item {
                Text(
                    text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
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
            title = { Text(stringResource(R.string.settings_delete_account_title)) },
            text = {
                Text(stringResource(R.string.settings_delete_account_message))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmation = false
                        if (hasPassword) {
                            viewModel.requestDeletePassword()
                        } else {
                            startGoogleDelete()
                        }
                    },
                    colors = dialogButtonColors
                ) {
                    Text(stringResource(R.string.action_delete), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirmation = false },
                    colors = dialogButtonColors
                ) {
                    Text(stringResource(R.string.action_cancel))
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
            title = { Text(stringResource(R.string.settings_confirm_password_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.settings_reenter_password))
                    if (authMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = authMessage.orEmpty(),
                            color = CrimsonRed,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = deletePassword,
                        onValueChange = { deletePassword = it },
                        label = { Text(stringResource(R.string.field_password)) },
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
                    Text(stringResource(R.string.settings_delete_account), fontWeight = FontWeight.Bold)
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
                    Text(stringResource(R.string.action_cancel))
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
            title = { Text(stringResource(R.string.settings_rename)) },
            text = {
                Column {
                    Text(stringResource(R.string.settings_rename_message))
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = renameValue,
                        onValueChange = { renameValue = it },
                        label = { Text(stringResource(R.string.field_display_name)) },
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
                            fontSize = 12.sp,
                            lineHeight = 16.sp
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
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(stringResource(R.string.action_save), fontWeight = FontWeight.Bold)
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
                    Text(stringResource(R.string.action_cancel))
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
            title = { Text(stringResource(R.string.settings_change_password)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    AccountPasswordField(
                        value = currentPassword,
                        onValueChange = { currentPassword = it },
                        label = stringResource(R.string.field_current_password),
                        enabled = !accountActionInProgress,
                        colors = fieldColors
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AccountPasswordField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = stringResource(R.string.field_new_password),
                        enabled = !accountActionInProgress,
                        colors = fieldColors
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AccountPasswordField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = stringResource(R.string.field_confirm_new_password),
                        enabled = !accountActionInProgress,
                        colors = fieldColors
                    )
                    if (accountMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = accountMessage.orEmpty(),
                            color = if (accountMessageIsError) CrimsonRed else StatusVerifiedGreen,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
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
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(stringResource(R.string.action_update), fontWeight = FontWeight.Bold)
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
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showSetPasswordDialog) {
        AndamAlertDialog(
            onDismissRequest = {
                if (!accountActionInProgress) {
                    showSetPasswordDialog = false
                    newPassword = ""
                    confirmPassword = ""
                    viewModel.clearAccountMessage()
                }
            },
            title = { Text(stringResource(R.string.settings_set_password)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    AccountPasswordField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = stringResource(R.string.field_new_password),
                        enabled = !accountActionInProgress,
                        colors = fieldColors
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AccountPasswordField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = stringResource(R.string.field_confirm_new_password),
                        enabled = !accountActionInProgress,
                        colors = fieldColors
                    )
                    if (accountMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = accountMessage.orEmpty(),
                            color = if (accountMessageIsError) CrimsonRed else StatusVerifiedGreen,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setPassword(newPassword, confirmPassword)
                    },
                    enabled = !accountActionInProgress &&
                        newPassword.isNotEmpty() &&
                        confirmPassword.isNotEmpty(),
                    colors = dialogButtonColors
                ) {
                    if (accountActionInProgress) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(stringResource(R.string.action_save), fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showSetPasswordDialog = false
                        newPassword = ""
                        confirmPassword = ""
                        viewModel.clearAccountMessage()
                    },
                    enabled = !accountActionInProgress,
                    colors = dialogButtonColors
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showClearCacheConfirmation) {
        AndamAlertDialog(
            onDismissRequest = { showClearCacheConfirmation = false },
            title = { Text(stringResource(R.string.settings_clear_cache_title)) },
            text = {
                Text(stringResource(R.string.settings_clear_cache_message))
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
                    Text(stringResource(R.string.action_clear), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearCacheConfirmation = false },
                    colors = dialogButtonColors
                ) {
                    Text(stringResource(R.string.action_cancel))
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
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 10.dp)
    )
}

@Composable
private fun SettingsRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    selected: Boolean? = null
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
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium
            )
        }

        if (selected == null) {
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = stringResource(R.string.action_open),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            RadioButton(
                selected = selected,
                onClick = null,
                colors = RadioButtonDefaults.colors(
                    selectedColor = MaterialTheme.colorScheme.primary,
                    unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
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
                    contentDescription = if (visible) {
                        stringResource(R.string.action_hide_password)
                    } else {
                        stringResource(R.string.action_show_password)
                    },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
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
