package ua.citymove.app

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun metroLineColor(number: String): Color = when (number.removePrefix("М").removePrefix("M")) {
    "1" -> if (Appearance.dark) Color(0xFFFA6268) else Color(0xFFBE2834)
    "2" -> if (Appearance.dark) Color(0xFF42A9EF) else Color(0xFF126CAD)
    "3" -> if (Appearance.dark) Color(0xFF55C77B) else Color(0xFF207A40)
    else -> Color(0xFF607D8B)
}

fun listTitle(type: String): String = tr(when (type) {
    "metro" -> "Список метро"
    "tram" -> "Список трамваїв"
    "trolleybus" -> "Список тролейбусів"
    "bus" -> "Список автобусів"
    else -> "Список маршрутів"
})

@Composable
fun HomeNavigation(selected: String, expanded: Boolean, city: String, onCityChange: (String) -> Unit, onExpand: () -> Unit, onOpen: (String) -> Unit) {
    val railShape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp)
    val railWidth by animateDpAsState(if (expanded) 196.dp else 84.dp, label = "Rail width")
    Row(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.fillMaxHeight().width(railWidth).clip(railShape).background(CityPanel)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onExpand)
            .padding(horizontal = 10.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("metro", "trolleybus", "bus", "tram").forEach { type ->
                    RailItem(type, typeLabel(type), selected == type, expanded) { onOpen(type) }
                }
            }
            Spacer(Modifier.weight(1f).fillMaxWidth())
            RailItem("settings", tr("Налаштування"), selected == "settings", expanded) { onOpen("settings") }
        }
        Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("CITY", color = CityText, fontSize = 36.sp, fontWeight = FontWeight.Light, letterSpacing = 3.sp)
                Text("MOVE", color = CityAccent, fontSize = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(KHARKIV, KYIV).forEach { item ->
                        FilterChip(selected = city == item, onClick = { onCityChange(item) }, label = { Text(cityName(item)) })
                    }
                }
                Text(tr("Маршрути") + " · " + cityName(city), color = CityMuted, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(14.dp))
                TextButton(onClick = { onOpen("favorites") }) {
                    Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Улюблені"))
                }
            }
        }
    }
}

@Composable
private fun RailItem(type: String, label: String, selected: Boolean, expanded: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    val highlight = Color(0xFF87919A)
    Row(Modifier.fillMaxWidth().height(58.dp).clip(shape)
        .semantics { contentDescription = label }.clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center) {
        Box(Modifier.size(58.dp).clip(shape)
            .background(if (selected) highlight.copy(alpha = 0.24f) else Color.Transparent)
            .then(if (selected) Modifier.border(2.dp, highlight.copy(alpha = 0.65f), shape) else Modifier),
            contentAlignment = Alignment.Center) {
            if (type == "settings") Icon(Icons.Default.Settings, contentDescription = null, tint = CityText, modifier = Modifier.size(30.dp))
            else TransitIcon(type, Modifier.size(32.dp), CityText)
        }
        if (expanded) {
            Text(label, Modifier.padding(start = 8.dp), color = CityText,
                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
