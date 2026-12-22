package com.example.andamdavao.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.example.andamdavao.BuildConfig
import com.example.andamdavao.R
import com.example.andamdavao.utils.findActivity

// TODO: replace with the real support address before release.
private const val SUPPORT_EMAIL = "andamdavao@gmail.com"

private data class FaqItem(val question: String, val answer: String)

@Composable
private fun faqItems(): List<FaqItem> = listOf(
    FaqItem(
        stringResource(R.string.faq_question_centers),
        stringResource(R.string.faq_answer_centers)
    ),
    FaqItem(
        stringResource(R.string.faq_question_favorites),
        stringResource(R.string.faq_answer_favorites)
    ),
    FaqItem(
        stringResource(R.string.faq_question_account),
        stringResource(R.string.faq_answer_account)
    ),
    FaqItem(
        stringResource(R.string.faq_question_account_actions),
        stringResource(R.string.faq_answer_account_actions)
    ),
    FaqItem(
        stringResource(R.string.faq_question_alerts),
        stringResource(R.string.faq_answer_alerts)
    ),
    FaqItem(
        stringResource(R.string.faq_question_wrong_location),
        stringResource(R.string.faq_answer_wrong_location)
    )
)

@Composable
private fun DarkStatusBarIcons() {
    val view = LocalView.current
    if (!view.isInEditMode) {
        val lightSystemBars = !isSystemInDarkTheme()
        DisposableEffect(view, lightSystemBars) {
            val activity = view.context.findActivity()
            if (activity == null) {
                onDispose { }
            } else {
                val window = activity.window
                val controller = WindowCompat.getInsetsController(window, view)
                val previousLightStatusBars = controller.isAppearanceLightStatusBars
                controller.isAppearanceLightStatusBars = lightSystemBars
                onDispose { controller.isAppearanceLightStatusBars = previousLightStatusBars }
            }
        }
    }
}

@Composable
private fun InfoTopBar(title: String, onBackClicked: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBackClicked) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 20.sp,
            lineHeight = 27.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun InfoCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content
    )
}

@Composable
fun AboutScreen(
    onBackClicked: () -> Unit,
    onPrivacyClicked: () -> Unit
) {
    DarkStatusBarIcons()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        InfoTopBar(stringResource(R.string.about_title), onBackClicked)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InfoCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.ic_andam_logo),
                        contentDescription = stringResource(R.string.logo_content_description),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(stringResource(R.string.app_name), color = MaterialTheme.colorScheme.onSurface, fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
                        Text(
                            stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            lineHeight = 19.sp
                        )
                    }
                }
            }
            InfoCard {
                Text(stringResource(R.string.about_section_about), color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(R.string.about_description),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                    lineHeight = 19.sp
                )
            }
            InfoCard {
                Text(stringResource(R.string.about_section_sign_in_required), color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(R.string.about_sign_in_description),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                    lineHeight = 19.sp
                )
            }
            // TODO: add data sources and credits here.
            InfoCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPrivacyClicked() }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.privacy_policy),
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(">", color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp, lineHeight = 24.sp)
                }
            }
        }
    }
}

@Composable
private fun FaqRow(item: FaqItem) {
    var expanded by remember { mutableStateOf(false) }
    val stateDescriptionText = stringResource(
        if (expanded) R.string.state_expanded else R.string.state_collapsed
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = item.question
                stateDescription = stateDescriptionText
            }
            .clickable(role = Role.Button) { expanded = !expanded }
            .padding(vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                item.question,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(if (expanded) "−" else "+", color = MaterialTheme.colorScheme.onSurface, fontSize = 20.sp, lineHeight = 27.sp)
        }
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            Text(item.answer, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, lineHeight = 19.sp)
        }
    }
}

@Composable
fun HelpSupportScreen(onBackClicked: () -> Unit) {
    DarkStatusBarIcons()
    val context = LocalContext.current
    val helpSupportEmailSubject = stringResource(R.string.help_support_email_subject)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        InfoTopBar(stringResource(R.string.help_title), onBackClicked)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InfoCard {
                Text(stringResource(R.string.help_faq_title), color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
                faqItems().forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    FaqRow(item)
                }
            }
            InfoCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val intent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("mailto:$SUPPORT_EMAIL")
                                putExtra(
                                    Intent.EXTRA_SUBJECT,
                                    helpSupportEmailSubject
                                )
                            }
                            try {
                                context.startActivity(intent)
                            } catch (e: ActivityNotFoundException) {
                                // No email app installed.
                            }
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.help_contact_us),
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(">", color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp, lineHeight = 24.sp)
                }
            }
        }
    }
}
