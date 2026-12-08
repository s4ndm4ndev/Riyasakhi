package com.rhythmcoders.riyasakhi.ui.theme

import androidx.compose.ui.graphics.Color

val Brand = Color(0xFF0B6E4F)
val BrandDark = Color(0xFF7FD9B4)

// Traffic-light status colours. Always pair with an icon + text, never colour alone.
data class StatusColors(val ok: Color, val dueSoon: Color, val overdue: Color)

val LightStatusColors = StatusColors(
    ok = Color(0xFF166534),
    dueSoon = Color(0xFF8A5A00),
    overdue = Color(0xFFB3261E),
)

val DarkStatusColors = StatusColors(
    ok = Color(0xFF6FD98B),
    dueSoon = Color(0xFFFFC04D),
    overdue = Color(0xFFFFB4AB),
)
