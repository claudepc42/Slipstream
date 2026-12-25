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
    val Search by lazy { icon("Search", Stroke("M10.5 4.5a6 6 0 1 0 0.01 0zM15 15l4.5 4.5")) }
    val Person by lazy { icon("Person", Stroke("M12 4.5a3.7 3.7 0 1 0 0.01 0zM5 19.5a7 6.6 0 0 1 14 0")) }
    val People by lazy {
        icon("People", Stroke("M9.2 5.4a3.2 3.2 0 1 0 0.01 0zM3.4 18.8a5.8 5.6 0 0 1 11.6 0M15.6 5.7a3.2 3.2 0 0 1 0 5.8M17.4 13.9a5.7 5.5 0 0 1 3.2 4.9"))
    }
    val Playlist by lazy { icon("Playlist", Stroke("M4.5 6.5h12M4.5 11h9M4.5 15.5h5.5"), Stroke("M14 13.2v6.4l5.3 -3.2z")) }
    val Add by lazy { icon("Add", Stroke("M12 5.5v13M5.5 12h13")) }
    val History by lazy { icon("History", Stroke("M5.3 8.3a7.6 7.6 0 1 1 -0.8 4.7M4.7 4.6v4h4M12 8v4.4l3 1.8")) }
    val Insert by lazy { icon("Insert", Stroke("M17.5 17.5L7 7M7 14.5V7h7.5")) }
    val Filter by lazy { icon("Filter", Stroke("M4.5 8h6.9M16.6 8h2.9M4.5 16h2.9M12.6 16h6.9M14 5.5a2.5 2.5 0 1 0 0.01 0zM10 13.5a2.5 2.5 0 1 0 0.01 0z")) }
    val Download by lazy { icon("Download", Stroke("M12 4.5v10.5M7.5 10.8l4.5 4.5 4.5 -4.5M5 19.5h14")) }
    val Settings by lazy {
        icon("Settings", Stroke("M10.64 6.16L10.8 3.89L13.2 3.89L13.36 6.16L15.17 6.91L16.89 5.41L18.59 7.11L17.09 8.83L17.84 10.64L20.11 10.8L20.11 13.2L17.84 13.36L17.09 15.17L18.59 16.89L16.89 18.59L15.17 17.09L13.36 17.84L13.2 20.11L10.8 20.11L10.64 17.84L8.83 17.09L7.11 18.59L5.41 16.89L6.91 15.17L6.16 13.36L3.89 13.2L3.89 10.8L6.16 10.64L6.91 8.83L5.41 7.11L7.11 5.41L8.83 6.91zM12 9.3a2.7 2.7 0 1 0 0.01 0z"))
    }
    val Globe by lazy { icon("Globe", Stroke("M12 4a8 8 0 1 0 0.01 0zM4 12h16M12 4c-4.7 4.6 -4.7 11.4 0 16M12 4c4.7 4.6 4.7 11.4 0 16")) }
    val Edit by lazy { icon("Edit", Stroke("M4.8 19.2l1.1 -4.3L15.3 5.5a1.9 1.9 0 0 1 2.7 0l0.5 0.5a1.9 1.9 0 0 1 0 2.7L9.1 18.1zM13.3 7.5l3.2 3.2")) }
    val Reorder by lazy { icon("Reorder", Stroke("M8 18.5v-13M4.8 8.7L8 5.5l3.2 3.2M16 5.5v13M12.8 15.3l3.2 3.2 3.2 -3.2")) }
    val Handle by lazy { icon("Handle", Stroke("M6 9.5h12M6 14.5h12")) }
    val Shuffle by lazy {
        icon("Shuffle", Stroke("M4.5 7.5h2.5c4 0 5.5 9 9.5 9h3M4.5 16.5h2.5c1.5 0 2.6 -1.2 3.5 -2.8M13 10.3c0.9 -1.6 2 -2.8 3.5 -2.8h3M17 5l2.5 2.5L17 10M17 14l2.5 2.5L17 19"))
    }
    val Repeat by lazy { icon("Repeat", Stroke("M6 12.5v-2A3.5 3.5 0 0 1 9.5 7H19M16.5 4.5L19 7l-2.5 2.5M18 11.5v2a3.5 3.5 0 0 1 -3.5 3.5H5M7.5 14.5L5 17l2.5 2.5")) }
    val RepeatOne by lazy {
        icon("RepeatOne", Stroke("M6 12.5v-2A3.5 3.5 0 0 1 9.5 7H19M16.5 4.5L19 7l-2.5 2.5M18 11.5v2a3.5 3.5 0 0 1 -3.5 3.5H5M7.5 14.5L5 17l2.5 2.5"), Stroke("M11.2 10.9l1.3 -0.9v4"))
    }
    val External by lazy { icon("External", Stroke("M13.5 4.5h6v6M19.5 4.5L11.5 12.5M17.5 13.5v4a2 2 0 0 1 -2 2h-9a2 2 0 0 1 -2 -2v-9a2 2 0 0 1 2 -2h4")) }
    val Heart by lazy { icon("Heart", Stroke("M12 19.5C7 15.8 4 13 4 9.5A4.1 4.1 0 0 1 12 8a4.1 4.1 0 0 1 8 1.5C20 13 17 15.8 12 19.5z")) }
    val ThumbUp by lazy { icon("ThumbUp", Stroke("M7.5 10.5v9M4.5 10.5h3l3.9 -6.3c1.7 0 2.7 1.3 2.3 2.9L13.1 9.5h4.4a2 2 0 0 1 2 2.4l-1.2 6a2 2 0 0 1 -2 1.6H4.5z")) }
    val ThumbDown by lazy {
        icon("ThumbDown", Stroke("M16.5 13.5v-9M19.5 13.5h-3l-3.9 6.3c-1.7 0 -2.7 -1.3 -2.3 -2.9L10.9 14.5H6.5a2 2 0 0 1 -2 -2.4l1.2 -6a2 2 0 0 1 2 -1.6H19.5z"))
    }
    val Pin by lazy { icon("Pin", Stroke("M8.5 4.5h7M9.8 4.5v5.3L7 13.5h10l-2.8 -3.7V4.5M12 13.5v6")) }
    val Comment by lazy {
        icon("Comment", Stroke("M6 5h12a2.5 2.5 0 0 1 2.5 2.5v6.5a2.5 2.5 0 0 1 -2.5 2.5h-5.5l-4 3.5v-3.5H6a2.5 2.5 0 0 1 -2.5 -2.5V7.5A2.5 2.5 0 0 1 6 5z"))
    }
    val Reply by lazy { icon("Reply", Stroke("M9.5 6.5L5 11l4.5 4.5M5 11h8.5a5.5 5.5 0 0 1 5.5 5.5v1.5")) }
    val Eye by lazy { icon("Eye", Stroke("M3 12c2.5 -4.5 5.5 -6.5 9 -6.5s6.5 2 9 6.5c-2.5 4.5 -5.5 6.5 -9 6.5S5.5 16.5 3 12zM12 9.3a2.7 2.7 0 1 0 0.01 0z")) }
    val Flash by lazy { icon("Flash", Stroke("M13.5 3.5L6 13.5h5.5l-1 7L18 10.5h-5.5z")) }
    val FlashOff by lazy { icon("FlashOff", Stroke("M9.5 8.8l4 -5.3 -1 7H18l-2.6 3.5M13.3 16.8l-2.8 3.7 1 -7H6l1.5 -2M4.5 4.5l15 15")) }
    val Image by lazy { icon("Image", Stroke(box(3.5f, 5f, 17f, 14f, 3f)), Stroke("M4 16.5l4.8 -4.8 4 4 2.5 -2.5 4.7 4.7"), Stroke("M15.7 8.9v0.01", 2.4f)) }
    val Bell by lazy { icon("Bell", Stroke("M6 16V11a6 6 0 0 1 12 0v5l1.5 2h-15zM10.3 20.5h3.4")) }
    val Palette by lazy {
        icon("Palette", Stroke("M12 4a8 8 0 1 0 0 16c1.4 0 2 -1 1.7 -2.2 -0.4 -1.6 0.5 -2.8 2.1 -2.8H17.3A2.7 2.7 0 0 0 20 12.1C20 7.6 16.5 4 12 4z"), Stroke("M8 12v0.01M9.8 8.3v0.01M14 7.7v0.01", 2.4f))
    }
    val Backup by lazy {
        icon("Backup", Stroke("M4.5 15v3a1.5 1.5 0 0 0 1.5 1.5h12a1.5 1.5 0 0 0 1.5 -1.5v-3M9 13V4.8M6.2 7.5L9 4.7l2.8 2.8M15 4.7V13M12.2 10.2l2.8 2.8 2.8 -2.8"))
    }
    val Bug by lazy {
        icon("Bug", Stroke("M9 8.5a3 3 0 0 1 6 0M7.5 8.5h9v6a4.5 4.5 0 0 1 -9 0zM7.5 12h-3.5M16.5 12h3.5M7.5 9L5 6.7M16.5 9L19 6.7M7.9 16.3L5.5 18.5M16.1 16.3l2.4 2.2M12 8.5V19"))
    }
    val Update by lazy { icon("Update", Stroke("M12 4.5v8.5M8.3 9.5L12 13.2l3.7 -3.7M4.8 13.5a7.3 7.3 0 0 0 14.4 0")) }
    val Copy by lazy { icon("Copy", Stroke(box(8.5f, 8.5f, 11f, 11f, 2.5f)), Stroke("M5.5 15.5a1 1 0 0 1 -1 -1V6.8A2.3 2.3 0 0 1 6.8 4.5h7.7a1 1 0 0 1 1 1")) }
    val Down by lazy { icon("Down", Stroke("M6.5 9.5l5.5 5.5 5.5 -5.5")) }
    val Up by lazy { icon("Up", Stroke("M6.5 14.5l5.5 -5.5 5.5 5.5")) }
    val Next by lazy { icon("Next", Stroke("M9.5 6.5l5.5 5.5 -5.5 5.5")) }
    val Folder by lazy { icon("Folder", Stroke("M4 7.5A1.5 1.5 0 0 1 5.5 6h4l2 2.5h7a1.5 1.5 0 0 1 1.5 1.5v7a1.5 1.5 0 0 1 -1.5 1.5h-13A1.5 1.5 0 0 1 4 17z")) }
    val File by lazy { icon("File", Stroke("M7.5 4h6L18 8.5v10a1.5 1.5 0 0 1 -1.5 1.5h-9A1.5 1.5 0 0 1 6 18.5v-13A1.5 1.5 0 0 1 7.5 4zM13.5 4v4.5H18")) }
    val Home by lazy { icon("Home", Stroke("M4 11.3L12 4.5l8 6.8M6.5 9.5v8.5a1 1 0 0 0 1 1h9a1 1 0 0 0 1 -1V9.5")) }
    val Light by lazy {
        icon("Light", Stroke("M12 8.4a3.6 3.6 0 1 0 0.01 0zM12 3.8v1.4M12 18.8v1.4M3.8 12h1.4M18.8 12h1.4M6.2 6.2l1 1M16.8 16.8l1 1M17.8 6.2l-1 1M7.2 16.8l-1 1"))
    }
    val Volume by lazy { icon("Volume", Stroke("M4.5 10v4h3l4.5 4V6L7.5 10zM15 9.5a3.6 3.6 0 0 1 0 5M17.3 7a7 7 0 0 1 0 10")) }
    val Mute by lazy { icon("Mute", Stroke("M4.5 10v4h3l4.5 4V6L7.5 10zM15.5 9.7l4.6 4.6M20.1 9.7l-4.6 4.6")) }
    val Fit by lazy { icon("Fit", Stroke(box(3.5f, 6f, 17f, 12f, 2.5f)), Stroke("M7.2 12h9.6M9.2 10l-2 2 2 2M14.8 10l2 2 -2 2")) }
    val Chapters by lazy { icon("Chapters", Stroke("M12 6.5h7.5M12 12h7.5M12 17.5h7.5"), Stroke("M4.7 6.5h3M4.7 12h3M4.7 17.5h3")) }
    val Star by lazy { icon("Star", Stroke("M12 4.3L14.06 9.67L19.8 9.97L15.33 13.58L16.82 19.13L12 16L7.18 19.13L8.67 13.58L4.2 9.97L9.94 9.67z")) }
    val Music by lazy { icon("Music", Stroke("M7 14.8a2.4 2.4 0 1 0 0.01 0zM16.5 12.8a2.4 2.4 0 1 0 0.01 0zM9.4 17.2V6.5l9.5 -2v10.7")) }
    val Kodi by lazy { icon("Kodi", Stroke("M12 4.2l7.8 7.8 -7.8 7.8L4.2 12z"), Stroke("M12 8.7l3.3 3.3 -3.3 3.3L8.7 12z")) }
    val Feed by lazy { icon("Feed", Stroke("M5 5a14 14 0 0 1 14 14M5 11a8 8 0 0 1 8 8"), Stroke("M6 18v0.01", 2.4f)) }
    val Fire by lazy {
        icon("Fire", Stroke("M12 20.5c-3.7 0 -6 -2.4 -6 -5.6 0 -3.5 3 -4.8 3.3 -8.4 2.3 1 3.4 2.9 3.3 5.1 0.9 -0.5 1.5 -1.3 1.7 -2.5 2.3 1.7 3.7 3.7 3.7 5.8 0 3.2 -2.3 5.6 -6 5.6z"))
    }
    val Calendar by lazy { icon("Calendar", Stroke(box(4f, 5.5f, 16f, 14f, 3f)), Stroke("M4 10h16M8.5 3.8v3.4M15.5 3.8v3.4")) }
    val Lock by lazy { icon("Lock", Stroke(box(5.5f, 10.5f, 13f, 9.5f, 2.5f)), Stroke("M8.3 10.5V8a3.7 3.7 0 0 1 7.4 0v2.5")) }
    val Minus by lazy { icon("Minus", Stroke("M5.5 12h13")) }
    val Grid by lazy { icon("Grid", Stroke(box(4.500f, 4.500f, 6f, 6f, 1.800f)), Stroke(box(13.500f, 4.500f, 6f, 6f, 1.800f)), Stroke(box(4.500f, 13.500f, 6f, 6f, 1.800f)), Stroke(box(13.500f, 13.500f, 6f, 6f, 1.800f))) }
    val CheckAll by lazy { icon("CheckAll", Stroke("M3.5 13l3.8 3.8 7.7 -8.300M12 15.800l1 1 7.700 -8.300", 1.9f)) }
    val Asterisk by lazy { icon("Asterisk", Stroke("M12 5v14M5.940 8.500l12.120 7M5.940 15.500l12.120 -7")) }
    val School by lazy { icon("School", Stroke("M12 5.300L2.800 9.800 12 14.300l9.200 -4.500zM6.500 11.800v4.200c1.600 1.500 3.400 2.300 5.500 2.300s3.900 -0.800 5.500 -2.300v-4.200M21.200 9.800v5")) }
    val Dumbbell by lazy { icon("Dumbbell", Stroke("M4 9.500v5M7.200 7v10M7.200 12h9.600M16.800 7v10M20 9.500v5")) }
    val Planet by lazy { icon("Planet", Stroke("M12 7a5 5 0 1 0 0.010 0zM7.300 10.300c-3 2 -4.700 4.100 -4.200 5.300 0.700 1.600 5.300 0.800 10.200 -1.700s8.300 -5.700 7.600 -7.300c-0.500 -1.100 -2.500 -1.100 -5.200 -0.300")) }
    val Laptop by lazy { icon("Laptop", Stroke(box(5f, 5.5f, 14f, 10f, 2f)), Stroke("M3 18.800h18")) }
    val Gamepad by lazy {
        icon(
            "Gamepad",
            Stroke("M7.600 7.200h8.800a4.400 4.400 0 0 1 4.300 3.500l0.900 4.300a2.400 2.400 0 0 1 -4.200 2L15.300 14.700H8.700l-2.100 2.300a2.400 2.400 0 0 1 -4.200 -2l0.900 -4.300A4.400 4.400 0 0 1 7.600 7.200zM8.300 9.600v2.800M6.900 11h2.800"),
            Stroke("M15 12.100v0.010M17.100 10.200v0.010", 2.2f)
        )
    }
    val Bike by lazy { icon("Bike", Stroke("M6 12.300a3.500 3.500 0 1 0 0.010 0zM18 12.300a3.500 3.500 0 1 0 0.010 0zM6 15.800l3.200 -6h5.500l3.300 6M9.200 9.800l3 6 2.500 -6M7.700 7.300h2.700M14.700 9.800l-1 -3h2.500")) }
    val Megaphone by lazy { icon("Megaphone", Stroke("M4 10.500v3A1.500 1.500 0 0 0 5.500 15H8l7.500 4V5L8 9H5.500A1.500 1.500 0 0 0 4 10.500zM8 15v4.500M18.500 9.500a4 4 0 0 1 0 5")) }
    val Car by lazy {
        icon("Car", Stroke("M5.300 11.500l1.500 -4.200A2 2 0 0 1 8.700 6h6.600a2 2 0 0 1 1.900 1.300l1.500 4.200M4 13a1.500 1.500 0 0 1 1.500 -1.500h13A1.500 1.500 0 0 1 20 13v4.500H4zM6.200 17.500v1.500M17.800 17.500v1.500"), Stroke("M7.500 14.500v0.010M16.500 14.500v0.010", 2.2f))
    }
    val Motorcycle by lazy { icon("Motorcycle", Stroke("M5.800 12.700a3.300 3.300 0 1 0 0.010 0zM18.200 12.700a3.300 3.300 0 1 0 0.010 0zM5.800 16h5.200c0.300 -2.600 1.700 -4.400 4.500 -5.200M4.500 9.500h4l2 1.800h5M18.200 16L15 7.500h-2.500")) }
    val Trend by lazy { icon("Trend", Stroke("M4 16.500l5.500 -5.500 3.500 3.500 7 -7M15 7.500h5v5")) }
    val Clapper by lazy { icon("Clapper", Stroke("M4 11h16v7a1.500 1.500 0 0 1 -1.500 1.500h-13A1.500 1.500 0 0 1 4 18zM4 11L3.300 7.600l15.700 -3.300 0.700 3.300zM8.200 6.600l2.500 2.900M13.300 5.500l2.500 2.900")) }
    val Cloud by lazy { icon("Cloud", Stroke("M7.200 18.500h10.200a4 4 0 0 0 0.600 -7.950A6.200 6.200 0 0 0 6.200 9.900 4.350 4.350 0 0 0 7.200 18.500z")) }
    val Money by lazy { icon("Money", Stroke("M12 3.800v16.400M16.200 8.300c-0.700 -1.400 -2.200 -2.200 -4.200 -2.200 -2.400 0 -4 1.200 -4 2.900 0 4.200 8.400 1.800 8.400 6 0 1.800 -1.800 3 -4.400 3 -2.100 0 -3.700 -0.900 -4.400 -2.400")) }
    val Baby by lazy {
        icon("Baby", Stroke("M12 5.500a7 7 0 1 0 0.010 0zM12 5.500c-1.300 -1.300 -0.200 -2.900 1.200 -2.100M9.300 14.600a3.400 3.400 0 0 0 5.400 0M5.100 10.900a1.900 1.900 0 0 0 0 3.200M18.900 10.900a1.900 1.900 0 0 1 0 3.200"), Stroke("M9.500 11.400v0.010M14.500 11.400v0.010", 2.2f))
    }
    val Burger by lazy { icon("Burger", Stroke("M4.500 10.500c0 -3.400 3.300 -5.200 7.500 -5.200s7.500 1.800 7.500 5.200zM4 13.500h16M4.500 16.500h15a2.500 2.500 0 0 1 -2.500 2.500h-10a2.500 2.500 0 0 1 -2.500 -2.500z")) }
    val Smile by lazy { icon("Smile", Stroke("M12 4a8 8 0 1 0 0.010 0zM8.400 13.800a4.200 4.200 0 0 0 7.200 0"), Stroke("M9.300 9.900v0.010M14.700 9.900v0.010", 2.4f)) }
    val Compass by lazy { icon("Compass", Stroke("M12 4a8 8 0 1 0 0.010 0zM15.600 8.400l-2.100 5.100 -5.100 2.100 2.100 -5.100z")) }
    val Cutlery by lazy { icon("Cutlery", Stroke("M6.500 4.500v4a2.250 2.250 0 0 0 4.500 0v-4M8.750 4.500v15M17 19.500v-15c-2.300 1 -3.200 3.400 -3.200 6.600v2.400H17")) }
    val Microphone by lazy { icon("Microphone", Stroke(box(9f, 3.500f, 6f, 11f, 3f)), Stroke("M5.500 11.500a6.500 6.500 0 0 0 13 0M12 18v2.500")) }
    val Radio by lazy { icon("Radio", Stroke(box(3.500f, 9f, 17f, 10.500f, 2.500f)), Stroke("M6.500 9L17 4.300M8.700 12a2.250 2.250 0 1 0 0.010 0zM14.200 12.500h3.300M14.200 16h3.300")) }
    val Cart by lazy { icon("Cart", Stroke("M3.500 5h2.200l2 10.500h9.600L19.300 8.300H6.400"), Stroke("M9.200 19v0.010M15.900 19v0.010", 2.6f)) }
    val Clock by lazy { icon("Clock", Stroke("M12 4a8 8 0 1 0 0.010 0zM12 7.800V12l3 1.800")) }
    val Briefcase by lazy { icon("Briefcase", Stroke(box(3.500f, 8f, 17f, 11.500f, 2.500f)), Stroke("M8.500 8V6.500A1.500 1.500 0 0 1 10 5h4a1.500 1.500 0 0 1 1.500 1.500V8M3.500 13h17")) }
    val Tv by lazy { icon("Tv", Stroke(box(3.500f, 7.500f, 17f, 11.500f, 2.500f)), Stroke("M8.500 3.800L12 7.300l3.500 -3.500")) }
    val LiveTv by lazy { icon("LiveTv", Stroke(box(3.500f, 7.500f, 17f, 11.500f, 2.500f)), Stroke("M8.500 3.800L12 7.300l3.500 -3.500M10.500 11v4.500l3.700 -2.250z")) }
    val Paw by lazy {
        icon(
            "Paw",
            Stroke("M12 12c-2.500 0 -4.900 2.800 -4.900 5 0 1.600 1.100 2.400 2.400 2.400 0.900 0 1.600 -0.500 2.500 -0.500s1.600 0.500 2.500 0.500c1.300 0 2.400 -0.800 2.400 -2.400 0 -2.200 -2.400 -5 -4.900 -5z"),
            Stroke("M5.500 11.200v0.010M9.200 7.200v0.010M14.800 7.200v0.010M18.500 11.200v0.010", 3.2f)
        )
    }
    val Channels by lazy { icon("Channels", Stroke(box(3.500f, 10.500f, 17f, 9f, 2.500f)), Stroke("M5.500 7.500h13M7.500 4.500h9M10.500 12.800v4.400l3.700 -2.200z")) }
    val New by lazy { icon("New", Stroke("M12 4a8 8 0 1 0 0.010 0zM12 8.500v7M8.500 12h7")) }
    val Podcast by lazy { icon("Podcast", Stroke("M8.300 15.400a5 5 0 1 1 7.400 0M6.200 18.400a8.700 8.700 0 1 1 11.600 0M12 10.500a1.600 1.600 0 1 0 0.010 0zM12 14.800v5.700")) }
    val Blank by lazy { icon("Blank", Stroke(box(6f, 4f, 12f, 16f, 2.500f))) }
    val Hourglass by lazy { icon("Hourglass", Stroke("M6.500 4h11M6.500 20h11M8 4v3.200c0 2 4 3 4 4.800s-4 2.800 -4 4.800V20M16 4v3.200c0 2 -4 3 -4 4.800s4 2.800 4 4.800V20")) }
    val Rewind by lazy { icon("Rewind", Stroke("M11.500 6.500v11L4 12zM19.500 6.500v11L12 12z")) }
    val Forward by lazy { icon("Forward", Stroke("M12.500 6.500v11L20 12zM4.500 6.500v11L12 12z")) }
}
