package com.example.andamdavao.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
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

    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }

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
}

private fun roleLabel(role: UserRole): String = when (role) {
    UserRole.ADMIN -> "Administrator"
    UserRole.RESIDENT -> "Resident"
}
