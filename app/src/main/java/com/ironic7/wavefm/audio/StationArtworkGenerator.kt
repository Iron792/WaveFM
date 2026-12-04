package com.ironic7.wavefm.audio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.createBitmap
import java.io.ByteArrayOutputStream
import java.util.Locale

@Immutable
data class GenrePalette(
    val gradientStartArgb: Int,
    val gradientEndArgb: Int,
    val accentArgb: Int,
    val ambientTopColor: Color,
    val cardTopColor: Color,
    val cardBottomColor: Color,
    val accentColor: Color,
    val lightAccentColor: Color,
)

/**
 * Generates crisp, zero-bloat square notification artwork using Android Canvas
 * and provides matching ambient palettes per Indian radio genre for the Compose UI.
 */
object StationArtworkGenerator {

    private val artworkCache = LruCache<String, ByteArray>(12)

    private val bollywoodPalette = GenrePalette(
        gradientStartArgb = 0xFF7B1F38.toInt(),
        gradientEndArgb = 0xFF1F0911.toInt(),
        accentArgb = 0xFFFF758F.toInt(),
        ambientTopColor = Color(0xFF4B1525),
        cardTopColor = Color(0xFF5D1A2E),
        cardBottomColor = Color(0xFF1E0B12),
        accentColor = Color(0xFFFF758F),
        lightAccentColor = Color(0xFFB51B4C),
    )

    private val indiePalette = GenrePalette(
        gradientStartArgb = 0xFF392885.toInt(),
        gradientEndArgb = 0xFF110C29.toInt(),
        accentArgb = 0xFF9EA6FF.toInt(),
        ambientTopColor = Color(0xFF281D5A),
        cardTopColor = Color(0xFF332472),
        cardBottomColor = Color(0xFF120D28),
        accentColor = Color(0xFF9EA6FF),
        lightAccentColor = Color(0xFF4737B0),
    )

    private val retroPalette = GenrePalette(
        gradientStartArgb = 0xFF7D4312.toInt(),
        gradientEndArgb = 0xFF211105.toInt(),
        accentArgb = 0xFFFFB86B.toInt(),
        ambientTopColor = Color(0xFF4A280C),
        cardTopColor = Color(0xFF5E3310),
        cardBottomColor = Color(0xFF1D1006),
        accentColor = Color(0xFFFFB86B),
        lightAccentColor = Color(0xFFA8540A),
    )

    private val newsPalette = GenrePalette(
        gradientStartArgb = 0xFF154778.toInt(),
        gradientEndArgb = 0xFF071626.toInt(),
        accentArgb = 0xFF6BC0FF.toInt(),
        ambientTopColor = Color(0xFF0F3152),
        cardTopColor = Color(0xFF16416B),
        cardBottomColor = Color(0xFF0A1929),
        accentColor = Color(0xFF6BC0FF),
        lightAccentColor = Color(0xFF0E5CA8),
    )

    private val regionalPalette = GenrePalette(
        gradientStartArgb = 0xFF0E5E4E.toInt(),
        gradientEndArgb = 0xFF061E19.toInt(),
        accentArgb = 0xFF5CE3BE.toInt(),
        ambientTopColor = Color(0xFF0C3E34),
        cardTopColor = Color(0xFF115244),
        cardBottomColor = Color(0xFF081F1B),
        accentColor = Color(0xFF5CE3BE),
        lightAccentColor = Color(0xFF0C6B57),
    )

    private val devotionalPalette = GenrePalette(
        gradientStartArgb = 0xFF8C3E0B.toInt(),
        gradientEndArgb = 0xFF241004.toInt(),
        accentArgb = 0xFFFFA954.toInt(),
        ambientTopColor = Color(0xFF522508),
        cardTopColor = Color(0xFF682F0B),
        cardBottomColor = Color(0xFF200F05),
        accentColor = Color(0xFFFFA954),
        lightAccentColor = Color(0xFFB84C07),
    )

