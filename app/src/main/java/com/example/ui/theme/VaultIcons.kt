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
