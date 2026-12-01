package com.example.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun EmailPasswordAuthSection(
    isDarkCard: Boolean,
    isLoadingExternal: Boolean,
    onLoadingChange: (Boolean) -> Unit,
    onErrorChange: (String?) -> Unit,
    onAuthSuccess: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var emailOrUsername by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isCreateAccount by remember { mutableStateOf(false) }

    val textColor = if (isDarkCard) Color.White else PoliceNavyDark
    val labelColor = if (isDarkCard) Color(0xFFCBD5E1) else Color(0xFF64748B)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Divider(
            color = if (isDarkCard) Color.White.copy(alpha = 0.2f) else Color.LightGray,
            thickness = 1.dp,
            modifier = Modifier.padding(vertical = 4.dp)
        )

        val headerText = if (isCreateAccount) "නව ගිණුමක් සකසන්න" else "විද්‍යුත් තැපෑල / පරිශීලක නාමයෙන් පිවිසෙන්න"
        Text(
            text = headerText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = textColor
        )

        OutlinedTextField(
            value = emailOrUsername,
            onValueChange = { emailOrUsername = it; onErrorChange(null) },
            label = { Text("Email හෝ Username", color = if (isDarkCard) Color(0xFFE2E8F0) else Color(0xFF334155)) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = if (isDarkCard) Color(0xFF1E293B) else Color(0xFFF1F5F9),
                unfocusedContainerColor = if (isDarkCard) Color(0xFF0F172A) else Color(0xFFF8FAFC),
                focusedBorderColor = if (isDarkCard) BadgeGoldBright else PoliceNavyPrimary,
                unfocusedBorderColor = if (isDarkCard) Color(0xFF475569) else Color(0xFFCBD5E1),
                focusedTextColor = if (isDarkCard) Color.White else Color.Black,
                unfocusedTextColor = if (isDarkCard) Color.White else Color.Black,
                focusedLabelColor = if (isDarkCard) BadgeGoldBright else PoliceNavyPrimary,
                unfocusedLabelColor = if (isDarkCard) Color(0xFFCBD5E1) else Color(0xFF475569)
            ),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = password,
            onValueChange = { password = it; onErrorChange(null) },
            label = { Text("මුරපදය (Password)", color = if (isDarkCard) Color(0xFFE2E8F0) else Color(0xFF334155)) },
            singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                TextButton(onClick = { showPassword = !showPassword }) {
                    val toggleLabel = if (showPassword) "සඟවන්න" else "පෙන්වන්න"
                    Text(toggleLabel, fontSize = 11.sp, color = if (isDarkCard) BadgeGoldBright else PoliceNavyPrimary)
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = if (isDarkCard) Color(0xFF1E293B) else Color(0xFFF1F5F9),
                unfocusedContainerColor = if (isDarkCard) Color(0xFF0F172A) else Color(0xFFF8FAFC),
                focusedBorderColor = if (isDarkCard) BadgeGoldBright else PoliceNavyPrimary,
                unfocusedBorderColor = if (isDarkCard) Color(0xFF475569) else Color(0xFFCBD5E1),
                focusedTextColor = if (isDarkCard) Color.White else Color.Black,
                unfocusedTextColor = if (isDarkCard) Color.White else Color.Black,
                focusedLabelColor = if (isDarkCard) BadgeGoldBright else PoliceNavyPrimary,
                unfocusedLabelColor = if (isDarkCard) Color(0xFFCBD5E1) else Color(0xFF475569)
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                val rawEmail = emailOrUsername.trim()
                if (rawEmail.isEmpty() || password.isEmpty()) {
                    onErrorChange("කරුණාකර Email සහ Password ඇතුළත් කරන්න.")
                    return@Button
                }
                val loginEmail = when {
                    rawEmail.contains("@") -> rawEmail
                    rawEmail.equals("OIC1", ignoreCase = true) -> "oic1@police.lk"
                    rawEmail.equals("OIC", ignoreCase = true) -> "oic@police.lk"
                    rawEmail.equals("ADMIN", ignoreCase = true) -> "admin@police.lk"
                    else -> "$rawEmail@police.lk"
                }
                if (password.length < 6) {
                    onErrorChange("මුරපදය අවම වශයෙන් අක්ෂර 6ක් විය යුතුය.")
                    return@Button
                }

                onLoadingChange(true)
                onErrorChange(null)

                coroutineScope.launch {
                    try {
                        if (isCreateAccount) {
                            Firebase.auth.createUserWithEmailAndPassword(loginEmail, password).await()
                        } else {
                            Firebase.auth.signInWithEmailAndPassword(loginEmail, password).await()
                        }
                        onLoadingChange(false)
                        onAuthSuccess()
                    } catch (e: Exception) {
                        onLoadingChange(false)
                        onErrorChange("පිවිසීමේ දෝෂයකි: ${e.localizedMessage ?: "Login failed"}")
                    }
                }
            },
            enabled = !isLoadingExternal,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isDarkCard) BadgeGoldBright else PoliceNavyPrimary,
                contentColor = if (isDarkCard) PoliceNavyDark else Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            val buttonText = if (isCreateAccount) "ගිණුම සාදා පිවිසෙන්න" else "ඊමේල් මගින් පිවිසෙන්න"
            Text(
                text = buttonText,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val promptText = if (isCreateAccount) "දැනටමත් ගිණුමක් තිබේද?" else "ගිණුමක් නොමැතිද?"
            Text(
                text = promptText,
                fontSize = 12.sp,
                color = labelColor
            )
            TextButton(onClick = { isCreateAccount = !isCreateAccount }) {
                val actionText = if (isCreateAccount) "පිවිසෙන්න" else "නව ගිණුමක් සාදන්න"
                Text(
                    text = actionText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isDarkCard) BadgeGoldBright else PoliceNavyPrimary
                )
            }
        }
    }
}
