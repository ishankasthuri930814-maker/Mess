package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.ui.theme.BadgeGold
import com.example.ui.theme.BadgeGoldBright
import com.example.ui.theme.PoliceNavyDark
import com.example.ui.theme.PoliceNavyPrimary

@Composable
fun AuthPortalScreen(
    isDarkTheme: Boolean = false,
    onSelectDarkMode: (Boolean) -> Unit = {},
    onSelectOIC: () -> Unit,
    onSelectAdminBranch: () -> Unit,
    onSelectOfficer: () -> Unit,
    onSecretMasterTap: () -> Unit = {}
) {
    var shieldTapCount by remember { mutableIntStateOf(0) }
    var lastShieldTapMs by remember { mutableLongStateOf(0L) }
    var entranceVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entranceVisible = true }

    val shieldPulseTransition = rememberInfiniteTransition(label = "portal_shield_pulse")
    val shieldGlowScale by shieldPulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shield_glow_scale"
    )

    val overlayBrush = if (isDarkTheme) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xDC050B16),
                Color(0xCC0C234B),
                Color(0xF5050B16)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xEDF1F5FA),
                Color(0xDDDCE8FC),
                Color(0xF5F1F5FA)
            )
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Atmospheric Backdrop Image
        Image(
            painter = painterResource(id = R.drawable.img_portal_bg),
            contentDescription = "Sri Lanka Police Portal Backdrop",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Adaptive Scrim Overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(overlayBrush)
        )

        // Main Scrollable Portal Selection
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(modifier = Modifier.height(54.dp))

            // Police Shield Emblem (Discreet 7-tap Master Control secret spot)
            val shieldInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(90.dp)
                    .scale(shieldGlowScale)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(BadgeGoldBright, PoliceNavyDark)
                        )
                    )
                    .border(2.5.dp, BadgeGoldBright.copy(alpha = 0.9f), CircleShape)
                    .clickable(
                        interactionSource = shieldInteraction,
                        indication = null
                    ) {
                        val now = System.currentTimeMillis()
                        shieldTapCount = if (now - lastShieldTapMs <= 4000L) shieldTapCount + 1 else 1
                        lastShieldTapMs = now
                        if (shieldTapCount >= 7) {
                            shieldTapCount = 0
                            onSecretMasterTap()
                        }
                    }
                    .testTag("portal_secret_shield"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(48.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "All In One Police",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (isDarkTheme) Color.White else PoliceNavyDark,
                textAlign = TextAlign.Center
            )

            Text(
                text = "ශ්‍රී ලංකා පොලීසිය",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (isDarkTheme) BadgeGoldBright else Color(0xFFB45309),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isDarkTheme) Color.Black.copy(alpha = 0.42f) else PoliceNavyPrimary.copy(alpha = 0.12f),
                border = if (isDarkTheme) null else BorderStroke(1.dp, PoliceNavyPrimary.copy(alpha = 0.25f))
            ) {
                Text(
                    text = "කරුණාකර ඔබගේ පිවිසුම් අංශය තෝරන්න",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    color = if (isDarkTheme) Color.White.copy(alpha = 0.95f) else PoliceNavyDark,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            AnimatedVisibility(
                visible = entranceVisible,
                enter = fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 5 }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // 1. OIC Chief Portal (Royal Gold-Indigo)
                    PortalRoleCard(
                        title = "ස්ථානාධිපති පිවිසුම",
                        subtitle = "OIC Chief Portal",
                        description = "අනන්‍ය OIC අංකය, පාලන අංශ රහස් අංකය, නිලධාරීන් කළමනාකරණය, සංවාද කුටිය හා සජීවී සිතියම",
                        icon = Icons.Default.Security,
                        gradient = if (isDarkTheme) {
                            Brush.horizontalGradient(listOf(Color(0xFF0A162E), Color(0xFF1E3A8A)))
                        } else {
                            Brush.horizontalGradient(listOf(Color(0xFF15306B), Color(0xFF2563EB)))
                        },
                        borderColor = BadgeGoldBright,
                        accentColor = BadgeGoldBright,
                        onClick = onSelectOIC,
                        modifier = Modifier.testTag("portal_oic_card")
                    )

                    // 2. Administration Branch Portal (Emerald-Teal)
                    PortalRoleCard(
                        title = "පාලන අංශය පිවිසුම",
                        subtitle = "Administration Branch Portal",
                        description = "රාජකාරි යෙදවීම (උපසේවා/මුරසංචාර), ඉදිරි දින රාජකාරි ලේඛනය, දැනුම්දීම් සහ මෙස් ආහාර වාර්තා",
                        icon = Icons.Default.AdminPanelSettings,
                        gradient = if (isDarkTheme) {
                            Brush.horizontalGradient(listOf(Color(0xFF064E3B), Color(0xFF047857)))
                        } else {
                            Brush.horizontalGradient(listOf(Color(0xFF047857), Color(0xFF0D9488)))
                        },
                        borderColor = Color(0xFF34D399),
                        accentColor = Color(0xFFA7F3D0),
                        onClick = onSelectAdminBranch,
                        modifier = Modifier.testTag("portal_admin_card")
                    )

                    // 3. Police Officer Portal (Vibrant Cobalt-Azure)
                    PortalRoleCard(
                        title = "පොලිස් නිලධාරී පිවිසුම",
                        subtitle = "Police Officer Portal",
                        description = "පැවරුණු රාජකාරි, මෙස් ආහාර, ගමන් සටහන්, කණ්ඩායම් රාජකාරි, සංවාද කුටිය සහ සජීවී GPS",
                        icon = Icons.Default.Person,
                        gradient = if (isDarkTheme) {
                            Brush.horizontalGradient(listOf(Color(0xFF1E40AF), Color(0xFF0284C7)))
                        } else {
                            Brush.horizontalGradient(listOf(Color(0xFF0284C7), Color(0xFF2563EB)))
                        },
                        borderColor = Color(0xFF7DD3FC),
                        accentColor = Color(0xFFE0F2FE),
                        onClick = onSelectOfficer,
                        modifier = Modifier.testTag("portal_officer_card")
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }

        // Corner Light / Dark Theme Switcher - declared LAST with zIndex(20f)
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = if (isDarkTheme) Color(0xF01E293B) else Color(0xF8FFFFFF),
            border = BorderStroke(1.5.dp, BadgeGold.copy(alpha = 0.85f)),
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .zIndex(20f)
                .statusBarsPadding()
                .padding(top = 10.dp, end = 14.dp)
                .testTag("portal_theme_toggle_pill")
        ) {
            Row(
                modifier = Modifier.padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ThemeOptionChip(
                    label = "දිවා",
                    icon = Icons.Default.LightMode,
                    selected = !isDarkTheme,
                    isDarkSurface = isDarkTheme,
                    onClick = { onSelectDarkMode(false) },
                    modifier = Modifier.testTag("portal_light_mode_btn")
                )
                ThemeOptionChip(
                    label = "රාත්‍රී",
                    icon = Icons.Default.DarkMode,
                    selected = isDarkTheme,
                    isDarkSurface = isDarkTheme,
                    onClick = { onSelectDarkMode(true) },
                    modifier = Modifier.testTag("portal_dark_mode_btn")
                )
            }
        }
    }
}

@Composable
private fun ThemeOptionChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    isDarkSurface: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentColor = when {
        selected -> PoliceNavyDark
        isDarkSurface -> Color.White.copy(alpha = 0.9f)
        else -> PoliceNavyDark.copy(alpha = 0.8f)
    }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (selected) BadgeGoldBright else Color.Transparent,
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(22.dp))
            .semantics { this.selected = selected }
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
        }
    }
}

@Composable
private fun PortalRoleCard(
    title: String,
    subtitle: String,
    description: String,
    icon: ImageVector,
    gradient: Brush,
    borderColor: Color,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1.0f,
        animationSpec = tween(durationMillis = 120),
        label = "portal_card_press_scale"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .heightIn(min = 116.dp)
            .clickable(interactionSource = interactionSource, indication = LocalIndication.current) { onClick() },
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.8.dp, borderColor.copy(alpha = 0.85f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradient)
                .padding(horizontal = 18.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .border(1.5.dp, accentColor.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(34.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = description,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.92f),
                    lineHeight = 16.sp
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = null,
                tint = accentColor.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