    private val chillPalette = GenrePalette(
        gradientStartArgb = 0xFF115263.toInt(),
        gradientEndArgb = 0xFF061A20.toInt(),
        accentArgb = 0xFF5CD9ED.toInt(),
        ambientTopColor = Color(0xFF0D3844),
        cardTopColor = Color(0xFF124959),
        cardBottomColor = Color(0xFF081C22),
        accentColor = Color(0xFF5CD9ED),
        lightAccentColor = Color(0xFF0C6478),
    )

    private val offlineFmPalette = GenrePalette(
        gradientStartArgb = 0xFF7A2A14.toInt(),
        gradientEndArgb = 0xFF200B05.toInt(),
        accentArgb = 0xFFFF7A52.toInt(),
        ambientTopColor = Color(0xFF471A0C),
        cardTopColor = Color(0xFF592110),
        cardBottomColor = Color(0xFF1C0C07),
        accentColor = Color(0xFFFF7A52),
        lightAccentColor = Color(0xFFB83914),
    )

    fun paletteForGenre(genre: String?, isOfflineFm: Boolean = false): GenrePalette {
        if (isOfflineFm) return offlineFmPalette
        return when (genre?.lowercase(Locale.US)) {
            "bollywood" -> bollywoodPalette
            "indie" -> indiePalette
            "retro" -> retroPalette
            "news" -> newsPalette
            "regional" -> regionalPalette
            "devotional" -> devotionalPalette
            "chill" -> chillPalette
            else -> bollywoodPalette
        }
    }

    fun generateArtworkPngBytes(
        frequencyLabel: String,
        genre: String,
        stationName: String,
    ): ByteArray {
        val cacheKey = "${frequencyLabel}_${genre.lowercase(Locale.US)}"
        artworkCache.get(cacheKey)?.let { return it }

        val size = 384
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val palette = paletteForGenre(genre)

        // Rich tonal gradient background so Android MediaStyle extracts a vibrant palette
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                size.toFloat(),
                size.toFloat(),
                palette.gradientStartArgb,
                palette.gradientEndArgb,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

        // Subtle concentric acoustic wave arcs
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = palette.accentArgb
            alpha = 42
            strokeWidth = 3f
        }
        val cx = size / 2f
        val cy = size * 0.44f
        canvas.drawCircle(cx, cy, 118f, arcPaint)
        arcPaint.alpha = 26
        canvas.drawCircle(cx, cy, 158f, arcPaint)

        // Genre pill badge at top
        val genreText = genre.uppercase(Locale.US)
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accentArgb
            textSize = 22f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.14f
        }
        val badgeWidth = badgeTextPaint.measureText(genreText) + 42f
        val badgeRect = RectF(cx - badgeWidth / 2f, 44f, cx + badgeWidth / 2f, 84f)
        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x33FFFFFF
        }
        canvas.drawRoundRect(badgeRect, 20f, 20f, badgeBgPaint)
        canvas.drawText(genreText, cx, 71f, badgeTextPaint)

        // Bold tabular frequency numeral centerpiece (e.g., "98.3")
        val freqPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 104f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(frequencyLabel, cx, cy + 36f, freqPaint)

        // MHz unit caption
        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accentArgb
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.18f
        }
        canvas.drawText("FM • MHz", cx, cy + 78f, unitPaint)

        // Subtle FM scale tick bars along bottom edge
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x55FFFFFF
            strokeWidth = 3f
            strokeCap = Paint.Cap.ROUND
        }
        val startX = 48f
        val endX = size - 48f
        val tickCount = 21
        val stepX = (endX - startX) / (tickCount - 1)
        val baseY = size - 44f
        for (i in 0 until tickCount) {
            val x = startX + i * stepX
            val isMajor = i % 5 == 0
            val h = if (isMajor) 24f else 12f
            tickPaint.color = if (i == tickCount / 2) palette.accentArgb else 0x55FFFFFF
            tickPaint.strokeWidth = if (i == tickCount / 2) 5f else 2.5f
            canvas.drawLine(x, baseY - h, x, baseY, tickPaint)
        }

        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        bitmap.recycle()
        val bytes = stream.toByteArray()
        artworkCache.put(cacheKey, bytes)
        return bytes
    }
}
