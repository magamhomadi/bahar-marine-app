package com.bahar.navigation.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object BaharIcons {

    val MapNav: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharMapNav",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20.5f, 3f)
                lineTo(20.34f, 3.03f)
                lineTo(15f, 5.1f)
                lineTo(9f, 3f)
                lineTo(3.36f, 4.9f)
                curveTo(3.15f, 4.97f, 3f, 5.15f, 3f, 5.38f)
                verticalLineTo(20.5f)
                curveTo(3f, 20.78f, 3.22f, 21f, 3.5f, 21f)
                lineTo(3.66f, 20.97f)
                lineTo(9f, 18.9f)
                lineTo(15f, 21f)
                lineTo(20.64f, 19.1f)
                curveTo(20.85f, 19.03f, 21f, 18.85f, 21f, 18.62f)
                verticalLineTo(3.5f)
                curveTo(21f, 3.22f, 20.78f, 3f, 20.5f, 3f)
                close()
                moveTo(15f, 19f)
                lineTo(9f, 16.89f)
                verticalLineTo(5f)
                lineTo(15f, 7.11f)
                verticalLineTo(19f)
                close()
            }
        }.build()
    }

    val BookmarksPoints: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharBookmarksPoints",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(17f, 3f)
                horizontalLineTo(7f)
                curveTo(5.9f, 3f, 5f, 3.9f, 5f, 5f)
                verticalLineTo(21f)
                lineTo(12f, 18f)
                lineTo(19f, 21f)
                verticalLineTo(5f)
                curveTo(19f, 3.9f, 18.1f, 3f, 17f, 3f)
                close()
            }
        }.build()
    }

    val CoastOffline: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharCoastOffline",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19.35f, 10.04f)
                curveTo(18.67f, 6.59f, 15.64f, 4f, 12f, 4f)
                curveTo(9.11f, 4f, 6.6f, 5.64f, 5.35f, 8.04f)
                curveTo(2.34f, 8.36f, 0f, 10.91f, 0f, 14f)
                curveTo(0f, 17.31f, 2.69f, 20f, 6f, 20f)
                horizontalLineTo(19f)
                curveTo(21.76f, 20f, 24f, 17.76f, 24f, 15f)
                curveTo(24f, 12.36f, 21.95f, 10.22f, 19.35f, 10.04f)
                close()
                moveTo(17f, 13f)
                lineTo(12f, 18f)
                lineTo(7f, 13f)
                horizontalLineTo(10f)
                verticalLineTo(9f)
                horizontalLineTo(14f)
                verticalLineTo(13f)
                horizontalLineTo(17f)
                close()
            }
        }.build()
    }

    val AnchorPort: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharAnchorPort",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(17f, 15f)
                lineTo(15.55f, 16.45f)
                lineTo(16.95f, 17.85f)
                curveTo(15.64f, 18.88f, 13.92f, 19.5f, 12f, 19.5f)
                curveTo(8.35f, 19.5f, 5.36f, 17.2f, 4.35f, 14f)
                horizontalLineTo(2.26f)
                curveTo(3.34f, 18.3f, 7.29f, 21.5f, 12f, 21.5f)
                curveTo(14.5f, 21.5f, 16.77f, 20.58f, 18.52f, 19.07f)
                lineTo(20f, 20.55f)
                verticalLineTo(15f)
                horizontalLineTo(17f)
                close()
                moveTo(12f, 2f)
                curveTo(10.34f, 2f, 9f, 3.34f, 9f, 5f)
                curveTo(9f, 6.3f, 9.84f, 7.4f, 11f, 7.82f)
                verticalLineTo(10f)
                horizontalLineTo(8f)
                verticalLineTo(12f)
                horizontalLineTo(11f)
                verticalLineTo(17.5f)
                horizontalLineTo(13f)
                verticalLineTo(12f)
                horizontalLineTo(16f)
                verticalLineTo(10f)
                horizontalLineTo(13f)
                verticalLineTo(7.82f)
                curveTo(14.16f, 7.4f, 15f, 6.3f, 15f, 5f)
                curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f)
                close()
                moveTo(12f, 6f)
                curveTo(11.45f, 6f, 11f, 5.55f, 11f, 5f)
                curveTo(11f, 4.45f, 11.45f, 4f, 12f, 4f)
                curveTo(12.55f, 4f, 13f, 4.45f, 13f, 5f)
                curveTo(13f, 5.55f, 12.55f, 6f, 12f, 6f)
                close()
            }
        }.build()
    }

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

    val Share: ImageVector get() = SharePoint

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

    val RouteLine: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharRouteLine",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(21f, 3f)
                lineTo(3f, 10.53f)
                verticalLineTo(11.51f)
                lineTo(9.84f, 14.16f)
                lineTo(12.48f, 21f)
                horizontalLineTo(13.46f)
                lineTo(21f, 3f)
                close()
            }
        }.build()
    }

    val SmartSparkle: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharSmartSparkle",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 9f)
                lineTo(20.25f, 6.25f)
                lineTo(23f, 5f)
                lineTo(20.25f, 3.75f)
                lineTo(19f, 1f)
                lineTo(17.75f, 3.75f)
                lineTo(15f, 5f)
                lineTo(17.75f, 6.25f)
                lineTo(19f, 9f)
                close()
                moveTo(11.5f, 9.5f)
                lineTo(9f, 4f)
                lineTo(6.5f, 9.5f)
                lineTo(1f, 12f)
                lineTo(6.5f, 14.5f)
                lineTo(9f, 20f)
                lineTo(11.5f, 14.5f)
                lineTo(17f, 12f)
                lineTo(11.5f, 9.5f)
                close()
                moveTo(19f, 15f)
                lineTo(17.75f, 17.75f)
                lineTo(15f, 19f)
                lineTo(17.75f, 20.25f)
                lineTo(19f, 23f)
                lineTo(20.25f, 20.25f)
                lineTo(23f, 19f)
                lineTo(20.25f, 17.75f)
                lineTo(19f, 15f)
                close()
            }
        }.build()
    }

    val FishCatch: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharFishCatch",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 20f)
                lineTo(12.76f, 17f)
                curveTo(16.16f, 16.43f, 18.8f, 14.4f, 19.78f, 12f)
                curveTo(18.8f, 9.6f, 16.16f, 7.57f, 12.76f, 7f)
                lineTo(12f, 4f)
                curveTo(10.67f, 5.29f, 9.48f, 6.31f, 8.23f, 7.15f)
                curveTo(6.5f, 7.67f, 5.13f, 8.79f, 4.18f, 10.35f)
                lineTo(1.5f, 8f)
                verticalLineTo(16f)
                lineTo(4.18f, 13.65f)
                curveTo(5.13f, 15.21f, 6.5f, 16.33f, 8.23f, 16.85f)
                curveTo(9.48f, 17.69f, 10.67f, 18.71f, 12f, 20f)
                close()
                moveTo(15.5f, 12f)
                curveTo(14.95f, 12f, 14.5f, 11.55f, 14.5f, 11f)
                curveTo(14.5f, 10.45f, 14.95f, 10f, 15.5f, 10f)
                curveTo(16.05f, 10f, 16.5f, 10.45f, 16.5f, 11f)
                curveTo(16.5f, 11.55f, 16.05f, 12f, 15.5f, 12f)
                close()
            }
        }.build()
    }

    val CellSignal: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharCellSignal",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(2f, 22f)
                horizontalLineTo(22f)
                verticalLineTo(2f)
                lineTo(2f, 22f)
                close()
            }
        }.build()
    }

    val MapSnapshot: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharMapSnapshot",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 15.2f)
                curveTo(13.77f, 15.2f, 15.2f, 13.77f, 15.2f, 12f)
                curveTo(15.2f, 10.23f, 13.77f, 8.8f, 12f, 8.8f)
                curveTo(10.23f, 8.8f, 8.8f, 10.23f, 8.8f, 12f)
                curveTo(8.8f, 13.77f, 10.23f, 15.2f, 12f, 15.2f)
                close()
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
        }.build()
    }

    val FileDownload: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharFileDownload",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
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
        }.build()
    }

    val FileUpload: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharFileUpload",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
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
                verticalLineTo(20f)
                horizontalLineTo(19f)
                verticalLineTo(18f)
                horizontalLineTo(5f)
                close()
            }
        }.build()
    }

    val ScreenRotate: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharScreenRotate",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(16.48f, 2.52f)
                curveTo(19.75f, 4.1f, 22.0f, 7.45f, 22.0f, 11.3f)
                horizontalLineTo(20.5f)
                curveTo(20.5f, 8.1f, 18.62f, 5.34f, 15.86f, 4.0f)
                lineTo(14.74f, 6.22f)
                lineTo(12.24f, 2.22f)
                lineTo(16.92f, 1.44f)
                lineTo(16.48f, 2.52f)
                close()
                moveTo(7.52f, 21.48f)
                curveTo(4.25f, 19.9f, 2.0f, 16.55f, 2.0f, 12.7f)
                horizontalLineTo(3.5f)
                curveTo(3.5f, 15.9f, 5.38f, 18.66f, 8.14f, 20.0f)
                lineTo(9.26f, 17.78f)
                lineTo(11.76f, 21.78f)
                lineTo(7.08f, 22.56f)
                lineTo(7.52f, 21.48f)
                close()
                moveTo(10.23f, 5.75f)
                lineTo(18.25f, 13.77f)
                curveTo(18.84f, 14.36f, 18.84f, 15.31f, 18.25f, 15.9f)
                lineTo(15.9f, 18.25f)
                curveTo(15.31f, 18.84f, 14.36f, 18.84f, 13.77f, 18.25f)
                lineTo(5.75f, 10.23f)
                curveTo(5.16f, 9.64f, 5.16f, 8.69f, 5.75f, 8.1f)
                lineTo(8.1f, 5.75f)
                curveTo(8.69f, 5.16f, 9.64f, 5.16f, 10.23f, 5.75f)
                close()
                moveTo(7.17f, 9.17f)
                lineTo(14.83f, 16.83f)
                lineTo(16.83f, 14.83f)
                lineTo(9.17f, 7.17f)
                lineTo(7.17f, 9.17f)
                close()
            }
        }.build()
    }

    val CrosshairRoute: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharCrosshairRoute",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 15.18f)
                verticalLineTo(7f)
                curveTo(19f, 4.79f, 17.21f, 3f, 15f, 3f)
                curveTo(12.79f, 3f, 11f, 4.79f, 11f, 7f)
                verticalLineTo(17f)
                curveTo(11f, 18.1f, 10.1f, 19f, 9f, 19f)
                curveTo(7.9f, 19f, 7f, 18.1f, 7f, 17f)
                verticalLineTo(8.82f)
                curveTo(8.16f, 8.4f, 9f, 7.3f, 9f, 6f)
                curveTo(9f, 4.34f, 7.66f, 3f, 6f, 3f)
                curveTo(4.34f, 3f, 3f, 4.34f, 3f, 6f)
                curveTo(3f, 7.3f, 3.84f, 8.4f, 5f, 8.82f)
                verticalLineTo(17f)
                curveTo(5f, 19.21f, 6.79f, 21f, 9f, 21f)
                curveTo(11.21f, 21f, 13f, 19.21f, 13f, 17f)
                verticalLineTo(7f)
                curveTo(13f, 5.9f, 13.9f, 5f, 15f, 5f)
                curveTo(16.1f, 5f, 17f, 5.9f, 17f, 7f)
                verticalLineTo(15.18f)
                curveTo(15.84f, 15.6f, 15f, 16.7f, 15f, 18f)
                curveTo(15f, 19.66f, 16.34f, 21f, 18f, 21f)
                curveTo(19.66f, 21f, 21f, 19.66f, 21f, 18f)
                curveTo(21f, 16.7f, 20.16f, 15.6f, 19f, 15.18f)
                close()
                moveTo(6f, 7f)
                curveTo(5.45f, 7f, 5f, 6.55f, 5f, 6f)
                curveTo(5f, 5.45f, 5.45f, 5f, 6f, 5f)
                curveTo(6.55f, 5f, 7f, 5.45f, 7f, 6f)
                curveTo(7f, 6.55f, 6.55f, 7f, 6f, 7f)
                close()
                moveTo(18f, 19f)
                curveTo(17.45f, 19f, 17f, 18.55f, 17f, 18f)
                curveTo(17f, 17.45f, 17.45f, 17f, 18f, 17f)
                curveTo(18.55f, 17f, 19f, 17.45f, 19f, 18f)
                curveTo(19f, 18.55f, 18.55f, 19f, 18f, 19f)
                close()
            }
        }.build()
    }

    val SystemUpdate: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharSystemUpdate",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(17f, 1.01f)
                lineTo(7f, 1f)
                curveTo(5.9f, 1f, 5f, 1.9f, 5f, 3f)
                verticalLineTo(21f)
                curveTo(5f, 22.1f, 5.9f, 23f, 7f, 23f)
                horizontalLineTo(17f)
                curveTo(18.1f, 23f, 19f, 22.1f, 19f, 21f)
                verticalLineTo(3f)
                curveTo(19f, 1.9f, 18.1f, 1.01f, 17f, 1.01f)
                close()
                moveTo(17f, 19f)
                horizontalLineTo(7f)
                verticalLineTo(5f)
                horizontalLineTo(17f)
                verticalLineTo(19f)
                close()
                moveTo(16f, 13f)
                horizontalLineTo(13f)
                verticalLineTo(8f)
                horizontalLineTo(11f)
                verticalLineTo(13f)
                horizontalLineTo(8f)
                lineTo(12f, 17f)
                lineTo(16f, 13f)
                close()
            }
        }.build()
    }

    val PolicyShield: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharPolicyShield",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 1f)
                lineTo(3f, 5f)
                verticalLineTo(11f)
                curveTo(3f, 16.55f, 6.84f, 21.74f, 12f, 23f)
                curveTo(17.16f, 21.74f, 21f, 16.55f, 21f, 11f)
                verticalLineTo(5f)
                lineTo(12f, 1f)
                close()
                moveTo(11f, 16f)
                lineTo(7f, 12f)
                lineTo(8.41f, 10.59f)
                lineTo(11f, 13.17f)
                lineTo(15.59f, 8.58f)
                lineTo(17f, 10f)
                lineTo(11f, 16f)
                close()
            }
        }.build()
    }

    val LayersStack: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharLayersStack",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(11.99f, 18.54f)
                lineTo(4.62f, 12.81f)
                lineTo(3f, 14.07f)
                lineTo(12f, 21.07f)
                lineTo(21f, 14.07f)
                lineTo(19.37f, 12.8f)
                lineTo(11.99f, 18.54f)
                close()
                moveTo(12f, 16f)
                lineTo(19.36f, 10.27f)
                lineTo(21f, 9f)
                lineTo(12f, 2f)
                lineTo(3f, 9f)
                lineTo(4.63f, 10.27f)
                lineTo(12f, 16f)
                close()
            }
        }.build()
    }

    val NightMoon: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharNightMoon",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 3f)
                curveTo(7.03f, 3f, 3f, 7.03f, 3f, 12f)
                reflectiveCurveTo(7.03f, 21f, 12f, 21f)
                curveTo(15.42f, 21f, 18.39f, 19.09f, 19.9f, 16.29f)
                curveTo(15.86f, 16.77f, 12.23f, 13.59f, 12.23f, 9.5f)
                curveTo(12.23f, 7.03f, 13.55f, 4.87f, 15.53f, 3.69f)
                curveTo(14.42f, 3.25f, 13.23f, 3f, 12f, 3f)
                close()
            }
        }.build()
    }

    val MapToolbox: ImageVector by lazy {
        ImageVector.Builder(
            name = "BaharMapToolbox",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 17f)
                verticalLineTo(19f)
                horizontalLineTo(9f)
                verticalLineTo(17f)
                horizontalLineTo(3f)
                close()
                moveTo(3f, 5f)
                verticalLineTo(7f)
                horizontalLineTo(13f)
                verticalLineTo(5f)
                horizontalLineTo(3f)
                close()
                moveTo(13f, 21f)
                verticalLineTo(19f)
                horizontalLineTo(21f)
                verticalLineTo(17f)
                horizontalLineTo(13f)
                verticalLineTo(15f)
                horizontalLineTo(11f)
                verticalLineTo(21f)
                horizontalLineTo(13f)
                close()
                moveTo(7f, 9f)
                verticalLineTo(11f)
                horizontalLineTo(3f)
                verticalLineTo(13f)
                horizontalLineTo(7f)
                verticalLineTo(15f)
                horizontalLineTo(9f)
                verticalLineTo(9f)
                horizontalLineTo(7f)
                close()
                moveTo(21f, 13f)
                verticalLineTo(11f)
                horizontalLineTo(11f)
                verticalLineTo(13f)
                horizontalLineTo(21f)
                close()
                moveTo(15f, 9f)
                horizontalLineTo(17f)
                verticalLineTo(7f)
                horizontalLineTo(21f)
                verticalLineTo(5f)
                horizontalLineTo(17f)
                verticalLineTo(3f)
                horizontalLineTo(15f)
                verticalLineTo(9f)
                close()
            }
        }.build()
    }
}



