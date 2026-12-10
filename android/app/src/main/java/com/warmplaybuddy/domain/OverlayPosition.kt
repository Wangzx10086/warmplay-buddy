package com.warmplaybuddy.domain

fun clampOverlayPosition(
    x: Float,
    y: Float,
    screenW: Int,
    screenH: Int,
    viewW: Int,
    viewH: Int
): Pair<Int, Int> =
    x.toInt().coerceIn(0, (screenW - viewW).coerceAtLeast(0)) to
        y.toInt().coerceIn(0, (screenH - viewH).coerceAtLeast(0))
