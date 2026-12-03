package app.capsule.focus.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Geometric square-cap, miter-join icons ported from the Capsule//Arena SVG sprite.
 */
object ArenaIcons {
    val Today by lazy { icon("Today", "M3 11L12 3l9 8M5 10v11h14V10") }
    val Duel by lazy { icon("Duel", "M4 4l11 11M4 4v4M4 4h4M20 4L9 15M20 4v4M20 4h-4M5 15l4 4M19 15l-4 4M3 21l4-4M21 21l-4-4") }
    val Goals by lazy { icon("Goals", "M5 22V3h14l-3 5 3 5H5") }
    val Leaderboard by lazy { icon("Leaderboard", "M3 21V11h6v10M9 21V4h6v17M15 21v-7h6v7M2 21h20") }
    val Insights by lazy { icon("Insights", "M3 3v18h18M7 15l4-5 3 3 6-7") }
    val Settings by lazy { icon("Settings", "M3 6h9M17 6h4M12 3h5v6h-5zM3 18h3M11 18h10M6 15h5v6H6z") }
    val Play by lazy { icon("Play", "M7 4v16l13-8z") }
    val Pause by lazy { icon("Pause", "M8 4v16M16 4v16") }
    val Reset by lazy { icon("Reset", "M20 12a8 8 0 1 1-3-6l3 3M20 3v6h-6") }
    val Plus by lazy { icon("Plus", "M12 4v16M4 12h16") }
    val Check by lazy { icon("Check", "M4 12l5 6L20 5") }
    val Trash by lazy { icon("Trash", "M3 6h18M9 6V3h6v3M6 6l1 15h10l1-15M10 10v7M14 10v7") }
    val ArrowRight by lazy { icon("ArrowRight", "M3 12h17M13 5l7 7-7 7") }
    val Streak by lazy { icon("Streak", "M12 2l2 6 4-2c3 7 1 15-6 16-7-1-9-8-5-13l2 3z") }
    val Bolt by lazy { icon("Bolt", "M13 2L4 14h7l-1 8 10-13h-7z") }
    val Target by lazy { icon("Target", "M12 3a9 9 0 1 0 9 9M12 8a4 4 0 1 0 4 4M12 12l9-9M16 3h5v5") }
    val Ghost by lazy { icon("Ghost", "M5 22V9l4-6h6l4 6v13l-3.5-3-3.5 3-3.5-3zM9 10v2M15 10v2") }
    val Clock by lazy { icon("Clock", "M8 3h8l5 5v8l-5 5H8l-5-5V8zM12 7v6h5") }
    val Alert by lazy { icon("Alert", "M12 3L2 21h20zM12 10v5M12 17.5v1") }
    val Success by lazy { icon("Success", "M3 3h18v18H3zM7 12l3 4 7-8") }
    val Friends by lazy { icon("Friends", "M5 4h7v7H5zM2 20v-5h13v5M16 5h4v6h-4M18 15h4v5") }
    val RankUp by lazy { icon("RankUp", "M5 13l7-8 7 8M5 20l7-8 7 8") }
    val RankDown by lazy { icon("RankDown", "M5 4l7 8 7-8M5 11l7 8 7-8") }
    val RankSame by lazy { icon("RankSame", "M5 9h14M5 15h14") }

    private fun icon(name: String, pathData: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = addPathNodes(pathData),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Square,
            strokeLineJoin = StrokeJoin.Miter,
        ).build()
}
