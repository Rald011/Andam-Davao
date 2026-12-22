package com.example.andamdavao.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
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
import com.example.andamdavao.R
import com.example.andamdavao.ui.theme.*

data class DetailedGuide(
    val title: String,
    val icon: ImageVector,
    val summary: String,
    val bulletPoints: List<String>
)

@Composable
fun GuidesScreen(onBackClicked: () -> Unit) {
    var expandedTitle by remember { mutableStateOf<String?>(null) }

    val guides = listOf(
        DetailedGuide(
            title = stringResource(R.string.guide_gobag_title),
            icon = Icons.Default.MedicalServices,
            summary = stringResource(R.string.guide_gobag_summary),
            bulletPoints = listOf(
                stringResource(R.string.guide_gobag_point_1),
                stringResource(R.string.guide_gobag_point_2),
                stringResource(R.string.guide_gobag_point_3),
                stringResource(R.string.guide_gobag_point_4),
                stringResource(R.string.guide_gobag_point_5),
                stringResource(R.string.guide_gobag_point_6)
            )
        ),
        DetailedGuide(
            title = stringResource(R.string.guide_flood_title),
            icon = Icons.Default.Water,
            summary = stringResource(R.string.guide_flood_summary),
            bulletPoints = listOf(
                stringResource(R.string.guide_flood_point_1),
                stringResource(R.string.guide_flood_point_2),
                stringResource(R.string.guide_flood_point_3),
                stringResource(R.string.guide_flood_point_4),
                stringResource(R.string.guide_flood_point_5)
            )
        ),
        DetailedGuide(
            title = stringResource(R.string.guide_earthquake_title),
            icon = Icons.Default.Home,
            summary = stringResource(R.string.guide_earthquake_summary),
            bulletPoints = listOf(
                stringResource(R.string.guide_earthquake_point_1),
                stringResource(R.string.guide_earthquake_point_2),
                stringResource(R.string.guide_earthquake_point_3),
                stringResource(R.string.guide_earthquake_point_4),
                stringResource(R.string.guide_earthquake_point_5)
            )
        ),
        DetailedGuide(
            title = stringResource(R.string.guide_typhoon_title),
            icon = Icons.Default.Air,
            summary = stringResource(R.string.guide_typhoon_summary),
            bulletPoints = listOf(
                stringResource(R.string.guide_typhoon_point_1),
                stringResource(R.string.guide_typhoon_point_2),
                stringResource(R.string.guide_typhoon_point_3),
                stringResource(R.string.guide_typhoon_point_4)
            )
        ),
        DetailedGuide(
            title = stringResource(R.string.guide_after_disaster_title),
            icon = Icons.Default.CheckCircle,
            summary = stringResource(R.string.guide_after_disaster_summary),
            bulletPoints = listOf(
                stringResource(R.string.guide_after_disaster_point_1),
                stringResource(R.string.guide_after_disaster_point_2),
                stringResource(R.string.guide_after_disaster_point_3),
                stringResource(R.string.guide_after_disaster_point_4)
            )
        )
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
                Spacer(modifier = Modifier.width(12.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = stringResource(R.string.guides_icon_description),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.guides_screen_title),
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
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.guides_banner_title),
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontSize = 18.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.guides_banner_subtitle),
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        }

                        Surface(
                            color = CrimsonRed,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(50.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.LocalHospital,
                                    contentDescription = null,
                                    tint = SurfaceWhite,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            }

            items(guides, key = { it.title }) { guide ->
                val isExpanded = expandedTitle == guide.title

                Card(
                    onClick = {
                        expandedTitle = if (isExpanded) null else guide.title
                    },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = guide.icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column {
                                    Text(
                                        text = guide.title,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = guide.summary,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp
                                    )
                                }
                            }

                            Icon(
                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (isExpanded) {
                                    stringResource(R.string.action_collapse)
                                } else {
                                    stringResource(R.string.action_expand)
                                },
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (isExpanded) {
                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            Spacer(modifier = Modifier.height(12.dp))

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                guide.bulletPoints.forEach { point ->
                                    Row(verticalAlignment = Alignment.Top) {
                                        Text(
                                            text = "• ",
                                            color = CrimsonRed,
                                            fontSize = 14.sp,
                                            lineHeight = 19.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = point,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 13.sp,
                                            lineHeight = 18.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
