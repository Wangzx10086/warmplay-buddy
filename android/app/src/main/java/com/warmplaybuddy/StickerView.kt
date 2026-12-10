package com.warmplaybuddy

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.view.View
import com.caverock.androidsvg.SVG
import com.warmplaybuddy.domain.StickerCatalog
import com.warmplaybuddy.domain.StickerSelection
import java.util.concurrent.ConcurrentHashMap

class StickerView(context: Context) : View(context) {
    private var selection = StickerSelection()

    fun setSelection(value: StickerSelection) {
        if (selection == value) return
        selection = value
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        val saveCount = canvas.save()
        val scale = minOf(width / VIEW_SIZE, height / VIEW_SIZE)
        val left = (width - VIEW_SIZE * scale) / 2f
        val top = (height - VIEW_SIZE * scale) / 2f
        canvas.translate(left, top)
        canvas.scale(scale, scale)

        listOf(
            StickerCatalog.bodyAssetPath(selection),
            StickerCatalog.outfitAssetPath(selection),
            StickerCatalog.expressionAssetPath(selection),
            StickerCatalog.accessoryAssetPath(selection)
        ).forEach { path ->
            runCatching { loadSvg(path).renderToCanvas(canvas, VIEWPORT) }
        }

        canvas.restoreToCount(saveCount)
    }

    private fun loadSvg(path: String): SVG = svgCache.getOrPut(path) {
        SVG.getFromAsset(context.assets, path)
    }

    companion object {
        private const val VIEW_SIZE = 120f
        private val VIEWPORT = RectF(0f, 0f, VIEW_SIZE, VIEW_SIZE)
        private val svgCache = ConcurrentHashMap<String, SVG>()
    }
}
