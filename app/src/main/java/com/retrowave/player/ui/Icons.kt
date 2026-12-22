package com.retrowave.player.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import com.retrowave.player.R
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class Ic {
    SEARCH, MORE, CLOCK, CHECKBOX, SORT, MOON, SHIRT, CUT, EYE_OFF, GEAR, REFRESH,
    QUEUE, NOTE, PLAYLIST, PLAY, PAUSE, NEXT, PREV, BACK, CLOSE, PLUS, CHECK, TRASH, EQ,
    ORDER, SHUFFLE, REPEAT_ONE, VOLUME, KNIGHT, HEART, HEART_BORDER, EYE, FOLDER,
}

/** Все иконки нарисованы кодом, поэтому их цвет можно менять в настройках. */
@Composable
fun RIcon(kind: Ic, tint: Color, size: Dp = 24.dp) {
    when (kind) {
        Ic.GEAR -> Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(size), tint = tint)
        Ic.REFRESH -> Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(size), tint = tint)
        Ic.HEART -> Icon(Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(size), tint = tint)
        Ic.HEART_BORDER -> Icon(Icons.Default.FavoriteBorder, contentDescription = null, modifier = Modifier.size(size), tint = tint)
        Ic.KNIGHT -> Image(
            painter = painterResource(R.drawable.ic_knight),
            contentDescription = null,
            modifier = Modifier.size(size),
            colorFilter = ColorFilter.tint(tint),
        )
        Ic.EYE -> Canvas(Modifier.size(size)) {
            val s = this.size.width
            val line = Stroke(width = s * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val eye = Path().apply {
                moveTo(s * 0.08f, s * 0.5f)
                quadraticBezierTo(s * 0.5f, s * 0.08f, s * 0.92f, s * 0.5f)
                quadraticBezierTo(s * 0.5f, s * 0.92f, s * 0.08f, s * 0.5f)
                close()
            }
            drawPath(eye, tint, style = line)
            drawCircle(tint, radius = s * 0.13f, center = Offset(s * 0.5f, s * 0.5f))
        }
        Ic.FOLDER -> Canvas(Modifier.size(size)) {
            val s = this.size.width
            val line = Stroke(width = s * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val folder = Path().apply {
                moveTo(s * 0.1f, s * 0.22f)
                lineTo(s * 0.4f, s * 0.22f)
                lineTo(s * 0.5f, s * 0.34f)
                lineTo(s * 0.9f, s * 0.34f)
                lineTo(s * 0.9f, s * 0.8f)
                lineTo(s * 0.1f, s * 0.8f)
                close()
            }
            drawPath(folder, tint, style = line)
        }
        else -> Canvas(Modifier.size(size)) { drawIc(kind, tint) }
    }
}

