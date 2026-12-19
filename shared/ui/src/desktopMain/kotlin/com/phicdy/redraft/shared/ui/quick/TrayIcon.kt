package com.phicdy.redraft.shared.ui.quick

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Menu bar / tray icon: a rounded square in the app's purple with two lines of text and a pen
 * stroke. Coloured rather than black so it stays visible on both light and dark menu bars.
 */
val RedraftTrayIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "RedraftTray",
        defaultWidth = 22.dp,
        defaultHeight = 22.dp,
        viewportWidth = 22f,
        viewportHeight = 22f,
    ).apply {
        path(fill = SolidColor(Color(0xFF6750A4))) {
            moveTo(5f, 1f)
            horizontalLineTo(17f)
            arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 21f, y1 = 5f)
            verticalLineTo(17f)
            arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 17f, y1 = 21f)
            horizontalLineTo(5f)
            arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 1f, y1 = 17f)
            verticalLineTo(5f)
            arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 5f, y1 = 1f)
            close()
        }
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(6f, 8f)
            horizontalLineTo(16f)
            moveTo(6f, 12f)
            horizontalLineTo(11f)
            moveTo(10f, 16.5f)
            lineTo(16.5f, 10f)
        }
    }.build()
}
