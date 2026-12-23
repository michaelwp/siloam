package id.gmimsiloam.jemaat.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes

/**
 * Material's "Cake" icon (Icons.Filled.Cake). It is only in the large
 * material-icons-extended library, so the one path is copied here.
 */
val Icons.Filled.Cake: ImageVector by lazy {
    materialIcon(name = "Filled.Cake") {
        materialPath {
            moveTo(12.0f, 6.0f)
            curveToRelative(1.11f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
            curveToRelative(0.0f, -0.38f, -0.1f, -0.73f, -0.29f, -1.03f)
            lineTo(12.0f, 0.0f)
            lineToRelative(-1.71f, 2.97f)
            curveToRelative(-0.19f, 0.3f, -0.29f, 0.65f, -0.29f, 1.03f)
            curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
            close()
            moveTo(16.6f, 15.99f)
            lineToRelative(-1.07f, -1.07f)
            lineToRelative(-1.08f, 1.07f)
            curveToRelative(-1.3f, 1.3f, -3.58f, 1.31f, -4.89f, 0.0f)
            lineToRelative(-1.07f, -1.07f)
            lineToRelative(-1.09f, 1.07f)
            curveTo(6.75f, 16.64f, 5.88f, 17.0f, 4.96f, 17.0f)
            curveToRelative(-0.73f, 0.0f, -1.4f, -0.23f, -1.96f, -0.61f)
            verticalLineTo(21.0f)
            curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
            horizontalLineToRelative(16.0f)
            curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
            verticalLineToRelative(-4.61f)
            curveToRelative(-0.56f, 0.38f, -1.23f, 0.61f, -1.96f, 0.61f)
            curveToRelative(-0.92f, 0.0f, -1.79f, -0.36f, -2.44f, -1.01f)
            close()
            moveTo(18.0f, 9.0f)
            horizontalLineToRelative(-5.0f)
            verticalLineTo(7.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(2.0f)
            horizontalLineTo(6.0f)
            curveToRelative(-1.66f, 0.0f, -3.0f, 1.34f, -3.0f, 3.0f)
            verticalLineToRelative(1.54f)
            curveToRelative(0.0f, 1.08f, 0.88f, 1.96f, 1.96f, 1.96f)
            curveToRelative(0.52f, 0.0f, 1.02f, -0.2f, 1.38f, -0.57f)
            lineToRelative(2.14f, -2.13f)
            lineToRelative(2.13f, 2.13f)
            curveToRelative(0.74f, 0.74f, 2.03f, 0.74f, 2.77f, 0.0f)
            lineToRelative(2.14f, -2.13f)
            lineToRelative(2.13f, 2.13f)
            curveToRelative(0.37f, 0.37f, 0.86f, 0.57f, 1.38f, 0.57f)
            curveToRelative(1.08f, 0.0f, 1.96f, -0.88f, 1.96f, -1.96f)
            verticalLineTo(12.0f)
            curveTo(21.0f, 10.34f, 19.66f, 9.0f, 18.0f, 9.0f)
            close()
        }
    }
}

/**
 * Material's "Logout" icon (Icons.AutoMirrored.Filled.Logout), also only in
 * material-icons-extended; the one path is copied here.
 */
val Icons.Filled.Logout: ImageVector by lazy {
    materialIcon(name = "AutoMirrored.Filled.Logout", autoMirror = true) {
        materialPath {
            moveTo(17.0f, 7.0f)
            lineToRelative(-1.41f, 1.41f)
            lineTo(18.17f, 11.0f)
            horizontalLineTo(8.0f)
            verticalLineToRelative(2.0f)
            horizontalLineToRelative(10.17f)
            lineToRelative(-2.58f, 2.58f)
            lineTo(17.0f, 17.0f)
            lineToRelative(5.0f, -5.0f)
            close()
            moveTo(4.0f, 5.0f)
            horizontalLineToRelative(8.0f)
            verticalLineTo(3.0f)
            horizontalLineTo(4.0f)
            curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
            verticalLineToRelative(14.0f)
            curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
            horizontalLineToRelative(8.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineTo(4.0f)
            verticalLineTo(5.0f)
            close()
        }
    }
}

/** Material's "AccountBalanceWallet" icon, also only in material-icons-extended. */
val Icons.Filled.Wallet: ImageVector by lazy {
    materialIcon(name = "Filled.AccountBalanceWallet") {
        addPath(
            addPathNodes(
                "M21,18v1c0,1.1 -0.9,2 -2,2H5c-1.11,0 -2,-0.9 -2,-2V5c0,-1.1 0.89,-2 2,-2h14c1.1,0 2,0.9 2,2v1h-9c-1.11,0 -2,0.9 -2,2v8" +
                    "c0,1.1 0.89,2 2,2h9zM12,16h10V8H12v8zM16,13.5c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 1.5,-1.5 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5z",
            ),
            fill = SolidColor(Color.Black),
        )
    }
}