private fun DrawScope.drawIc(kind: Ic, c: Color) {
    val s = size.width
    val sw = s * 0.09f
    val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

    fun o(x: Float, y: Float) = Offset(x * s, y * s)

    fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
        drawLine(c, o(x1, y1), o(x2, y2), strokeWidth = sw, cap = StrokeCap.Round)

    fun poly(vararg p: Float, close: Boolean = false): Path = Path().apply {
        moveTo(p[0] * s, p[1] * s)
        var i = 2
        while (i < p.size) {
            lineTo(p[i] * s, p[i + 1] * s)
            i += 2
        }
        if (close) close()
    }

    when (kind) {
        Ic.SEARCH -> {
            drawCircle(c, radius = s * 0.26f, center = o(0.43f, 0.43f), style = stroke)
            line(0.62f, 0.62f, 0.86f, 0.86f)
        }
        Ic.MORE -> {
            drawCircle(c, radius = s * 0.075f, center = o(0.5f, 0.2f))
            drawCircle(c, radius = s * 0.075f, center = o(0.5f, 0.5f))
            drawCircle(c, radius = s * 0.075f, center = o(0.5f, 0.8f))
        }
        Ic.CLOCK -> {
            drawCircle(c, radius = s * 0.38f, center = o(0.5f, 0.5f), style = stroke)
            line(0.5f, 0.5f, 0.5f, 0.27f)
            line(0.5f, 0.5f, 0.67f, 0.6f)
        }
        Ic.CHECKBOX -> {
            drawRoundRect(
                c,
                topLeft = o(0.14f, 0.22f),
                size = Size(s * 0.64f, s * 0.64f),
                cornerRadius = CornerRadius(s * 0.1f),
                style = stroke,
            )
            drawPath(poly(0.3f, 0.5f, 0.46f, 0.66f, 0.84f, 0.2f), c, style = stroke)
        }
        Ic.SORT -> {
            line(0.18f, 0.28f, 0.86f, 0.28f)
            line(0.18f, 0.5f, 0.68f, 0.5f)
            line(0.18f, 0.72f, 0.5f, 0.72f)
        }
        Ic.MOON -> {
            val a = Path().apply { addOval(Rect(center = o(0.5f, 0.5f), radius = s * 0.38f)) }
            val b = Path().apply { addOval(Rect(center = o(0.68f, 0.36f), radius = s * 0.32f)) }
            drawPath(Path.combine(PathOperation.Difference, a, b), c)
        }
        Ic.SHIRT -> {
            drawPath(
                poly(
                    0.08f, 0.3f, 0.32f, 0.14f, 0.4f, 0.14f, 0.5f, 0.26f, 0.6f, 0.14f, 0.68f, 0.14f,
                    0.92f, 0.3f, 0.82f, 0.46f, 0.72f, 0.38f, 0.72f, 0.86f, 0.28f, 0.86f, 0.28f, 0.38f,
                    0.18f, 0.46f,
                    close = true,
                ),
                c,
            )
        }
        Ic.CUT -> {
            line(0.1f, 0.28f, 0.56f, 0.28f)
            line(0.1f, 0.5f, 0.46f, 0.5f)
            line(0.1f, 0.72f, 0.46f, 0.72f)
            line(0.62f, 0.52f, 0.9f, 0.82f)
            line(0.9f, 0.52f, 0.62f, 0.82f)
        }
        Ic.EYE_OFF -> {
            drawPath(
                poly(0.08f, 0.5f, 0.3f, 0.3f, 0.7f, 0.3f, 0.92f, 0.5f, 0.7f, 0.7f, 0.3f, 0.7f, close = true),
                c,
                style = stroke,
            )
            drawCircle(c, radius = s * 0.11f, center = o(0.5f, 0.5f))
            line(0.16f, 0.88f, 0.84f, 0.12f)
        }
        Ic.QUEUE -> {
            line(0.1f, 0.26f, 0.6f, 0.26f)
            line(0.1f, 0.48f, 0.6f, 0.48f)
            line(0.1f, 0.7f, 0.38f, 0.7f)
            drawPath(poly(0.62f, 0.56f, 0.62f, 0.9f, 0.92f, 0.73f, close = true), c)
        }
        Ic.NOTE -> {
            drawCircle(c, radius = s * 0.15f, center = o(0.33f, 0.74f))
            drawRect(c, topLeft = o(0.44f, 0.18f), size = Size(s * 0.09f, s * 0.58f))
            drawPath(poly(0.44f, 0.18f, 0.8f, 0.3f, 0.8f, 0.48f, 0.44f, 0.36f, close = true), c)
        }
        Ic.PLAYLIST -> {
            drawCircle(c, radius = s * 0.38f, center = o(0.5f, 0.5f), style = stroke)
            drawPath(poly(0.42f, 0.34f, 0.66f, 0.5f, 0.42f, 0.66f, close = true), c)
        }
        Ic.PLAY -> drawPath(poly(0.28f, 0.16f, 0.28f, 0.84f, 0.86f, 0.5f, close = true), c)
        Ic.PAUSE -> {
            drawRect(c, topLeft = o(0.22f, 0.16f), size = Size(s * 0.19f, s * 0.68f))
            drawRect(c, topLeft = o(0.59f, 0.16f), size = Size(s * 0.19f, s * 0.68f))
        }
        Ic.NEXT -> {
            drawPath(poly(0.16f, 0.2f, 0.16f, 0.8f, 0.66f, 0.5f, close = true), c)
            drawRect(c, topLeft = o(0.72f, 0.2f), size = Size(s * 0.12f, s * 0.6f))
        }
        Ic.PREV -> {
            drawPath(poly(0.84f, 0.2f, 0.84f, 0.8f, 0.34f, 0.5f, close = true), c)
            drawRect(c, topLeft = o(0.16f, 0.2f), size = Size(s * 0.12f, s * 0.6f))
        }
        Ic.BACK -> {
            line(0.84f, 0.5f, 0.2f, 0.5f)
            drawPath(poly(0.46f, 0.24f, 0.2f, 0.5f, 0.46f, 0.76f), c, style = stroke)
        }
        Ic.CLOSE -> {
            line(0.24f, 0.24f, 0.76f, 0.76f)
            line(0.76f, 0.24f, 0.24f, 0.76f)
        }
        Ic.PLUS -> {
            line(0.5f, 0.2f, 0.5f, 0.8f)
            line(0.2f, 0.5f, 0.8f, 0.5f)
        }
        Ic.CHECK -> drawPath(poly(0.2f, 0.52f, 0.42f, 0.74f, 0.82f, 0.28f), c, style = stroke)
        Ic.TRASH -> {
            line(0.2f, 0.28f, 0.8f, 0.28f)
            drawPath(poly(0.4f, 0.28f, 0.4f, 0.16f, 0.6f, 0.16f, 0.6f, 0.28f), c, style = stroke)
            drawRoundRect(
                c,
                topLeft = o(0.27f, 0.34f),
                size = Size(s * 0.46f, s * 0.52f),
                cornerRadius = CornerRadius(s * 0.06f),
                style = stroke,
            )
            line(0.43f, 0.46f, 0.43f, 0.74f)
            line(0.57f, 0.46f, 0.57f, 0.74f)
        }
        Ic.ORDER -> {
            line(0.12f, 0.28f, 0.72f, 0.28f)
            line(0.12f, 0.48f, 0.72f, 0.48f)
            line(0.12f, 0.68f, 0.42f, 0.68f)
            line(0.52f, 0.78f, 0.88f, 0.78f)
            drawPath(poly(0.76f, 0.66f, 0.88f, 0.78f, 0.76f, 0.9f), c, style = stroke)
        }
        Ic.SHUFFLE -> {
            drawPath(poly(0.12f, 0.28f, 0.34f, 0.28f, 0.66f, 0.72f, 0.82f, 0.72f), c, style = stroke)
            drawPath(poly(0.12f, 0.72f, 0.34f, 0.72f, 0.45f, 0.57f), c, style = stroke)
            drawPath(poly(0.55f, 0.43f, 0.66f, 0.28f, 0.82f, 0.28f), c, style = stroke)
            drawPath(poly(0.72f, 0.6f, 0.86f, 0.72f, 0.72f, 0.84f), c, style = stroke)
            drawPath(poly(0.72f, 0.16f, 0.86f, 0.28f, 0.72f, 0.4f), c, style = stroke)
        }
        Ic.REPEAT_ONE -> {
            drawRoundRect(
                c,
                topLeft = o(0.12f, 0.26f),
                size = Size(s * 0.76f, s * 0.48f),
                cornerRadius = CornerRadius(s * 0.14f),
                style = stroke,
            )
            drawPath(poly(0.66f, 0.12f, 0.8f, 0.26f, 0.66f, 0.4f, close = true), c)
            line(0.5f, 0.38f, 0.5f, 0.62f)
            line(0.43f, 0.44f, 0.5f, 0.38f)
        }
        Ic.VOLUME -> {
            drawPath(poly(0.12f, 0.4f, 0.28f, 0.4f, 0.5f, 0.2f, 0.5f, 0.8f, 0.28f, 0.6f, 0.12f, 0.6f, close = true), c)
            drawPath(poly(0.62f, 0.38f, 0.72f, 0.5f, 0.62f, 0.62f), c, style = stroke)
            drawPath(poly(0.72f, 0.26f, 0.88f, 0.5f, 0.72f, 0.74f), c, style = stroke)
        }
        Ic.EQ -> {
            line(0.22f, 0.14f, 0.22f, 0.86f)
            line(0.5f, 0.14f, 0.5f, 0.86f)
            line(0.78f, 0.14f, 0.78f, 0.86f)
            drawCircle(c, radius = s * 0.1f, center = o(0.22f, 0.62f))
            drawCircle(c, radius = s * 0.1f, center = o(0.5f, 0.34f))
            drawCircle(c, radius = s * 0.1f, center = o(0.78f, 0.52f))
        }
        else -> Unit
    }
}
