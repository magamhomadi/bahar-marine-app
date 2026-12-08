package com.bahar.navigation.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object BaharIcons {

    val AddLocation: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharAddLocation",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2f)
                curveTo(8.14f, 2f, 5f, 5.14f, 5f, 9f)
                curveTo(5f, 14.25f, 12f, 22f, 12f, 22f)
                reflectiveCurveTo(19f, 14.25f, 19f, 9f)
                curveTo(19f, 5.14f, 15.86f, 2f, 12f, 2f)
                close()
                moveTo(16f, 10f)
                horizontalLineTo(13f)
                verticalLineTo(13f)
                horizontalLineTo(11f)
                verticalLineTo(10f)
                horizontalLineTo(8f)
                verticalLineTo(8f)
                horizontalLineTo(11f)
                verticalLineTo(5f)
                horizontalLineTo(13f)
                verticalLineTo(8f)
                horizontalLineTo(16f)
                verticalLineTo(10f)
                close()
            }
        }.build()
    }

    val BluetoothBoat: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharBluetooth",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(17.71f, 7.71f)
                lineTo(12f, 2f)
                horizontalLineTo(11f)
                verticalLineTo(9.59f)
                lineTo(6.41f, 5f)
                lineTo(5f, 6.41f)
                lineTo(10.59f, 12f)
                lineTo(5f, 17.59f)
                lineTo(6.41f, 19f)
                lineTo(11f, 14.41f)
                verticalLineTo(22f)
                horizontalLineTo(12f)
                lineTo(17.71f, 16.29f)
                lineTo(13.41f, 12f)
                lineTo(17.71f, 7.71f)
                close()
                moveTo(13f, 5.83f)
                lineTo(14.88f, 7.71f)
                lineTo(13f, 9.59f)
                verticalLineTo(5.83f)
                close()
                moveTo(14.88f, 16.29f)
                lineTo(13f, 18.17f)
                verticalLineTo(14.41f)
                lineTo(14.88f, 16.29f)
                close()
            }
        }.build()
    }

    val FilterLayers: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharFilter",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(10f, 18f)
                horizontalLineTo(14f)
                verticalLineTo(16f)
                horizontalLineTo(10f)
                verticalLineTo(18f)
                close()
                moveTo(3f, 6f)
                verticalLineTo(8f)
                horizontalLineTo(21f)
                verticalLineTo(6f)
                horizontalLineTo(3f)
                close()
                moveTo(6f, 13f)
                horizontalLineTo(18f)
                verticalLineTo(11f)
                horizontalLineTo(6f)
                verticalLineTo(13f)
                close()
            }
        }.build()
    }

    val MyLocationTarget: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharMyLocation",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 8f)
                curveTo(9.79f, 8f, 8f, 9.79f, 8f, 12f)
                reflectiveCurveTo(9.79f, 16f, 12f, 16f)
                reflectiveCurveTo(16f, 14.21f, 16f, 12f)
                reflectiveCurveTo(14.21f, 8f, 12f, 8f)
                close()
                moveTo(20.94f, 11f)
                curveTo(20.48f, 6.83f, 17.17f, 3.52f, 13f, 3.06f)
                verticalLineTo(1f)
                horizontalLineTo(11f)
                verticalLineTo(3.06f)
                curveTo(6.83f, 3.52f, 3.52f, 6.83f, 3.06f, 11f)
                horizontalLineTo(1f)
                verticalLineTo(13f)
                horizontalLineTo(3.06f)
                curveTo(3.52f, 17.17f, 6.83f, 20.48f, 11f, 20.94f)
                verticalLineTo(23f)
                horizontalLineTo(13f)
                verticalLineTo(20.94f)
                curveTo(17.17f, 20.48f, 20.48f, 17.17f, 20.94f, 13f)
                horizontalLineTo(23f)
                verticalLineTo(11f)
                horizontalLineTo(20.94f)
                close()
                moveTo(12f, 19f)
                curveTo(8.13f, 19f, 5f, 15.87f, 5f, 12f)
                reflectiveCurveTo(8.13f, 5f, 12f, 5f)
                reflectiveCurveTo(19f, 8.13f, 19f, 12f)
                reflectiveCurveTo(15.87f, 19f, 12f, 19f)
                close()
            }
        }.build()
    }

    val CompassExplore: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharCompass",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 10.9f)
                curveTo(11.39f, 10.9f, 10.9f, 11.39f, 10.9f, 12f)
                curveTo(10.9f, 12.61f, 11.39f, 13.1f, 12f, 13.1f)
                curveTo(12.61f, 13.1f, 13.1f, 12.61f, 13.1f, 12f)
                curveTo(13.1f, 11.39f, 12.61f, 10.9f, 12f, 10.9f)
                close()
                moveTo(12f, 2f)
                curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
                reflectiveCurveTo(6.48f, 22f, 12f, 22f)
                reflectiveCurveTo(22f, 17.52f, 22f, 12f)
                reflectiveCurveTo(17.52f, 2f, 12f, 2f)
                close()
                moveTo(14.19f, 14.19f)
                lineTo(6f, 18f)
                lineTo(9.81f, 9.81f)
                lineTo(18f, 6f)
                lineTo(14.19f, 14.19f)
                close()
            }
        }.build()
    }

    val SharePoint: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharShare",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(18f, 16.08f)
                curveTo(17.24f, 16.08f, 16.56f, 16.38f, 16.04f, 16.85f)
                lineTo(8.91f, 12.7f)
                curveTo(8.96f, 12.47f, 9f, 12.24f, 9f, 12f)
                reflectiveCurveTo(8.96f, 11.53f, 8.91f, 11.3f)
                lineTo(15.96f, 7.19f)
                curveTo(16.5f, 7.69f, 17.21f, 8f, 18f, 8f)
                curveTo(19.66f, 8f, 21f, 6.66f, 21f, 5f)
                reflectiveCurveTo(19.66f, 2f, 18f, 2f)
                reflectiveCurveTo(15f, 3.34f, 15f, 5f)
                curveTo(15f, 5.24f, 15.04f, 5.47f, 15.09f, 5.7f)
                lineTo(8.04f, 9.81f)
                curveTo(7.5f, 9.31f, 6.79f, 9f, 6f, 9f)
                curveTo(4.34f, 9f, 3f, 10.34f, 3f, 12f)
                reflectiveCurveTo(4.34f, 15f, 6f, 15f)
                curveTo(6.79f, 15f, 7.5f, 14.69f, 8.04f, 14.19f)
                lineTo(15.16f, 18.35f)
                curveTo(15.11f, 18.56f, 15.08f, 18.78f, 15.08f, 19f)
                curveTo(15.08f, 20.61f, 16.39f, 21.92f, 18f, 21.92f)
                reflectiveCurveTo(20.92f, 20.61f, 20.92f, 19f)
                curveTo(20.92f, 17.39f, 19.61f, 16.08f, 18f, 16.08f)
                close()
            }
        }.build()
    }
}
