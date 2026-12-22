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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.andamdavao.R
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
    onHotlinesClicked: () -> Unit,
    onGuidesClicked: () -> Unit,
    onFavoritesClicked: () -> Unit,
    onEmergencyContactsClicked: () -> Unit,
    onNotificationSettingsClicked: () -> Unit,
    onSettingsClicked: () -> Unit,
    onAboutClicked: () -> Unit = {},
    onHelpClicked: () -> Unit = {},
    viewModel: AppViewModel = viewModel()
) {
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val authMessage by viewModel.authMessage.collectAsStateWithLifecycle()
    val signedIn = authState as? AuthState.SignedIn

    val hotlinesTitle = stringResource(R.string.more_option_hotlines)
    val guidesTitle = stringResource(R.string.more_option_guides)
    val favoritesTitle = stringResource(R.string.more_option_favorites)
    val contactsTitle = stringResource(R.string.more_option_contacts)
    val notificationSettingsTitle = stringResource(R.string.more_option_notification_settings)
    val aboutTitle = stringResource(R.string.more_option_about)
    val settingsTitle = stringResource(R.string.more_option_settings)
    val helpTitle = stringResource(R.string.more_option_help)

    val options = remember(
        onHotlinesClicked,
        onGuidesClicked,
        onFavoritesClicked,
        onEmergencyContactsClicked,
        onNotificationSettingsClicked,
        onSettingsClicked,
        onAboutClicked,
        onHelpClicked,
        hotlinesTitle,
        guidesTitle,
        favoritesTitle,
        contactsTitle,
        notificationSettingsTitle,
        aboutTitle,
        settingsTitle,
        helpTitle
    ) {
        listOf(
            MoreOption(hotlinesTitle, Icons.Default.Phone) { onHotlinesClicked() },
            MoreOption(guidesTitle, Icons.Default.VerifiedUser) { onGuidesClicked() },
            MoreOption(favoritesTitle, Icons.Default.Favorite) { onFavoritesClicked() },
            MoreOption(contactsTitle, Icons.Default.ContactPhone) { onEmergencyContactsClicked() },
            MoreOption(notificationSettingsTitle, Icons.Default.Notifications) { onNotificationSettingsClicked() },
            MoreOption(aboutTitle, Icons.Default.Info) { onAboutClicked() },
            MoreOption(settingsTitle, Icons.Default.Settings) { onSettingsClicked() },
            MoreOption(helpTitle, Icons.Default.Help) { onHelpClicked() }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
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
                        color = MaterialTheme.colorScheme.surface,
                        shape = CircleShape,
                        shadowElevation = 4.dp,
                        modifier = Modifier.size(72.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = if (signedIn != null) {
                                    stringResource(R.string.more_profile_description, signedIn.displayName)
                                } else {
                                    stringResource(R.string.more_guest_profile_description)
                                },
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = signedIn?.displayName ?: stringResource(R.string.more_guest_name),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = signedIn?.let { roleLabel(it.role) } ?: stringResource(R.string.more_signed_out),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )

                    if (authMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = authMessage.orEmpty(),
                            color = RoyalBlue,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Text(
                                        text = option.title,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = stringResource(R.string.action_open),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (index < options.size - 1) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                if (signedIn != null) {
                    OutlinedButton(
                        onClick = { viewModel.signOut() },
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_sign_out),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

}

@Composable
private fun roleLabel(role: UserRole): String = when (role) {
    UserRole.ADMIN -> stringResource(R.string.more_role_admin)
    UserRole.RESIDENT -> stringResource(R.string.more_role_resident)
}
