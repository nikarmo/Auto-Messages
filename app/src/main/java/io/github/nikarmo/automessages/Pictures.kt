package io.github.nikarmo.automessages

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import io.github.nikarmo.automessages.core.Incoming
import io.github.nikarmo.automessages.data.Apps

/** Pictures of a message in the car: who writes, and the original icon of the app they write in. */
object Pictures {
    private const val SIZE = 256f

    /** The picture of a person or a group with the app's icon on it, or that icon alone when there is no picture. */
    fun of(context: Context, pkg: String, avatar: Icon?): Bitmap {
        val app = Apps.icon(context, pkg)
        val face = load(context, avatar)
        val bitmap = createBitmap(SIZE.toInt(), SIZE.toInt())
        val canvas = Canvas(bitmap)
        if (face == null) {
            canvas.circle(app, SIZE / 2, SIZE / 2, SIZE / 2)
            return bitmap
        }
        canvas.circle(face, SIZE / 2, SIZE / 2, SIZE / 2)
        // Inside the circle to which Android Auto crops the picture, and on the left, as it puts our own icon on the right.
        val badge = SIZE * 0.21f
        val x = SIZE / 2 - (SIZE / 2 - badge) * 0.7071f
        val y = SIZE - x
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawCircle(x, y, badge, ring)
        canvas.circle(app, x, y, badge * 0.88f)
        return bitmap
    }

    /** The app's own status bar icon, copied because another app's resource may not be readable for everyone who shows it. */
    fun small(context: Context, incoming: Incoming): Bitmap? {
        val icon = load(context, incoming.smallIcon) ?: return null
        val bitmap = createBitmap(96, 96)
        icon.setBounds(0, 0, 96, 96)
        icon.draw(Canvas(bitmap))
        return bitmap
    }

    private fun load(context: Context, icon: Icon?): Drawable? {
        val drawable = runCatching { icon?.loadDrawable(context) }.getOrNull() ?: return null
        // Pictures kept in graphics memory cannot be drawn into another one directly.
        val bitmap = (drawable as? BitmapDrawable)?.bitmap ?: return drawable
        return if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false).toDrawable(context.resources) else drawable
    }

    /** Fills the circle with the middle of the picture, without stretching it. */
    private fun Canvas.circle(drawable: Drawable, x: Float, y: Float, radius: Float) {
        val w = drawable.intrinsicWidth.coerceAtLeast(1).toFloat()
        val h = drawable.intrinsicHeight.coerceAtLeast(1).toFloat()
        val scale = 2 * radius / minOf(w, h)
        val halfW = w * scale / 2
        val halfH = h * scale / 2
        drawable.setBounds((x - halfW).toInt(), (y - halfH).toInt(), (x + halfW).toInt(), (y + halfH).toInt())
        // A mask and not a clip, whose edge would be jagged.
        val layer = saveLayer(x - radius, y - radius, x + radius, y + radius, null)
        drawable.draw(this)
        saveLayer(x - radius, y - radius, x + radius, y + radius, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        drawCircle(x, y, radius, Paint(Paint.ANTI_ALIAS_FLAG))
        restoreToCount(layer)
    }
}
