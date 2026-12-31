package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object VaultIcons {

    val Collections: ImageVector by lazy {
        materialPathIcon("Collections") {
            moveTo(20f, 2f)
            horizontalLineTo(8f)
            curveTo(6.9f, 2f, 6f, 2.9f, 6f, 4f)
            verticalLineTo(16f)
            curveTo(6f, 17.1f, 6.9f, 18f, 8f, 18f)
            horizontalLineTo(20f)
            curveTo(21.1f, 18f, 22f, 17.1f, 22f, 16f)
            verticalLineTo(4f)
            curveTo(22f, 2.9f, 21.1f, 2f, 20f, 2f)
            close()
            moveTo(20f, 12f)
            lineTo(17.5f, 10.5f)
            lineTo(15f, 12f)
            verticalLineTo(4f)
            horizontalLineTo(20f)
            verticalLineTo(12f)
            close()
            moveTo(4f, 6f)
            horizontalLineTo(2f)
            verticalLineTo(20f)
            curveTo(2f, 21.1f, 2.9f, 22f, 4f, 22f)
            horizontalLineTo(18f)
            verticalLineTo(20f)
            horizontalLineTo(4f)
            verticalLineTo(6f)
            close()
        }
    }

    val Scanner: ImageVector by lazy {
        materialPathIcon("Scanner") {
            moveTo(7f, 3f)
            horizontalLineTo(4f)
            curveTo(3.45f, 3f, 3f, 3.45f, 3f, 4f)
            verticalLineTo(7f)
            horizontalLineTo(5f)
            verticalLineTo(5f)
            horizontalLineTo(7f)
            verticalLineTo(3f)
            close()
            moveTo(17f, 3f)
            verticalLineTo(5f)
            horizontalLineTo(19f)
            verticalLineTo(7f)
            horizontalLineTo(21f)
            verticalLineTo(4f)
            curveTo(21f, 3.45f, 20.55f, 3f, 20f, 3f)
            horizontalLineTo(17f)
            close()
            moveTo(5f, 17f)
            horizontalLineTo(3f)
            verticalLineTo(20f)
            curveTo(3f, 20.55f, 3.45f, 21f, 4f, 21f)
            horizontalLineTo(7f)
            verticalLineTo(19f)
            horizontalLineTo(5f)
            verticalLineTo(17f)
            close()
            moveTo(19f, 19f)
            horizontalLineTo(17f)
            verticalLineTo(21f)
            horizontalLineTo(20f)
            curveTo(20.55f, 21f, 21f, 20.55f, 21f, 20f)
            verticalLineTo(17f)
            horizontalLineTo(19f)
            verticalLineTo(19f)
            close()
            moveTo(7f, 7f)
            horizontalLineTo(17f)
            verticalLineTo(17f)
            horizontalLineTo(7f)
            verticalLineTo(7f)
            close()
            moveTo(9f, 9f)
            verticalLineTo(15f)
            horizontalLineTo(15f)
            verticalLineTo(9f)
            horizontalLineTo(9f)
            close()
        }
    }

    val ShowChart: ImageVector by lazy {
        materialPathIcon("ShowChart") {
            moveTo(3.5f, 18.49f)
            lineTo(9.5f, 12.48f)
            lineTo(13.5f, 16.48f)
            lineTo(22f, 6.92f)
            lineTo(20.59f, 5.51f)
            lineTo(13.5f, 13.48f)
            lineTo(9.5f, 9.48f)
            lineTo(2f, 16.99f)
            close()
        }
    }

    val Palette: ImageVector by lazy {
        materialPathIcon("Palette") {
            moveTo(12f, 3f)
            curveTo(7.03f, 3f, 3f, 7.03f, 3f, 12f)
            curveTo(3f, 16.97f, 7.03f, 21f, 12f, 21f)
            curveTo(12.83f, 21f, 13.5f, 20.33f, 13.5f, 19.5f)
            curveTo(13.5f, 19.11f, 13.35f, 18.76f, 13.11f, 18.49f)
            curveTo(12.88f, 18.23f, 12.73f, 17.88f, 12.73f, 17.5f)
            curveTo(12.73f, 16.67f, 13.4f, 16f, 14.23f, 16f)
            horizontalLineTo(16f)
            curveTo(18.76f, 16f, 21f, 13.76f, 21f, 11f)
            curveTo(21f, 6.58f, 16.97f, 3f, 12f, 3f)
            close()
            moveTo(6.5f, 12f)
            curveTo(5.67f, 12f, 5f, 11.33f, 5f, 10.5f)
            curveTo(5f, 9.67f, 5.67f, 9f, 6.5f, 9f)
            curveTo(7.33f, 9f, 8f, 9.67f, 8f, 10.5f)
            curveTo(8f, 11.33f, 7.33f, 12f, 6.5f, 12f)
            close()
            moveTo(9.5f, 8f)
            curveTo(8.67f, 8f, 8f, 7.33f, 8f, 6.5f)
            curveTo(8f, 5.67f, 8.67f, 5f, 9.5f, 5f)
            curveTo(10.33f, 5f, 11f, 5.67f, 11f, 6.5f)
            curveTo(11f, 7.33f, 10.33f, 8f, 9.5f, 8f)
            close()
            moveTo(14.5f, 8f)
            curveTo(13.67f, 8f, 13f, 7.33f, 13f, 6.5f)
            curveTo(13f, 5.67f, 13.67f, 5f, 14.5f, 5f)
            curveTo(15.33f, 5f, 16f, 5.67f, 16f, 6.5f)
            curveTo(16f, 7.33f, 15.33f, 8f, 14.5f, 8f)
            close()
            moveTo(17.5f, 12f)
            curveTo(16.67f, 12f, 16f, 11.33f, 16f, 10.5f)
            curveTo(16f, 9.67f, 16.67f, 9f, 17.5f, 9f)
            curveTo(18.33f, 9f, 19f, 9.67f, 19f, 10.5f)
            curveTo(19f, 11.33f, 18.33f, 12f, 17.5f, 12f)
            close()
        }
    }

    val Remove: ImageVector by lazy {
        materialPathIcon("Remove") {
            moveTo(19f, 13f)
            horizontalLineTo(5f)
            verticalLineTo(11f)
            horizontalLineTo(19f)
            verticalLineTo(13f)
            close()
        }
    }

    val CameraAlt: ImageVector by lazy {
        materialPathIcon("CameraAlt") {
            moveTo(9f, 2f)
            lineTo(7.17f, 4f)
            horizontalLineTo(4f)
            curveTo(2.9f, 4f, 2f, 4.9f, 2f, 6f)
            verticalLineTo(18f)
            curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f)
            horizontalLineTo(20f)
            curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f)
            verticalLineTo(6f)
            curveTo(22f, 4.9f, 21.1f, 4f, 20f, 4f)
            horizontalLineTo(16.83f)
            lineTo(15f, 2f)
            horizontalLineTo(9f)
            close()
            moveTo(12f, 17f)
            curveTo(9.24f, 17f, 7f, 14.76f, 7f, 12f)
            curveTo(7f, 9.24f, 9.24f, 7f, 12f, 7f)
            curveTo(14.76f, 7f, 17f, 9.24f, 17f, 12f)
            curveTo(17f, 14.76f, 14.76f, 17f, 12f, 17f)
            close()
        }
    }

    val Bolt: ImageVector by lazy {
        materialPathIcon("Bolt") {
            moveTo(11f, 21f)
            horizontalLineTo(10f)
            lineTo(11f, 14f)
            horizontalLineTo(7.5f)
            curveTo(6.92f, 14f, 6.67f, 13.38f, 6.99f, 12.91f)
            lineTo(13f, 3f)
            horizontalLineTo(14f)
            lineTo(13f, 10f)
            horizontalLineTo(16.5f)
            curveTo(17.08f, 10f, 17.33f, 10.62f, 17.01f, 11.09f)
            lineTo(11f, 21f)
            close()
        }
    }

    val FlashOn: ImageVector by lazy {
        materialPathIcon("FlashOn") {
            moveTo(7f, 2f)
            verticalLineTo(13f)
            horizontalLineTo(10f)
            verticalLineTo(22f)
            lineTo(17f, 10f)
            horizontalLineTo(13f)
            lineTo(17f, 2f)
            close()
        }
    }

    val FlashOff: ImageVector by lazy {
        materialPathIcon("FlashOff") {
            moveTo(3.27f, 3f)
            lineTo(2f, 4.27f)
            lineTo(7f, 9.27f)
            verticalLineTo(13f)
            horizontalLineTo(10f)
            verticalLineTo(22f)
            lineTo(13.58f, 15.86f)
            lineTo(17.73f, 20f)
            lineTo(19f, 18.73f)
            lineTo(3.27f, 3f)
            close()
            moveTo(17f, 10f)
            horizontalLineTo(13f)
            lineTo(17f, 2f)
            horizontalLineTo(7f)
            verticalLineTo(4.18f)
            lineTo(15.46f, 12.64f)
            lineTo(17f, 10f)
            close()
        }
    }

    val Upload: ImageVector by lazy {
        materialPathIcon("Upload") {
            moveTo(9f, 16f)
            horizontalLineTo(15f)
            verticalLineTo(10f)
            horizontalLineTo(19f)
            lineTo(12f, 3f)
            lineTo(5f, 10f)
            horizontalLineTo(9f)
            verticalLineTo(16f)
            close()
            moveTo(5f, 18f)
            horizontalLineTo(19f)
            verticalLineTo(20f)
            horizontalLineTo(5f)
            verticalLineTo(18f)
            close()
        }
    }

    val Science: ImageVector by lazy {
        materialPathIcon("Science") {
            moveTo(13f, 11.33f)
            lineTo(18f, 18f)
            horizontalLineTo(6f)
            lineToRelative(5f, -6.67f)
            verticalLineTo(6f)
            horizontalLineToRelative(2f)
            verticalLineTo(11.33f)
            close()
            moveTo(15.96f, 4f)
            horizontalLineTo(8.04f)
            curveTo(7.62f, 4f, 7.39f, 4.48f, 7.65f, 4.81f)
            lineTo(9f, 6.5f)
            verticalLineToRelative(4.17f)
            lineTo(3.2f, 18.4f)
            curveTo(2.71f, 19.06f, 3.18f, 20f, 4f, 20f)
            horizontalLineToRelative(16f)
            curveToRelative(0.82f, 0f, 1.29f, -0.94f, 0.8f, -1.6f)
            lineTo(15f, 10.67f)
            verticalLineTo(6.5f)
            lineToRelative(1.35f, -1.69f)
            curveTo(16.61f, 4.48f, 16.38f, 4f, 15.96f, 4f)
            close()
        }
    }

    val Download: ImageVector by lazy {
        materialPathIcon("Download") {
            moveTo(19f, 9f)
            horizontalLineTo(15f)
            verticalLineTo(3f)
            horizontalLineTo(9f)
            verticalLineTo(9f)
            horizontalLineTo(5f)
            lineTo(12f, 16f)
            lineTo(19f, 9f)
            close()
            moveTo(5f, 18f)
            verticalLineTo(20f)
            horizontalLineTo(19f)
            verticalLineTo(18f)
            horizontalLineTo(5f)
            close()
        }
    }

    val GridView: ImageVector by lazy {
        materialPathIcon("GridView") {
            moveTo(3f, 3f)
            verticalLineTo(11f)
            horizontalLineTo(11f)
            verticalLineTo(3f)
            horizontalLineTo(3f)
            close()
            moveTo(9f, 9f)
            horizontalLineTo(5f)
            verticalLineTo(5f)
            horizontalLineTo(9f)
            verticalLineTo(9f)
            close()
            moveTo(3f, 13f)
            verticalLineTo(21f)
            horizontalLineTo(11f)
            verticalLineTo(13f)
            horizontalLineTo(3f)
            close()
            moveTo(9f, 19f)
            horizontalLineTo(5f)
            verticalLineTo(15f)
            horizontalLineTo(9f)
            verticalLineTo(19f)
            close()
            moveTo(13f, 3f)
            verticalLineTo(11f)
            horizontalLineTo(21f)
            verticalLineTo(3f)
            horizontalLineTo(13f)
            close()
            moveTo(19f, 9f)
            horizontalLineTo(15f)
            verticalLineTo(5f)
            horizontalLineTo(19f)
            verticalLineTo(9f)
            close()
            moveTo(13f, 13f)
            verticalLineTo(21f)
            horizontalLineTo(21f)
            verticalLineTo(13f)
            horizontalLineTo(13f)
            close()
            moveTo(19f, 19f)
            horizontalLineTo(15f)
            verticalLineTo(15f)
            horizontalLineTo(19f)
            verticalLineTo(19f)
            close()
        }
    }

    val CheckCircle: ImageVector by lazy {
        materialPathIcon("CheckCircle") {
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            curveTo(2f, 17.52f, 6.48f, 22f, 12f, 22f)
            curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            curveTo(22f, 6.48f, 17.52f, 2f, 12f, 2f)
            close()
            moveTo(10f, 17f)
            lineTo(5f, 12f)
            lineTo(6.41f, 10.59f)
            lineTo(10f, 14.17f)
            lineTo(17.59f, 6.58f)
            lineTo(19f, 8f)
            lineTo(10f, 17f)
            close()
        }
    }

    val ExpandMore: ImageVector by lazy {
        materialPathIcon("ExpandMore") {
            moveTo(16.59f, 8.59f)
            lineTo(12f, 13.17f)
            lineTo(7.41f, 8.59f)
            lineTo(6f, 10f)
            lineTo(12f, 16f)
            lineTo(18f, 10f)
            close()
        }
    }

    val ExpandLess: ImageVector by lazy {
        materialPathIcon("ExpandLess") {
            moveTo(12f, 8f)
            lineTo(6f, 14f)
            lineTo(7.41f, 15.41f)
            lineTo(12f, 10.83f)
            lineTo(16.59f, 15.41f)
            lineTo(18f, 14f)
            close()
        }
    }

    val SystemUpdateAlt: ImageVector by lazy {
        materialPathIcon("SystemUpdateAlt") {
            moveTo(12f, 16.5f)
            lineTo(16f, 12.5f)
            horizontalLineTo(13f)
            verticalLineTo(3.5f)
            horizontalLineTo(11f)
            verticalLineTo(12.5f)
            horizontalLineTo(8f)
            lineTo(12f, 16.5f)
            close()
            moveTo(21f, 3.5f)
            horizontalLineTo(15f)
            verticalLineTo(5.49f)
            horizontalLineTo(21f)
            verticalLineTo(19.52f)
            horizontalLineTo(3f)
            verticalLineTo(5.49f)
            horizontalLineTo(9f)
            verticalLineTo(3.5f)
            horizontalLineTo(3f)
            curveTo(1.9f, 3.5f, 1f, 4.4f, 1f, 5.5f)
            verticalLineTo(19.5f)
            curveTo(1f, 20.6f, 1.9f, 21.5f, 3f, 21.5f)
            horizontalLineTo(21f)
            curveTo(22.1f, 21.5f, 23f, 20.6f, 23f, 19.5f)
            verticalLineTo(5.5f)
            curveTo(23f, 4.4f, 22.1f, 3.5f, 21f, 3.5f)
            close()
        }
    }

    val DeleteOutlined: ImageVector by lazy {
        ImageVector.Builder(
            name = "DeleteOutlined",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.EvenOdd
            ) {
                moveTo(7f, 21f)
                curveTo(6.175f, 21f, 5.469f, 20.706f, 4.881f, 20.119f)
                curveTo(4.294f, 19.531f, 4f, 18.825f, 4f, 18f)
                verticalLineTo(6f)
                horizontalLineTo(3f)
                verticalLineTo(4f)
                horizontalLineTo(8f)
                verticalLineTo(3f)
                horizontalLineTo(16f)
                verticalLineTo(4f)
                horizontalLineTo(21f)
                verticalLineTo(6f)
                horizontalLineTo(20f)
                verticalLineTo(18f)
                curveTo(20f, 18.825f, 19.706f, 19.531f, 19.119f, 20.119f)
                curveTo(18.531f, 20.706f, 17.825f, 21f, 17f, 21f)
                horizontalLineTo(7f)
                close()
                moveTo(17f, 6f)
                horizontalLineTo(7f)
                verticalLineTo(18f)
                horizontalLineTo(17f)
                verticalLineTo(6f)
                close()
                moveTo(9f, 17f)
                horizontalLineTo(11f)
                verticalLineTo(8f)
                horizontalLineTo(9f)
                verticalLineTo(17f)
                close()
                moveTo(13f, 17f)
                horizontalLineTo(15f)
                verticalLineTo(8f)
                horizontalLineTo(13f)
                verticalLineTo(17f)
                close()
            }
        }.build()
    }

    val CloudBackup: ImageVector by lazy {
        materialPathIcon("CloudBackup") {
            moveTo(19.35f, 10.04f)
            curveTo(18.67f, 6.59f, 15.64f, 4f, 12f, 4f)
            curveTo(9.11f, 4f, 6.6f, 5.64f, 5.35f, 8.04f)
            curveTo(2.34f, 8.36f, 0f, 10.91f, 0f, 14f)
            curveTo(0f, 17.31f, 2.69f, 20f, 6f, 20f)
            horizontalLineTo(19f)
            curveTo(21.76f, 20f, 24f, 17.76f, 24f, 15f)
            curveTo(24f, 12.36f, 21.95f, 10.22f, 19.35f, 10.04f)
            close()
            moveTo(19f, 18f)
            horizontalLineTo(6f)
            curveTo(3.79f, 18f, 2f, 16.21f, 2f, 14f)
            curveTo(2f, 11.95f, 3.53f, 10.24f, 5.56f, 10.03f)
            lineTo(6.63f, 9.92f)
            lineTo(7.13f, 8.97f)
            curveTo(8.08f, 7.14f, 9.94f, 6f, 12f, 6f)
            curveTo(14.62f, 6f, 16.88f, 7.86f, 17.39f, 10.43f)
            lineTo(17.69f, 11.93f)
            lineTo(19.22f, 12.04f)
            curveTo(20.78f, 12.14f, 22f, 13.45f, 22f, 15f)
            curveTo(22f, 16.65f, 20.65f, 18f, 19f, 18f)
            close()
            moveTo(8f, 13f)
            horizontalLineTo(10.55f)
            verticalLineTo(16f)
            horizontalLineTo(13.45f)
            verticalLineTo(13f)
            horizontalLineTo(16f)
            lineTo(12f, 9f)
            lineTo(8f, 13f)
            close()
        }
    }

    val StyleCards: ImageVector by lazy {
        materialPathIcon("StyleCards") {
            moveTo(2.53f, 19.65f)
            lineTo(3.87f, 20.21f)
            verticalLineTo(11.18f)
            lineTo(1.44f, 17.04f)
            curveTo(1.03f, 18.06f, 1.52f, 19.23f, 2.53f, 19.65f)
            close()
            moveTo(22.03f, 15.95f)
            lineTo(17.07f, 3.98f)
            curveTo(16.76f, 3.23f, 16.03f, 2.77f, 15.26f, 2.75f)
            curveTo(15f, 2.75f, 14.73f, 2.79f, 14.47f, 2.9f)
            lineTo(7.1f, 5.95f)
            curveTo(6.35f, 6.26f, 5.89f, 6.98f, 5.87f, 7.75f)
            curveTo(5.86f, 8.02f, 5.91f, 8.29f, 6.02f, 8.55f)
            lineTo(10.98f, 20.52f)
            curveTo(11.29f, 21.28f, 12.03f, 21.74f, 12.81f, 21.75f)
            curveTo(13.07f, 21.75f, 13.33f, 21.7f, 13.58f, 21.6f)
            lineTo(20.94f, 18.55f)
            curveTo(21.96f, 18.13f, 22.45f, 16.96f, 22.03f, 15.95f)
            close()
            moveTo(12.83f, 19.75f)
            lineTo(7.87f, 7.79f)
            lineTo(15.22f, 4.75f)
            lineTo(20.18f, 16.72f)
            lineTo(12.83f, 19.75f)
            close()
            moveTo(5.88f, 19.75f)
            curveTo(5.88f, 20.85f, 6.78f, 21.75f, 7.88f, 21.75f)
            horizontalLineTo(9.33f)
            lineTo(5.88f, 13.41f)
            verticalLineTo(19.75f)
            close()
        }
    }

    val Sparkle: ImageVector by lazy {
        materialPathIcon("Sparkle") {
            // Gemini / Galaxy AI style 4-point star + small secondary twinkle
            moveTo(11f, 2f)
            curveTo(11f, 7.2f, 13.8f, 10f, 19f, 10f)
            curveTo(13.8f, 10f, 11f, 12.8f, 11f, 18f)
            curveTo(11f, 12.8f, 8.2f, 10f, 3f, 10f)
            curveTo(8.2f, 10f, 11f, 7.2f, 11f, 2f)
            close()
            moveTo(18.5f, 14.5f)
            curveTo(18.5f, 16.5f, 19.6f, 17.6f, 21.6f, 17.6f)
            curveTo(19.6f, 17.6f, 18.5f, 18.7f, 18.5f, 20.7f)
            curveTo(18.5f, 18.7f, 17.4f, 17.6f, 15.4f, 17.6f)
            curveTo(17.4f, 17.6f, 18.5f, 16.5f, 18.5f, 14.5f)
            close()
        }
    }

    private fun materialPathIcon(
        name: String,
        block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit
    ): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.White)) {
                block()
            }
        }.build()
    }
}
