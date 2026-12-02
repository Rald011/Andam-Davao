package com.example.andamdavao.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.andamdavao.data.model.UserRole
import com.example.andamdavao.ui.AppViewModel
import com.example.andamdavao.ui.AuthState
import com.example.andamdavao.ui.components.TopWaveAccent
import com.example.andamdavao.ui.theme.*

data class MoreOption(
    val title: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

@Composable
fun MoreScreen(
    onSignInClicked: () -> Unit,
    onHotlinesClicked: () -> Unit,
    onGuidesClicked: () -> Unit,
    onFavoritesClicked: () -> Unit,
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
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameValue by remember { mutableStateOf("") }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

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

    val options = listOf(
        MoreOption("Emergency Hotlines", Icons.Default.Phone) { onHotlinesClicked() },
        MoreOption("Preparedness Guides", Icons.Default.VerifiedUser) { onGuidesClicked() },
        MoreOption("Favorites", Icons.Default.Favorite) { onFavoritesClicked() },
        MoreOption("Notification Settings", Icons.Default.Notifications) { },
        MoreOption("About Andam Davao", Icons.Default.Info) { },
        MoreOption("Settings", Icons.Default.Settings) { },
        MoreOption("Help & Support", Icons.Default.Help) { }
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LightGrayBackground)
    ) {
        TopWaveAccent(height = 160f)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(20.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        color = SurfaceWhite,
                        shape = CircleShape,
                        shadowElevation = 4.dp,
                        modifier = Modifier.size(72.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = if (signedIn == null) "Guest" else "Signed in",
                                tint = PrimaryNavy,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = signedIn?.displayName ?: "Guest User",
                        color = PrimaryNavy,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = signedIn?.let { roleLabel(it.role) } ?: "Continue as Guest",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )

                    if (authMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = authMessage.orEmpty(),
                            color = RoyalBlue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            if (signedIn != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                        shape = RoundedCornerShape(16.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Text(
                                text = "Account",
                                color = PrimaryNavy,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 10.dp)
                            )
                            HorizontalDivider(color = DividerGray)
                            AccountActionRow(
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
                            AccountActionRow(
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
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        options.forEachIndexed { index, option ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { option.onClick() }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = option.icon,
                                        contentDescription = option.title,
                                        tint = PrimaryNavy,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Text(
                                        text = option.title,
                                        color = TextPrimaryNavy,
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

                            if (index < options.size - 1) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = DividerGray
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                if (signedIn == null) {
                    Button(
                        onClick = onSignInClicked,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryNavy),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = "Sign In",
                            color = SurfaceWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.signOut() },
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(
                                text = "Sign out",
                                color = PrimaryNavy,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.clearDeletePasswordRequirement()
                                viewModel.clearAuthMessage()
                                deletePassword = ""
                                showDeleteConfirmation = true
                            },
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(
                                text = "Delete account",
                                color = CrimsonRed,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = IceBlue),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Info",
                            tint = RoyalBlue,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "No account required to access essential emergency information.",
                            color = PrimaryNavy,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirmation) {
        AlertDialog(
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
                    }
                ) {
                    Text(
                        text = "Delete",
                        color = CrimsonRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmation = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (deleteRequiresPassword) {
        AlertDialog(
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
                    enabled = deletePassword.isNotEmpty()
                ) {
                    Text(
                        text = "Delete account",
                        color = CrimsonRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.clearDeletePasswordRequirement()
                        deletePassword = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showRenameDialog) {
        AlertDialog(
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
                    enabled = !accountActionInProgress && renameValue.isNotBlank()
                ) {
                    if (accountActionInProgress) {
                        CircularProgressIndicator(
                            color = PrimaryNavy,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = "Save",
                            color = PrimaryNavy,
                            fontWeight = FontWeight.Bold
                        )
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
                    enabled = !accountActionInProgress
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showPasswordDialog) {
        AlertDialog(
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
                        confirmPassword.isNotEmpty()
                ) {
                    if (accountActionInProgress) {
                        CircularProgressIndicator(
                            color = PrimaryNavy,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = "Update",
                            color = PrimaryNavy,
                            fontWeight = FontWeight.Bold
                        )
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
                    enabled = !accountActionInProgress
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AccountActionRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit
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
                tint = PrimaryNavy,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = title,
                color = TextPrimaryNavy,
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

private fun roleLabel(role: UserRole): String = when (role) {
    UserRole.ADMIN -> "Administrator"
    UserRole.RESIDENT -> "Resident"
}
