package br.com.parkingscheduler

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

internal val Navy = Color(0xFF102B49)
internal val Blue = Color(0xFF1C3D60)
internal val Orange = Color(0xFFFF7800)
internal val Slate = Color(0xFF64748B)
internal val Green = Color(0xFF16803D)
internal val Red = Color(0xFFDC2626)
internal val Amber = Color(0xFFD97706)

@Composable
internal fun ParkingTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Navy, onPrimary = Color.White,
            secondary = Blue, onSecondary = Color.White,
            secondaryContainer = Color(0xFFE1ECFA), onSecondaryContainer = Navy,
            tertiary = Orange, onTertiary = Navy,
            background = Color(0xFFF5F7FA), onBackground = Navy,
            surface = Color.White, onSurface = Navy,
            surfaceVariant = Color(0xFFEAF0F6), onSurfaceVariant = Color(0xFF4B5D75),
            error = Red, outline = Slate,
        ),
        shapes = Shapes(
            small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp),
        ),
        content = content,
    )
}

@Composable
internal fun AppIcon(id: Int, modifier: Modifier = Modifier) {
    Icon(painterResource(id), null, modifier.size(22.dp))
}

@Composable
internal fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
internal fun PageTitle(title: String, detail: String? = null) {
    Text(title, style = MaterialTheme.typography.headlineMedium)
    if (detail != null) Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun FullButton(label: String, enabled: Boolean = true, accent: Boolean = false, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = enabled,
        colors = if (accent) ButtonDefaults.buttonColors(containerColor = Orange, contentColor = Color(0xFF1B2430))
        else ButtonDefaults.buttonColors(),
    ) { Text(label) }
}
