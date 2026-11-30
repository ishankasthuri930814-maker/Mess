package com.example.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DutyActiveGreen
import com.example.ui.theme.PoliceNavyPrimary
import com.example.ui.theme.VibrantAmber
import com.example.ui.theme.VibrantCyan
import com.example.ui.theme.VibrantIndigo
import com.example.ui.theme.VibrantPink
import com.example.ui.theme.VibrantPurple
import com.example.ui.theme.VibrantTeal
import com.example.util.ProfilePhotoUtils
import kotlin.math.abs

private val AVATAR_GRADIENTS = listOf(
    listOf(Color(0xFF1D4ED8), VibrantIndigo),
    listOf(VibrantTeal, Color(0xFF059669)),
    listOf(VibrantPurple, VibrantPink),
    listOf(VibrantCyan, Color(0xFF2563EB)),
    listOf(PoliceNavyPrimary, Color(0xFF334155)),
    listOf(VibrantAmber, Color(0xFFEA580C))
)

@Composable
fun UserAvatar(
    photoBase64: String?,
    displayName: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    showOnlineDot: Boolean = false,
    onlineDotColor: Color = DutyActiveGreen,
    showEditBadge: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val bitmap = remember(photoBase64) {
        ProfilePhotoUtils.decodeBase64ToBitmap(photoBase64)
    }
    val initials = remember(displayName) {
        val parts = displayName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "P"
        }
    }
    val gradient = remember(displayName) {
        val idx = abs(displayName.hashCode()) % AVATAR_GRADIENTS.size
        Brush.linearGradient(AVATAR_GRADIENTS[idx])
    }

    Box(
        modifier = modifier
            .size(size)
            .let { if (onClick != null) it.clickable { onClick() } else it },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .then(
                    if (borderColor != null) {
                        Modifier.border(2.dp, borderColor, CircleShape)
                    } else {
                        Modifier
                    }
                )
                .background(gradient),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "$displayName ඡායාරූපය",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = initials,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = (size.value * 0.36f).coerceIn(11f, 28f).sp
                )
            }
        }

        if (showOnlineDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size * 0.28f).coerceAtLeast(10.dp))
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .background(onlineDotColor)
            )
        }

        if (showEditBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
                    .size((size * 0.34f).coerceAtLeast(22.dp))
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AddAPhoto,
                    contentDescription = "ඡායාරූපය වෙනස් කරන්න",
                    tint = Color.White,
                    modifier = Modifier.size((size * 0.18f).coerceAtLeast(12.dp))
                )
            }
        }
    }
}
