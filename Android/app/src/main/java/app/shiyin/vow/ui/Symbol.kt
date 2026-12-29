package app.shiyin.vow.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

// Small single-weight line drawings, on a 24 point grid. The surrounding
// controls, not the decorative paths, supply accessibility labels.
enum class Symbol(val path: String) {
    WRITE("M14 4H6Q3 4 3 7V18Q3 21 6 21H17Q20 21 20 18V10M11 14L13.8 13.2L22 5L19 2L10.8 10.2L10 14ZM17 4L20 7"),
    PENCIL("M4 20L8 19L21 6L18 3L5 16ZM15 6L18 9"),
    BOOK("M6 2H19Q20 2 20 3V18H6Q3 18 3 20V5Q3 2 6 2ZM3 20Q3 22 6 22H20M7 2V18M19 18V22"),
    KEY("M13 9H3L1 12L3 15L5 13L7 15L9 13L11 15H13A5.6 5.6 0 1 0 13 9ZM19 11.5A.8 .8 0 1 1 19 12.5A.8 .8 0 1 1 19 11.5"),
    HELP("M12 2A10 10 0 1 1 11.99 2ZM9 9C9 5.5 15 5.5 15 9C15 12 12 11.5 12 14M12 17V17.2"),
    SETTINGS("M10 2H14L14.6 4.5L16 5.1L18.3 3.8L21 6.5L19.6 8.8L20.2 10.1L22.5 10.5V14L20 14.6L19.4 16L20.7 18.2L18 21L15.8 19.6L14.5 20.2L14 22.5H10L9.5 20.2L8.2 19.6L6 21L3.3 18.2L4.6 16L4 14.6L1.5 14V10.5L3.8 10.1L4.4 8.8L3 6.5L5.7 3.8L8 5.1L9.4 4.5ZM12 8.7A3.5 3.5 0 1 0 12.01 8.7Z"),
    DOWN("M7 10L12 15L17 10"),
    UP("M7 15L12 10L17 15"),
    NEXT("M9 5L16 12L9 19"),
    BACK("M15.5 4L7.5 12L15.5 20"),
    LOCK("M6 10.5H18Q20 10.5 20 13V20Q20 22 18 22H6Q4 22 4 20V13Q4 10.5 6 10.5ZM7.5 10V6.5A4.5 4.5 0 0 1 16.5 6.5V10"),
    CLOSE("M5 5L19 19M5 19L19 5"),
    LOAD("M12 2V15M8 11L12 15L16 11M7 8H5Q3 8 3 10V19Q3 22 6 22H18Q21 22 21 19V10Q21 8 19 8H17"),
    SHARE("M12 15V2M8 6L12 2L16 6M7 9H5Q3 9 3 11V19Q3 22 6 22H18Q21 22 21 19V11Q21 9 19 9H17"),
    PLUS("M3 12H21M12 3V21"),
    CHECK("M5.5 12.3L10.2 17L18.8 6.8"),
    CLOCK("M12 2A10 10 0 1 1 11.99 2ZM12 6V12L8 14"),
    FIND("M10 2A8 8 0 1 1 9.99 2ZM16 16L22 22"),
    MORE("M4 11A1 1 0 1 1 3.99 11ZM12 11A1 1 0 1 1 11.99 11ZM20 11A1 1 0 1 1 19.99 11Z"),
    PROOF("M3 6H4M3 12H4M3 18H4M9 6H21M9 12H21M9 18H21"),
    GLOBE("M12 2A10 10 0 1 1 11.99 2ZM12 2A4.8 10 0 1 1 11.99 2ZM2 12H22M4 6.5H20M4 17.5H20"),
    COPY("M9 8H19Q21 8 21 10V20Q21 22 19 22H9Q7 22 7 20V10Q7 8 9 8ZM3 17V4Q3 2 5 2H15Q17 2 17 4V5"),
    LINK("M14 8C19 12 13 16 10 19C5 24 -2 17 3 12L6 9M10 16C5 12 11 8 14 5C19 0 26 7 21 12L18 15"),
    QR("M3 3H9V9H3ZM15 3H21V9H15ZM3 15H9V21H3ZM13 13H17V17H13V21M17 21H21V17M21 13H20M12 4V8M5 12H9"),
    SHIELD("M12 2L21 6V11C21 16 17 20 12 22C7 20 3 16 3 11V6ZM8 12L11 15L16 9"),
    PREVIEW("M8 2H17L21 6V20Q21 22 19 22H8Q6 22 6 20V4Q6 2 8 2ZM16 2V7H21M3 6H6M3 12H6M3 18H6M10 11H17M10 15H17M10 18H15"),
    DETAILS("M10 21H5Q3 21 3 19V4Q3 2 5 2H16L20 6V10M7 7H15M7 10H11M15 12A4 4 0 1 1 14.99 12ZM18 19L22 23"),
    TRACE("M5 2A2.5 2.5 0 1 1 4.99 2ZM5 7V8Q5 12 10 12H14Q19 12 19 16V17M19 17A2.5 2.5 0 1 1 18.99 17Z"),
    WARN("M10.4 4Q12 1 13.6 4L22 19Q23 21 20 21H4Q1 21 2 19ZM12 9V14M12 17V17.2"),
    SIGN("M2 17C15 8 11 0 8 8C3 21 14 18 16 10C18 5 12 5 12 10C12 20 20 16 22 11M3 20H21"),
    REMOVE("M3 6H21M9 6V3H15V6M5 6L6 20Q6 22 8 22H16Q18 22 18 20L19 6M10 10V18M14 10V18"),
    REFRESH("M20 10A8.5 8.5 0 1 0 20 15M15 10H21V4"),
    ARCHIVE("M2 3H22V8H2ZM4 8V19Q4 21 6 21H18Q20 21 20 19V8M9 12H15")
}

@Composable
fun Glyph(symbol: Symbol, size: Int = 21, color: Color = palette.ink, weight: Float = 1.75f, filled: Boolean = false) {
    val vector = remember(symbol, filled) {
        val path = when {
            filled && symbol == Symbol.BOOK -> "M6 1H20Q21 1 21 2V17H6Q4 17 4 19Q4 21 6 21H19V18H21V23H6Q2 23 2 19V5Q2 1 6 1ZM6 2V16H7.5V2Z"
            filled && symbol == Symbol.KEY -> "M11 9H2.5L0 12L3 15L5.5 13L8 15L10 13L11 15A6.5 6.5 0 1 0 11 9ZM19 10A2 2 0 1 1 18.99 10Z"
            else -> symbol.path
        }
        PathParser().parsePathString(path).toPath().apply { fillType = PathFillType.EvenOdd }
    }
    Canvas(Modifier.size(size.dp)) {
        scale(this.size.width / 24f, pivot = Offset.Zero) {
            if (filled) drawPath(vector, color)
            else drawPath(vector, color, style = Stroke(width = weight, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

