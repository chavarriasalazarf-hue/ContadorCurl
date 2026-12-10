package mx.ipn.esime.contadorcurl.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mx.ipn.esime.contadorcurl.core.SeriesStatus

/** Colores de los mockups (y de la Figura 1 del informe). */
object Palette {
    val Guinda = Color(0xFF6B1D45)
    val GuindaSoft = Color(0xFFF2D9E5)
    val Teal = Color(0xFF0B6E77)
    val TealText = Color(0xFF0B5F67)
    val TealSoftText = Color(0xFF2F5154)
    val TealLight = Color(0xFFE3F2F2)
    val Background = Color(0xFFF7F5F6)
    val Surface = Color(0xFFFFFFFF)
    val Ink = Color(0xFF1D1B1C)
    val Muted = Color(0xFF5B5759)
    val RowLabel = Color(0xFF4A4648)
    val Divider = Color(0xFFECE8EA)
    val Disabled = Color(0xFFA39EA1)
    val GreenDot = Color(0xFF2E8B3E)
    val GreenText = Color(0xFF1E6B3A)
    val GreenBg = Color(0xFFE3F1E7)
    val AmberDot = Color(0xFFB86E00)
    val AmberText = Color(0xFF7A4100)
    val AmberBg = Color(0xFFFCEFD9)
    val RedBorder = Color(0xFF9B1C1C)
    val RedText = Color(0xFF8A1A1A)
    val RedSoftText = Color(0xFF6E2323)
    val RedBg = Color(0xFFFBE4E4)
}

@Composable
fun ContadorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Palette.Guinda,
            onPrimary = Color.White,
            secondary = Palette.Teal,
            onSecondary = Color.White,
            background = Palette.Background,
            onBackground = Palette.Ink,
            surface = Palette.Surface,
            onSurface = Palette.Ink,
        ),
        content = content,
    )
}

/** Ícono de historial (reloj con flecha), dibujado con trazo. */
val HistoryIcon: ImageVector = ImageVector.Builder(
    name = "historial",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    addPath(
        pathData = addPathNodes("M3 12a9 9 0 1 0 3-6.7 M3 4v5h5 M12 7v5l3 2"),
        stroke = SolidColor(Color.White),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    )
}.build()

/** Barra superior guinda; también pinta el área de la barra de estado. */
@Composable
fun Header(
    title: String,
    subtitle: String? = null,
    navigation: (@Composable () -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Palette.Guinda)
            .statusBarsPadding()
            .height(64.dp)
            .padding(start = if (navigation != null) 4.dp else 20.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        navigation?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) Text(subtitle, color = Palette.GuindaSoft, fontSize = 13.sp)
        }
        action?.invoke()
    }
}

@Composable
fun HeaderIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(icon, contentDescription = description, tint = Color.White)
    }
}

data class StatusColors(val text: Color, val background: Color)

fun SeriesStatus.colors(): StatusColors = when (this) {
    SeriesStatus.VALID -> StatusColors(Palette.GreenText, Palette.GreenBg)
    SeriesStatus.LOW_QUALITY -> StatusColors(Palette.AmberText, Palette.AmberBg)
    SeriesStatus.INTERRUPTED -> StatusColors(Palette.RedText, Palette.RedBg)
}

@Composable
fun StatusChip(status: SeriesStatus, large: Boolean = false) {
    val c = status.colors()
    Text(
        text = status.label,
        color = c.text,
        fontSize = if (large) 14.sp else 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .background(c.background, RoundedCornerShape(50))
            .padding(horizontal = if (large) 14.dp else 10.dp, vertical = if (large) 4.dp else 3.dp),
    )
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text.uppercase(),
        color = Palette.Muted,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

/** Tarjeta blanca redondeada que usan todas las pantallas. */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    contentPaddingDp: Int = 16,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Palette.Surface, RoundedCornerShape(18.dp))
            .padding(contentPaddingDp.dp),
        horizontalAlignment = horizontalAlignment,
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) { content() }
}
