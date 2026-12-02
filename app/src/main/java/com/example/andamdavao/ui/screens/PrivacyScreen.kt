package com.example.andamdavao.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.andamdavao.ui.theme.*

@Composable
fun PrivacyScreen(onBackClicked: () -> Unit) {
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
                    text = "Privacy",
                    color = PrimaryNavy,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                PrivacyCard(
                    title = "Optional account",
                    body = "An account is optional. Evacuation maps, centers, alerts, hotlines, guides, weather, and notifications work without one."
                )
            }
            item {
                PrivacyCard(
                    title = "What we store",
                    body = "Email address: used only to sign in and reset your password. Firebase Authentication stores it.\n\nDisplay name: shown in the More tab.\n\nFavorites: the IDs of the evacuation centers you save."
                )
            }
            item {
                PrivacyCard(
                    title = "What we do not store",
                    body = "We do not store your phone number, home address, or location. Guests keep favorites only on this device."
                )
            }
            item {
                PrivacyCard(
                    title = "How it is used",
                    body = "An account is used only to sign you in and sync favorites. Your email is used only to sign in and reset your password. Your display name and favorites are stored to sync favorites across your devices. They are not used for advertising or shown publicly."
                )
            }
            item {
                PrivacyCard(
                    title = "Delete your account",
                    body = "Open the More tab, tap Delete account, and confirm. You can sign out at any time without deleting the account."
                )
            }
        }
    }
}

@Composable
private fun PrivacyCard(title: String, body: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = title,
                color = PrimaryNavy,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = body,
                color = TextPrimaryNavy,
                fontSize = 13.sp,
                lineHeight = 20.sp
            )
        }
    }
}
