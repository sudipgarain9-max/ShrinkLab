package com.example.ui.theme

import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Lightweight local Material 24x24 vector icons replacing the ~44 MB `material-icons-extended`
 * artifact. Only the 22 icons used beyond `material-icons-core` are defined here, cutting
 * >11 MB from the APK while preserving identical Material 3 iconography.
 */
object ShrinkLabIcons {

  val AddPhotoAlternate: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.AddPhotoAlternate") {
      materialPath {
        moveTo(18.0f, 20.0f)
        horizontalLineTo(4.0f)
        verticalLineTo(6.0f)
        horizontalLineToRelative(9.0f)
        verticalLineTo(4.0f)
        horizontalLineTo(4.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        verticalLineToRelative(14.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(14.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        verticalLineToRelative(-9.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineTo(20.0f)
        close()
        moveTo(10.21f, 16.83f)
        lineToRelative(-1.96f, -2.36f)
        lineTo(5.5f, 18.0f)
        horizontalLineToRelative(11.0f)
        lineToRelative(-3.54f, -4.71f)
        lineTo(10.21f, 16.83f)
        close()
        moveTo(20.0f, 4.0f)
        verticalLineTo(1.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(3.0f)
        horizontalLineToRelative(-3.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(3.0f)
        verticalLineToRelative(3.0f)
        horizontalLineToRelative(2.0f)
        verticalLineTo(6.0f)
        horizontalLineToRelative(3.0f)
        verticalLineTo(4.0f)
        horizontalLineTo(20.0f)
        close()
      }
    }
  }

  val AutoAwesome: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.AutoAwesome") {
      materialPath {
        moveTo(19.0f, 9.0f)
        lineToRelative(1.25f, -2.75f)
        lineTo(23.0f, 5.0f)
        lineToRelative(-2.75f, -1.25f)
        lineTo(19.0f, 1.0f)
        lineToRelative(-1.25f, 2.75f)
        lineTo(15.0f, 5.0f)
        lineToRelative(2.75f, 1.25f)
        lineTo(19.0f, 9.0f)
        close()
        moveTo(11.5f, 9.5f)
        lineTo(9.0f, 4.0f)
        lineTo(6.5f, 9.5f)
        lineTo(1.0f, 12.0f)
        lineToRelative(5.5f, 2.5f)
        lineTo(9.0f, 20.0f)
        lineToRelative(2.5f, -5.5f)
        lineTo(17.0f, 12.0f)
        lineTo(11.5f, 9.5f)
        close()
        moveTo(19.0f, 15.0f)
        lineToRelative(-1.25f, 2.75f)
        lineTo(15.0f, 19.0f)
        lineToRelative(2.75f, 1.25f)
        lineTo(19.0f, 23.0f)
        lineToRelative(1.25f, -2.75f)
        lineTo(23.0f, 19.0f)
        lineToRelative(-2.75f, -1.25f)
        lineTo(19.0f, 15.0f)
        close()
      }
    }
  }

  val CameraAlt: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.CameraAlt") {
      materialPath {
        moveTo(14.12f, 4.0f)
        lineToRelative(1.83f, 2.0f)
        horizontalLineTo(20.0f)
        verticalLineToRelative(12.0f)
        horizontalLineTo(4.0f)
        verticalLineTo(6.0f)
        horizontalLineToRelative(4.05f)
        lineToRelative(1.83f, -2.0f)
        horizontalLineToRelative(4.24f)
        moveTo(15.0f, 2.0f)
        horizontalLineTo(9.0f)
        lineTo(7.17f, 4.0f)
        horizontalLineTo(4.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        verticalLineToRelative(12.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(16.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        verticalLineTo(6.0f)
        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
        horizontalLineToRelative(-3.17f)
        lineTo(15.0f, 2.0f)
        close()
        moveTo(12.0f, 9.0f)
        curveToRelative(1.65f, 0.0f, 3.0f, 1.35f, 3.0f, 3.0f)
        reflectiveCurveToRelative(-1.35f, 3.0f, -3.0f, 3.0f)
        reflectiveCurveToRelative(-3.0f, -1.35f, -3.0f, -3.0f)
        reflectiveCurveToRelative(1.35f, -3.0f, 3.0f, -3.0f)
        moveTo(12.0f, 7.0f)
        curveToRelative(-2.76f, 0.0f, -5.0f, 2.24f, -5.0f, 5.0f)
        reflectiveCurveToRelative(2.24f, 5.0f, 5.0f, 5.0f)
        reflectiveCurveToRelative(5.0f, -2.24f, 5.0f, -5.0f)
        reflectiveCurveToRelative(-2.24f, -5.0f, -5.0f, -5.0f)
        close()
      }
    }
  }

  val Code: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.Code") {
      materialPath {
        moveTo(9.4f, 16.6f)
        lineTo(4.8f, 12.0f)
        lineToRelative(4.6f, -4.6f)
        lineTo(8.0f, 6.0f)
        lineToRelative(-6.0f, 6.0f)
        lineToRelative(6.0f, 6.0f)
        lineToRelative(1.4f, -1.4f)
        close()
        moveTo(14.6f, 16.6f)
        lineToRelative(4.6f, -4.6f)
        lineToRelative(-4.6f, -4.6f)
        lineTo(16.0f, 6.0f)
        lineToRelative(6.0f, 6.0f)
        lineToRelative(-6.0f, 6.0f)
        lineToRelative(-1.4f, -1.4f)
        close()
      }
    }
  }

  val Collections: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.Collections") {
      materialPath {
        moveTo(20.0f, 4.0f)
        verticalLineToRelative(12.0f)
        horizontalLineTo(8.0f)
        verticalLineTo(4.0f)
        horizontalLineToRelative(12.0f)
        moveTo(20.0f, 2.0f)
        horizontalLineTo(8.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        verticalLineToRelative(12.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(12.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        verticalLineTo(4.0f)
        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
        close()
        moveTo(11.5f, 11.67f)
        lineToRelative(1.69f, 2.26f)
        lineToRelative(2.48f, -3.1f)
        lineTo(19.0f, 15.0f)
        horizontalLineTo(9.0f)
        close()
        moveTo(2.0f, 6.0f)
        verticalLineToRelative(14.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(14.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineTo(4.0f)
        verticalLineTo(6.0f)
        horizontalLineTo(2.0f)
        close()
      }
    }
  }

  val Compare: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.Compare") {
      materialPath {
        moveTo(10.0f, 3.0f)
        horizontalLineTo(5.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        verticalLineToRelative(14.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(5.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(2.0f)
        verticalLineTo(1.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(2.0f)
        close()
        moveTo(10.0f, 18.0f)
        horizontalLineTo(5.0f)
        lineToRelative(5.0f, -6.0f)
        verticalLineToRelative(6.0f)
        close()
        moveTo(19.0f, 3.0f)
        horizontalLineToRelative(-5.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(5.0f)
        verticalLineToRelative(13.0f)
        lineToRelative(-5.0f, -6.0f)
        verticalLineToRelative(9.0f)
        horizontalLineToRelative(5.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        verticalLineTo(5.0f)
        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
        close()
      }
    }
  }

  val DataObject: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.DataObject") {
      materialPath {
        moveTo(4.0f, 7.0f)
        verticalLineToRelative(2.0f)
        curveToRelative(0.0f, 0.55f, -0.45f, 1.0f, -1.0f, 1.0f)
        horizontalLineTo(2.0f)
        verticalLineToRelative(4.0f)
        horizontalLineToRelative(1.0f)
        curveToRelative(0.55f, 0.0f, 1.0f, 0.45f, 1.0f, 1.0f)
        verticalLineToRelative(2.0f)
        curveToRelative(0.0f, 1.65f, 1.35f, 3.0f, 3.0f, 3.0f)
        horizontalLineToRelative(3.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineTo(7.0f)
        curveToRelative(-0.55f, 0.0f, -1.0f, -0.45f, -1.0f, -1.0f)
        verticalLineToRelative(-2.0f)
        curveToRelative(0.0f, -1.3f, -0.84f, -2.42f, -2.0f, -2.83f)
        verticalLineToRelative(-0.34f)
        curveTo(5.16f, 11.42f, 6.0f, 10.3f, 6.0f, 9.0f)
        verticalLineTo(7.0f)
        curveToRelative(0.0f, -0.55f, 0.45f, -1.0f, 1.0f, -1.0f)
        horizontalLineToRelative(3.0f)
        verticalLineTo(4.0f)
        horizontalLineTo(7.0f)
        curveTo(5.35f, 4.0f, 4.0f, 5.35f, 4.0f, 7.0f)
        close()
        moveTo(21.0f, 10.0f)
        curveToRelative(-0.55f, 0.0f, -1.0f, -0.45f, -1.0f, -1.0f)
        verticalLineTo(7.0f)
        curveToRelative(0.0f, -1.65f, -1.35f, -3.0f, -3.0f, -3.0f)
        horizontalLineToRelative(-3.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(3.0f)
        curveToRelative(0.55f, 0.0f, 1.0f, 0.45f, 1.0f, 1.0f)
        verticalLineToRelative(2.0f)
        curveToRelative(0.0f, 1.3f, 0.84f, 2.42f, 2.0f, 2.83f)
        verticalLineToRelative(0.34f)
        curveToRelative(-1.16f, 0.41f, -2.0f, 1.52f, -2.0f, 2.83f)
        verticalLineToRelative(2.0f)
        curveToRelative(0.0f, 0.55f, -0.45f, 1.0f, -1.0f, 1.0f)
        horizontalLineToRelative(-3.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(3.0f)
        curveToRelative(1.65f, 0.0f, 3.0f, -1.35f, 3.0f, -3.0f)
        verticalLineToRelative(-2.0f)
        curveToRelative(0.0f, -0.55f, 0.45f, -1.0f, 1.0f, -1.0f)
        horizontalLineToRelative(1.0f)
        verticalLineToRelative(-4.0f)
        horizontalLineTo(21.0f)
        close()
      }
    }
  }

  val DragIndicator: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.DragIndicator") {
      materialPath {
        moveTo(11.0f, 18.0f)
        curveToRelative(0.0f, 1.1f, -0.9f, 2.0f, -2.0f, 2.0f)
        reflectiveCurveToRelative(-2.0f, -0.9f, -2.0f, -2.0f)
        reflectiveCurveToRelative(0.9f, -2.0f, 2.0f, -2.0f)
        reflectiveCurveToRelative(2.0f, 0.9f, 2.0f, 2.0f)
        close()
        moveTo(9.0f, 10.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
        reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
        reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
        close()
        moveTo(9.0f, 4.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
        reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
        reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
        close()
        moveTo(15.0f, 8.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
        reflectiveCurveToRelative(-2.0f, 0.9f, -2.0f, 2.0f)
        reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
        close()
        moveTo(15.0f, 10.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
        reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
        reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
        close()
        moveTo(15.0f, 16.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
        reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
        reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
        close()
      }
    }
  }

  val ErrorOutline: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.ErrorOutline") {
      materialPath {
        moveTo(11.0f, 15.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(-2.0f)
        close()
        moveTo(11.0f, 7.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(6.0f)
        horizontalLineToRelative(-2.0f)
        close()
        moveTo(11.99f, 2.0f)
        curveTo(6.47f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
        reflectiveCurveToRelative(4.47f, 10.0f, 9.99f, 10.0f)
        curveTo(17.52f, 22.0f, 22.0f, 17.52f, 22.0f, 12.0f)
        reflectiveCurveTo(17.52f, 2.0f, 11.99f, 2.0f)
        close()
        moveTo(12.0f, 20.0f)
        curveToRelative(-4.42f, 0.0f, -8.0f, -3.58f, -8.0f, -8.0f)
        reflectiveCurveToRelative(3.58f, -8.0f, 8.0f, -8.0f)
        reflectiveCurveToRelative(8.0f, 3.58f, 8.0f, 8.0f)
        reflectiveCurveToRelative(-3.58f, 8.0f, -8.0f, 8.0f)
        close()
      }
    }
  }

  val ExpandLess: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.ExpandLess") {
      materialPath {
        moveTo(12.0f, 8.0f)
        lineToRelative(-6.0f, 6.0f)
        lineToRelative(1.41f, 1.41f)
        lineTo(12.0f, 10.83f)
        lineToRelative(4.59f, 4.58f)
        lineTo(18.0f, 14.0f)
        lineToRelative(-6.0f, -6.0f)
        close()
      }
    }
  }

  val ExpandMore: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.ExpandMore") {
      materialPath {
        moveTo(16.59f, 8.59f)
        lineTo(12.0f, 13.17f)
        lineTo(7.41f, 8.59f)
        lineTo(6.0f, 10.0f)
        lineToRelative(6.0f, 6.0f)
        lineToRelative(6.0f, -6.0f)
        lineToRelative(-1.41f, -1.41f)
        close()
      }
    }
  }

  val Image: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.Image") {
      materialPath {
        moveTo(19.0f, 5.0f)
        verticalLineToRelative(14.0f)
        horizontalLineTo(5.0f)
        verticalLineTo(5.0f)
        horizontalLineToRelative(14.0f)
        moveTo(19.0f, 3.0f)
        horizontalLineTo(5.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        verticalLineToRelative(14.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(14.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        verticalLineTo(5.0f)
        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
        close()
        moveTo(14.14f, 11.86f)
        lineToRelative(-3.0f, 3.87f)
        lineTo(9.0f, 13.14f)
        lineTo(6.0f, 17.0f)
        horizontalLineToRelative(12.0f)
        lineToRelative(-3.86f, -5.14f)
        close()
      }
    }
  }

  val LocationOff: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.LocationOff") {
      materialPath {
        moveTo(12.0f, 4.0f)
        curveToRelative(2.76f, 0.0f, 5.0f, 2.24f, 5.0f, 5.0f)
        curveToRelative(0.0f, 1.06f, -0.39f, 2.32f, -1.0f, 3.62f)
        lineToRelative(1.49f, 1.49f)
        curveTo(18.37f, 12.36f, 19.0f, 10.57f, 19.0f, 9.0f)
        curveToRelative(0.0f, -3.87f, -3.13f, -7.0f, -7.0f, -7.0f)
        curveToRelative(-1.84f, 0.0f, -3.5f, 0.71f, -4.75f, 1.86f)
        lineToRelative(1.43f, 1.43f)
        curveTo(9.56f, 4.5f, 10.72f, 4.0f, 12.0f, 4.0f)
        close()
        moveTo(3.41f, 2.86f)
        lineTo(2.0f, 4.27f)
        lineToRelative(3.18f, 3.18f)
        curveTo(5.07f, 7.95f, 5.0f, 8.47f, 5.0f, 9.0f)
        curveToRelative(0.0f, 5.25f, 7.0f, 13.0f, 7.0f, 13.0f)
        reflectiveCurveToRelative(1.67f, -1.85f, 3.38f, -4.35f)
        lineTo(18.73f, 21.0f)
        lineToRelative(1.41f, -1.41f)
        lineTo(3.41f, 2.86f)
        close()
        moveTo(12.0f, 18.88f)
        curveToRelative(-2.01f, -2.58f, -4.8f, -6.74f, -4.98f, -9.59f)
        lineToRelative(6.92f, 6.92f)
        curveToRelative(-0.65f, 0.98f, -1.33f, 1.89f, -1.94f, 2.67f)
        close()
      }
    }
  }

  val LockOpen: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.LockOpen") {
      materialPath {
        moveTo(12.0f, 17.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
        reflectiveCurveToRelative(-2.0f, 0.9f, -2.0f, 2.0f)
        reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
        close()
        moveTo(18.0f, 8.0f)
        horizontalLineToRelative(-1.0f)
        verticalLineTo(6.0f)
        curveToRelative(0.0f, -2.76f, -2.24f, -5.0f, -5.0f, -5.0f)
        reflectiveCurveTo(7.0f, 3.24f, 7.0f, 6.0f)
        horizontalLineToRelative(1.9f)
        curveToRelative(0.0f, -1.71f, 1.39f, -3.1f, 3.1f, -3.1f)
        reflectiveCurveToRelative(3.1f, 1.39f, 3.1f, 3.1f)
        verticalLineToRelative(2.0f)
        horizontalLineTo(6.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        verticalLineToRelative(10.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(12.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        verticalLineTo(10.0f)
        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
        close()
        moveTo(18.0f, 20.0f)
        horizontalLineTo(6.0f)
        verticalLineTo(10.0f)
        horizontalLineToRelative(12.0f)
        verticalLineToRelative(10.0f)
        close()
      }
    }
  }

  val Photo: ImageVector get() = Image

  val PhotoFilter: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.PhotoFilter") {
      materialPath {
        moveTo(19.02f, 10.0f)
        verticalLineToRelative(9.0f)
        horizontalLineTo(5.0f)
        verticalLineTo(5.0f)
        horizontalLineToRelative(9.0f)
        verticalLineTo(3.0f)
        horizontalLineTo(5.02f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        verticalLineToRelative(14.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(14.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        verticalLineToRelative(-9.0f)
        horizontalLineToRelative(-2.0f)
        close()
        moveTo(17.0f, 10.0f)
        lineToRelative(0.94f, -2.06f)
        lineTo(20.0f, 7.0f)
        lineToRelative(-2.06f, -0.94f)
        lineTo(17.0f, 4.0f)
        lineToRelative(-0.94f, 2.06f)
        lineTo(14.0f, 7.0f)
        lineToRelative(2.06f, 0.94f)
        close()
        moveTo(13.25f, 10.75f)
        lineTo(12.0f, 8.0f)
        lineToRelative(-1.25f, 2.75f)
        lineTo(8.0f, 12.0f)
        lineToRelative(2.75f, 1.25f)
        lineTo(12.0f, 16.0f)
        lineToRelative(1.25f, -2.75f)
        lineTo(16.0f, 12.0f)
        close()
      }
    }
  }

  val PrivacyTip: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.PrivacyTip") {
      materialPath {
        moveTo(12.0f, 3.19f)
        lineToRelative(7.0f, 3.11f)
        verticalLineTo(11.0f)
        curveToRelative(0.0f, 4.52f, -2.98f, 8.69f, -7.0f, 9.93f)
        curveTo(7.98f, 19.69f, 5.0f, 15.52f, 5.0f, 11.0f)
        verticalLineTo(6.3f)
        lineToRelative(7.0f, -3.11f)
        moveTo(12.0f, 1.0f)
        lineTo(3.0f, 5.0f)
        verticalLineToRelative(6.0f)
        curveToRelative(0.0f, 5.55f, 3.84f, 10.74f, 9.0f, 12.0f)
        curveToRelative(5.16f, -1.26f, 9.0f, -6.45f, 9.0f, -12.0f)
        verticalLineTo(5.0f)
        lineToRelative(-9.0f, -4.0f)
        close()
        moveTo(11.0f, 7.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(-2.0f)
        close()
        moveTo(11.0f, 11.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(6.0f)
        horizontalLineToRelative(-2.0f)
        close()
      }
    }
  }

  val RestartAlt: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.RestartAlt") {
      materialPath {
        moveTo(12.0f, 5.0f)
        verticalLineTo(2.0f)
        lineTo(8.0f, 6.0f)
        lineToRelative(4.0f, 4.0f)
        verticalLineTo(7.0f)
        curveToRelative(3.31f, 0.0f, 6.0f, 2.69f, 6.0f, 6.0f)
        curveToRelative(0.0f, 2.97f, -2.17f, 5.43f, -5.0f, 5.91f)
        verticalLineToRelative(2.02f)
        curveToRelative(3.95f, -0.49f, 7.0f, -3.85f, 7.0f, -7.93f)
        curveToRelative(0.0f, -4.42f, -3.58f, -8.0f, -8.0f, -8.0f)
        close()
        moveTo(6.0f, 13.0f)
        curveToRelative(0.0f, -1.65f, 0.67f, -3.15f, 1.76f, -4.24f)
        lineTo(6.34f, 7.34f)
        curveTo(4.9f, 8.79f, 4.0f, 10.79f, 4.0f, 13.0f)
        curveToRelative(0.0f, 4.08f, 3.05f, 7.44f, 7.0f, 7.93f)
        verticalLineToRelative(-2.02f)
        curveToRelative(-2.83f, -0.48f, -5.0f, -2.94f, -5.0f, -5.91f)
        close()
      }
    }
  }

  val RocketLaunch: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.RocketLaunch") {
      materialPath {
        moveTo(9.19f, 6.35f)
        curveToRelative(-2.04f, 2.29f, -3.44f, 3.58f, -3.57f, 5.8f)
        lineTo(2.0f, 10.69f)
        lineToRelative(4.05f, -4.05f)
        curveToRelative(0.47f, -0.47f, 1.15f, -0.68f, 1.81f, -0.55f)
        lineTo(9.19f, 6.35f)
        close()
        moveTo(11.17f, 17.0f)
        curveToRelative(0.0f, 0.0f, 3.74f, -1.55f, 5.89f, -3.7f)
        curveToRelative(5.4f, -5.4f, 4.5f, -9.62f, 4.21f, -10.57f)
        curveToRelative(-0.95f, -0.3f, -5.17f, -1.19f, -10.57f, 4.21f)
        curveTo(8.55f, 9.09f, 7.0f, 12.83f, 7.0f, 12.83f)
        lineTo(11.17f, 17.0f)
        close()
        moveTo(17.65f, 14.81f)
        curveToRelative(-2.29f, 2.04f, -3.58f, 3.44f, -5.8f, 3.57f)
        lineToRelative(1.46f, 3.62f)
        lineToRelative(4.05f, -4.05f)
        curveToRelative(0.47f, -0.47f, 0.68f, -1.15f, 0.55f, -1.81f)
        lineTo(17.65f, 14.81f)
        close()
        moveTo(9.0f, 18.0f)
        curveToRelative(0.0f, 0.83f, -0.34f, 1.58f, -0.88f, 2.12f)
        curveTo(6.94f, 21.3f, 2.0f, 22.0f, 2.0f, 22.0f)
        reflectiveCurveToRelative(0.7f, -4.94f, 1.88f, -6.12f)
        curveTo(4.42f, 15.34f, 5.17f, 15.0f, 6.0f, 15.0f)
        curveTo(7.66f, 15.0f, 9.0f, 16.34f, 9.0f, 18.0f)
        close()
        moveTo(13.0f, 9.0f)
        curveToRelative(0.0f, -1.1f, 0.9f, -2.0f, 2.0f, -2.0f)
        reflectiveCurveToRelative(2.0f, 0.9f, 2.0f, 2.0f)
        reflectiveCurveToRelative(-0.9f, 2.0f, -2.0f, 2.0f)
        reflectiveCurveTo(13.0f, 10.1f, 13.0f, 9.0f)
        close()
      }
    }
  }

  val SaveAlt: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.SaveAlt") {
      materialPath {
        moveTo(19.0f, 12.0f)
        verticalLineToRelative(7.0f)
        horizontalLineTo(5.0f)
        verticalLineToRelative(-7.0f)
        horizontalLineTo(3.0f)
        verticalLineToRelative(7.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(14.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        verticalLineToRelative(-7.0f)
        horizontalLineToRelative(-2.0f)
        close()
        moveTo(13.0f, 12.67f)
        lineToRelative(2.59f, -2.58f)
        lineTo(17.0f, 11.5f)
        lineToRelative(-5.0f, 5.0f)
        lineToRelative(-5.0f, -5.0f)
        lineToRelative(1.41f, -1.41f)
        lineTo(11.0f, 12.67f)
        verticalLineTo(3.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(9.67f)
        close()
      }
    }
  }

  val Tune: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.Tune") {
      materialPath {
        moveTo(3.0f, 17.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(6.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineTo(3.0f)
        close()
        moveTo(3.0f, 5.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(10.0f)
        verticalLineTo(5.0f)
        horizontalLineTo(3.0f)
        close()
        moveTo(13.0f, 21.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineToRelative(8.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineToRelative(-8.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(6.0f)
        horizontalLineToRelative(2.0f)
        close()
        moveTo(7.0f, 9.0f)
        verticalLineToRelative(2.0f)
        horizontalLineTo(3.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(4.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(2.0f)
        verticalLineTo(9.0f)
        horizontalLineTo(7.0f)
        close()
        moveTo(21.0f, 13.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineTo(11.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(10.0f)
        close()
        moveTo(15.0f, 9.0f)
        horizontalLineToRelative(2.0f)
        verticalLineTo(7.0f)
        horizontalLineToRelative(4.0f)
        verticalLineTo(5.0f)
        horizontalLineToRelative(-4.0f)
        verticalLineTo(3.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(6.0f)
        close()
      }
    }
  }

  val Visibility: ImageVector by lazy {
    materialIcon(name = "ShrinkLab.Visibility") {
      materialPath {
        moveTo(12.0f, 6.0f)
        curveToRelative(3.79f, 0.0f, 7.17f, 2.13f, 8.82f, 5.5f)
        curveTo(19.17f, 14.87f, 15.79f, 17.0f, 12.0f, 17.0f)
        reflectiveCurveToRelative(-7.17f, -2.13f, -8.82f, -5.5f)
        curveTo(4.83f, 8.13f, 8.21f, 6.0f, 12.0f, 6.0f)
        moveTo(12.0f, 4.0f)
        curveTo(7.0f, 4.0f, 2.73f, 7.11f, 1.0f, 11.5f)
        curveTo(2.73f, 15.89f, 7.0f, 19.0f, 12.0f, 19.0f)
        reflectiveCurveToRelative(9.27f, -3.11f, 11.0f, -7.5f)
        curveTo(21.27f, 7.11f, 17.0f, 4.0f, 12.0f, 4.0f)
        close()
        moveTo(12.0f, 9.0f)
        curveToRelative(1.38f, 0.0f, 2.5f, 1.12f, 2.5f, 2.5f)
        reflectiveCurveTo(13.38f, 14.0f, 12.0f, 14.0f)
        reflectiveCurveToRelative(-2.5f, -1.12f, -2.5f, -2.5f)
        reflectiveCurveTo(10.62f, 9.0f, 12.0f, 9.0f)
        moveTo(12.0f, 7.0f)
        curveToRelative(-2.48f, 0.0f, -4.5f, 2.02f, -4.5f, 4.5f)
        reflectiveCurveTo(9.52f, 16.0f, 12.0f, 16.0f)
        reflectiveCurveToRelative(4.5f, -2.02f, 4.5f, -4.5f)
        reflectiveCurveTo(14.48f, 7.0f, 12.0f, 7.0f)
        close()
      }
    }
  }
}
