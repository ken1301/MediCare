package com.example.medicare.core.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

@Composable
fun MediCareAvatar(
    avatarUrl: String?,
    displayName: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val normalizedUrl = avatarUrl?.trim()?.takeIf { it.isNotEmpty() }
    var showFallback by remember(normalizedUrl) { mutableStateOf(normalizedUrl == null) }
    val initial = displayName.trim().firstOrNull()?.uppercase() ?: "?"

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xFFE2E8F0)),
        contentAlignment = Alignment.Center,
    ) {
        if (normalizedUrl != null && !showFallback) {
            AsyncImage(
                model = normalizedUrl,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onError = { showFallback = true },
            )
        } else {
            Text(
                text = initial,
                color = Color(0xFF1D4ED8),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
