package com.classagent.app.ui

import android.graphics.Canvas

/**
 * Clean minimal solid background with no decorative orbs or ribbons.
 */
class AmbientBackdropPainter(private val dark: Boolean) {
    fun draw(canvas: Canvas, width: Float, height: Float, density: Float) {
        if (width <= 0f || height <= 0f) return
        canvas.drawColor(if (dark) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt())
    }
}
