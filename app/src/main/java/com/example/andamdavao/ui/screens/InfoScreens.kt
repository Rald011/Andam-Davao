package com.example.andamdavao.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import com.example.andamdavao.ui.theme.*
import com.example.andamdavao.utils.findActivity

// TODO: replace with the real support address before release.
private const val SUPPORT_EMAIL = "andamdavao@gmail.com"

private data class FaqItem(val question: String, val answer: String)

private val faqItems = listOf(
    FaqItem(
        "How do I find an evacuation center?",
        "Use the Map tab to see centers around you, or open the centers list to browse them. Tap a center to see its details."
    ),
    FaqItem(
        "How do I save favorites?",
        "Tap the heart on a center card, the map card, or the detail screen. Open Favorites from More to see them. If you sign in, your favorites are kept with your account."
    ),
    FaqItem(
        "Do I need an account?",
        "No. The map, centers, alerts, hotlines, guides, weather, and notifications all work without one."
    ),
    FaqItem(
        "How do I rename, change my password, or delete my account?",
        "Open More, then Settings, then the Account section. You need to be signed in."
    ),
    FaqItem(
        "How do I choose which alerts I get?",
        "Open More, then Notification Settings. You can turn each alert type and vibration on or off."
    ),
    FaqItem(
        "How do I report a wrong location?",
        "Tap Contact us below and tell us the center's name and what is wrong."
    )
)

@Composable
private fun DarkStatusBarIcons() {
    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(view) {
            val activity = view.context.findActivity()
            if (activity == null) {
                onDispose { }
            } else {
                val window = activity.window
                val controller = WindowCompat.getInsetsController(window, view)
                val previousLightStatusBars = controller.isAppearanceLightStatusBars
                controller.isAppearanceLightStatusBars = true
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
            .background(SurfaceWhite)
            .statusBarsPadding()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBackClicked) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = PrimaryNavy
            )
        }
        Text(
            text = title,
            color = PrimaryNavy,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun InfoCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceWhite, RoundedCornerShape(16.dp))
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
            .background(LightGrayBackground)
    ) {
        InfoTopBar("About Andam Davao", onBackClicked)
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
                        contentDescription = "Andam Davao logo",
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text("Andam Davao", color = PrimaryNavy, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("Version ${BuildConfig.VERSION_NAME}", color = TextPrimaryNavy, fontSize = 14.sp)
                    }
                }
            }
            InfoCard {
                Text("About the app", color = PrimaryNavy, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Andam Davao helps Davao City residents find evacuation centers, view alerts, call emergency hotlines, and read preparedness guides.",
                    color = TextPrimaryNavy,
                    fontSize = 14.sp
                )
            }
            InfoCard {
                Text("Sign in required", color = PrimaryNavy, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Sign in with email or Google to use Andam Davao. Your account keeps favorites and emergency contacts in sync.",
                    color = TextPrimaryNavy,
                    fontSize = 14.sp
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
                        "Privacy Policy",
                        modifier = Modifier.weight(1f),
                        color = PrimaryNavy,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(">", color = PrimaryNavy, fontSize = 18.sp)
                }
            }
        }
    }
}

@Composable
private fun FaqRow(item: FaqItem) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = item.question
                stateDescription = if (expanded) "Expanded" else "Collapsed"
            }
            .clickable(role = Role.Button) { expanded = !expanded }
            .padding(vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                item.question,
                modifier = Modifier.weight(1f),
                color = PrimaryNavy,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(if (expanded) "−" else "+", color = PrimaryNavy, fontSize = 20.sp)
        }
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            Text(item.answer, color = TextPrimaryNavy, fontSize = 14.sp)
        }
    }
}

@Composable
fun HelpSupportScreen(onBackClicked: () -> Unit) {
    DarkStatusBarIcons()
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LightGrayBackground)
    ) {
        InfoTopBar("Help & Support", onBackClicked)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InfoCard {
                Text("Frequently asked questions", color = PrimaryNavy, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                faqItems.forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider(color = DividerGray)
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
                                putExtra(Intent.EXTRA_SUBJECT, "Andam Davao support")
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
                        "Contact us",
                        modifier = Modifier.weight(1f),
                        color = PrimaryNavy,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(">", color = PrimaryNavy, fontSize = 18.sp)
                }
            }
        }
    }
}
