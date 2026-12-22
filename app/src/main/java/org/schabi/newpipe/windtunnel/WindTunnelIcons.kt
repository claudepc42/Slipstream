package org.schabi.newpipe.windtunnel

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Thin line icons with round ends, drawn on a 24 x 24 grid. Tint them where they are used. */
object WindTunnelIcons {
    private const val LINE = 1.6f

    private class Stroke(val path: String, val width: Float = LINE)
    private class Fill(val path: String)

    private fun icon(name: String, vararg parts: Any): ImageVector = ImageVector
        .Builder(name, 24.dp, 24.dp, 24f, 24f)
        .apply {
            for (part in parts) {
                when (part) {
                    is Stroke -> addPath(
                        pathData = PathParser().parsePathString(part.path).toNodes(),
                        stroke = SolidColor(Color.Black),
                        strokeLineWidth = part.width,
                        strokeLineCap = StrokeCap.Round,
                        strokeLineJoin = StrokeJoin.Round
                    )

                    is Fill -> addPath(
                        pathData = PathParser().parsePathString(part.path).toNodes(),
                        fill = SolidColor(Color.Black)
                    )
                }
            }
        }.build()

    private fun box(x: Float, y: Float, w: Float, h: Float, r: Float): String {
        val iw = w - 2 * r
        val ih = h - 2 * r
        return "M${x + r} ${y}h${iw}a$r $r 0 0 1 $r ${r}v${ih}a$r $r 0 0 1 ${-r} ${r}h${-iw}a$r $r 0 0 1 ${-r} ${-r}v${-ih}a$r $r 0 0 1 $r ${-r}z"
    }

    val Qr by lazy {
        icon(
            "Qr",
            Stroke(box(4f, 4f, 6f, 6f, 1.5f)),
            Stroke(box(14f, 4f, 6f, 6f, 1.5f)),
            Stroke(box(4f, 14f, 6f, 6f, 1.5f)),
            Stroke("M14 14h2v2M20 14v2M14 20h2M19 19h1v1")
        )
    }
    val More by lazy { icon("More", Stroke("M12 5.5v0.01M12 12v0.01M12 18.5v0.01", 2.6f)) }
    val Back by lazy { icon("Back", Stroke("M15 5l-7 7 7 7")) }
    val Close by lazy { icon("Close", Stroke("M6 6l12 12M18 6L6 18")) }
    val Captions by lazy {
        icon("Captions", Stroke(box(3f, 5.5f, 18f, 13f, 3.5f)), Stroke("M10.5 10.4a2 2 0 1 0 0 3.2M16.8 10.4a2 2 0 1 0 0 3.2"))
    }
    val AirPlay by lazy {
        icon(
            "AirPlay",
            Stroke("M6.5 16.5H6a2.5 2.5 0 0 1 -2.5 -2.5V8A2.5 2.5 0 0 1 6 5.5h12A2.5 2.5 0 0 1 20.5 8v6a2.5 2.5 0 0 1 -2.5 2.5h-0.5"),
            Stroke("M12 14.5l4.5 5h-9z")
        )
    }
    val PopOut by lazy { icon("PopOut", Stroke(box(3f, 5f, 18f, 14f, 3f)), Fill(box(12f, 11.5f, 6.5f, 5f, 1.3f))) }
    val PreviousMark by lazy { icon("PreviousMark", Stroke("M17.5 6.5v11L9.5 12zM6.5 6.5v11")) }
    val NextMark by lazy { icon("NextMark", Stroke("M6.5 6.5v11l8 -5.5zM17.5 6.5v11")) }
    val Bookmark by lazy { icon("Bookmark", Stroke("M7 4.5h10v15l-5 -3.8 -5 3.8z")) }
    val FullScreen by lazy { icon("FullScreen", Stroke("M4.5 9V4.5H9M15 4.5h4.5V9M19.5 15v4.5H15M9 19.5H4.5V15")) }
    val ExitFullScreen by lazy { icon("ExitFullScreen", Stroke("M9 4.5V9H4.5M19.5 9H15V4.5M15 19.5V15h4.5M4.5 15H9v4.5")) }
    val Speed by lazy { icon("Speed", Stroke("M4.5 16a8 8 0 1 1 15 0"), Stroke("M12 14.5l3.5 -4.5")) }
    val Pause by lazy { icon("Pause", Stroke("M8.5 5v14M15.5 5v14", 3.4f)) }
    val Play by lazy { icon("Play", Fill("M8 5.6c0 -1 1.1 -1.6 2 -1.1l9 6.4c0.8 0.5 0.8 1.7 0 2.2l-9 6.4c-0.9 0.5 -2 -0.1 -2 -1.1z")) }
    val Check by lazy { icon("Check", Stroke("M5 12.5l4.6 4.6L19 7.4", 2.4f)) }
    val Share by lazy { icon("Share", Stroke("M12 14.5V4M8 7.5L12 3.8l4 3.7M7 11H6a1.5 1.5 0 0 0 -1.5 1.5v6A1.5 1.5 0 0 0 6 20h12a1.5 1.5 0 0 0 1.5 -1.5v-6A1.5 1.5 0 0 0 18 11h-1")) }
    val Delete by lazy { icon("Delete", Stroke("M4.5 7h15M9.5 7V4.5h5V7M6.5 7l0.9 12.5h9.2L17.5 7M10 10.5v6M14 10.5v6")) }
    val Sound by lazy { icon("Sound", Stroke("M5 13.5a7 7 0 0 1 14 0v4"), Stroke("M5 13.5v4"), Stroke(box(3.5f, 14f, 4f, 6f, 1.8f)), Stroke(box(16.5f, 14f, 4f, 6f, 1.8f))) }
    val Film by lazy { icon("Film", Stroke(box(3.5f, 5.5f, 17f, 13f, 3f)), Stroke("M10.2 9.3v5.4l4.6 -2.7z")) }
    val Info by lazy { icon("Info", Stroke("M12 4a8 8 0 1 0 0.01 0zM12 11.3v4.7"), Stroke("M12 8.2v0.01", 2.4f)) }
    val Hash by lazy { icon("Hash", Stroke("M9.8 4.5l-1.900 15M16.100 4.500l-1.900 15M5 9.500h14.500M4.500 14.500H19")) }
    val Queue by lazy { icon("Queue", Stroke("M4.500 7h15M4.500 12h15M4.500 17h8.500")) }
    val Retry by lazy { icon("Retry", Stroke("M18.700 9.500a7.500 7.500 0 1 0 0.800 3.300M19.200 4.800v4.800h-4.800")) }
    val Warning by lazy { icon("Warning", Stroke("M12 4.500l8.500 14.700h-17zM12 10.200v4.200"), Stroke("M12 16.800v0.010", 2.4f)) }
}
