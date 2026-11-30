package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.PoliceThemeColors

object ContactActionsHelper {

    /**
     * Normalizes Sri Lankan & international phone numbers to digits suitable for wa.me links.
     * - "0771234567" -> "94771234567"
     * - "+94 77 123 4567" -> "94771234567"
     * - "771234567" -> "94771234567"
     * - "0094771234567" -> "94771234567"
     */
    fun normalizeWhatsAppDigits(rawPhone: String): String {
        var digits = rawPhone.filter { it.isDigit() }
        if (digits.isBlank()) return ""
        if (digits.startsWith("00") && digits.length > 4) {
            digits = digits.drop(2)
        }
        digits = when {
            digits.length == 10 && digits.startsWith("0") -> "94" + digits.drop(1)
            digits.length == 9 && (digits.startsWith("7") || digits.startsWith("1") || digits.startsWith("2") ||
                digits.startsWith("3") || digits.startsWith("4") || digits.startsWith("5") ||
                digits.startsWith("6") || digits.startsWith("8") || digits.startsWith("9")) -> "94$digits"
            else -> digits
        }
        return if (digits.length >= 7) digits else ""
    }

    fun buildWhatsAppUrl(rawPhone: String): String? {
        val digits = normalizeWhatsAppDigits(rawPhone)
        return if (digits.isNotBlank()) "https://wa.me/$digits" else null
    }

    fun dialPhone(context: Context, rawPhone: String): Boolean {
        val cleaned = rawPhone.trim()
        if (cleaned.isBlank()) return false
        return try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            Toast.makeText(context, "දුරකථන ඇමතුම විවෘත කළ නොහැක", Toast.LENGTH_SHORT).show()
            false
        }
    }

    fun openWhatsAppCallOrChat(context: Context, rawPhone: String): Boolean {
        val url = buildWhatsAppUrl(rawPhone)
        if (url == null) {
            Toast.makeText(context, "වලංගු දුරකථන අංකයක් නොමැත", Toast.LENGTH_SHORT).show()
            return false
        }
        val uri = Uri.parse(url)
        val packagesToTry = listOf("com.whatsapp", "com.whatsapp.w4b")
        for (pkg in packagesToTry) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    setPackage(pkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return true
            } catch (_: Exception) {
                // Try next package or fallback
            }
        }
        return try {
            val fallback = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
            true
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "WhatsApp ස්ථාපනය කර නොමැත — සාමාන්‍ය ඇමතුම විවෘත කෙරේ",
                Toast.LENGTH_SHORT
            ).show()
            dialPhone(context, rawPhone)
        }
    }
}

@Composable
fun PhoneActionButtons(
    phoneNumber: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    testTagPrefix: String = "contact"
) {
    val cleanPhone = phoneNumber.trim()
    if (cleanPhone.isBlank()) return
    val context = LocalContext.current
    val waGreen = PoliceThemeColors.whatsappGreen
    val dialColor = PoliceThemeColors.blueText

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (compact) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(dialColor.copy(alpha = 0.14f))
                    .clickable { ContactActionsHelper.dialPhone(context, cleanPhone) }
                    .testTag("${testTagPrefix}_dial_btn"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Call,
                    contentDescription = "ඇමතුම ($cleanPhone)",
                    tint = dialColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(waGreen.copy(alpha = 0.16f))
                    .clickable { ContactActionsHelper.openWhatsAppCallOrChat(context, cleanPhone) }
                    .testTag("${testTagPrefix}_whatsapp_btn"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Forum,
                    contentDescription = "WhatsApp ඇමතුම ($cleanPhone)",
                    tint = waGreen,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            Surface(
                onClick = { ContactActionsHelper.dialPhone(context, cleanPhone) },
                shape = RoundedCornerShape(12.dp),
                color = dialColor.copy(alpha = 0.14f),
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .testTag("${testTagPrefix}_dial_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Call,
                        contentDescription = null,
                        tint = dialColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Call",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = dialColor
                    )
                }
            }

            Surface(
                onClick = { ContactActionsHelper.openWhatsAppCallOrChat(context, cleanPhone) },
                shape = RoundedCornerShape(12.dp),
                color = waGreen,
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .testTag("${testTagPrefix}_whatsapp_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Forum,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "WhatsApp",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}
