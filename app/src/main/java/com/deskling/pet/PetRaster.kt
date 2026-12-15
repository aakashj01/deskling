package com.deskling.pet

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.ceil
import kotlin.math.max

/**
 * Paints the pet on the CPU into one reused bitmap, then shows that bitmap.
 *
 * The pet is dozens of soft, curved shapes that are rebuilt every frame. Drawn straight on the
 * GPU, the walking pose went with the render thread running out of memory after hours on a desk
 * (Android 12 crash reports: allocation failures while drawing triangulated paths). CPU drawing
 * keeps nothing from one frame to the next, and the GPU only sees one picture of a fixed size.
 */
internal class PetRaster {
    private var bitmap: Bitmap? = null
    private var image: ImageBitmap? = null
    private var canvas: Canvas? = null
    private val scope = CanvasDrawScope()

    fun <T> paint(into: DrawScope, block: DrawScope.() -> T): T? {
        val w = ceil(into.size.width).toInt()
        val h = ceil(into.size.height).toInt()
        if (w <= 0 || h <= 0) return null
        // The pet reaches past its box: hats and hops above, the shadow below, the tail to the
        // sides. Measured across every species, stage, pose and hat: at most 0.29 of the box height
        // above, 0.11 below, 0.89 either side of the centre. The margins leave a little to spare.
        val padX = max(0, ceil(0.92f * h - w / 2f).toInt())
        val padTop = ceil(0.32f * h).toInt()
        val padBottom = ceil(0.14f * h).toInt()
        val bw = w + 2 * padX
        val bh = h + padTop + padBottom
        val bmp = bitmap?.takeIf { it.width == bw && it.height == bh && !it.isRecycled }
            ?: Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888).also {
                bitmap = it
                image = it.asImageBitmap()
                canvas = Canvas(image!!)
            }
        bmp.eraseColor(android.graphics.Color.TRANSPARENT)
        var result: T? = null
        scope.draw(into, into.layoutDirection, canvas!!, Size(bw.toFloat(), bh.toFloat())) {
            inset(padX.toFloat(), padTop.toFloat(), bw - padX - into.size.width, bh - padTop - into.size.height) { result = block() }
        }
        into.drawImage(image!!, topLeft = Offset(-padX.toFloat(), -padTop.toFloat()))
        return result
    }
}
