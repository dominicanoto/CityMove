package ua.citymove.app

import android.content.Intent
import android.os.Bundle
import android.net.ConnectivityManager
import android.net.Network
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.room.Room
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

class MainActivity : ComponentActivity() {
    private var dataReady by mutableStateOf(false)
    private val patterns by lazy { loadPatterns(applicationContext) }
    private val kyivFeed by lazy { loadKyivFeed(applicationContext) }
    private val db by lazy { Room.databaseBuilder(applicationContext, CityDatabase::class.java, "citymove.db").build() }
    private val connectivity by lazy { getSystemService(ConnectivityManager::class.java) }
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            lifecycleScope.launch { RouteData.refresh(db.dao()) }
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Appearance.load(this)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.rgb(0, 61, 82)),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.rgb(9, 14, 18)))
        lifecycleScope.launch { RouteData.initialize(db.dao(), applicationContext); dataReady = true; RouteData.refresh(db.dao()) }
        setContent { CityTheme { SideEffect {
            val bar = if (Appearance.dark) SystemBarStyle.dark(android.graphics.Color.rgb(23, 61, 80)) else SystemBarStyle.light(android.graphics.Color.rgb(218, 235, 242), android.graphics.Color.rgb(218, 235, 242))
            enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = if (Appearance.dark) SystemBarStyle.dark(android.graphics.Color.rgb(16, 24, 32)) else SystemBarStyle.light(android.graphics.Color.rgb(242, 246, 248), android.graphics.Color.rgb(242, 246, 248)))
        }; CityMoveScreen() } }
    }
    override fun onStart() { super.onStart(); connectivity.registerDefaultNetworkCallback(networkCallback) }
    override fun onStop() { connectivity.unregisterNetworkCallback(networkCallback); super.onStop() }

    private fun shareRoute(route: CachedRoute) {
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "CityMove · " + typeLabel(route.type) + " №" + routeNumber(route) + "\n" + route.name)
        startActivity(Intent.createChooser(intent, tr("Поділитися маршрутом")))
    }

    @Composable
    private fun CityMoveScreen() {
        val routes by db.dao().routes().collectAsState(initial = emptyList())
        val favorites by db.dao().favorites().collectAsState(initial = emptyList())
        var city by rememberSaveable { mutableStateOf(getSharedPreferences("city_selection", MODE_PRIVATE).getString("city", KHARKIV) ?: KHARKIV) }
        var page by rememberSaveable { mutableStateOf("home") }
        var selectedHome by rememberSaveable { mutableStateOf("") }
        var railExpanded by rememberSaveable { mutableStateOf(false) }
        var type by rememberSaveable { mutableStateOf("tram") }
        var favoritesOnly by rememberSaveable { mutableStateOf(false) }
        var searchOpen by rememberSaveable { mutableStateOf(false) }
        var query by rememberSaveable { mutableStateOf("") }
        var routeId by rememberSaveable { mutableStateOf(0L) }
        var direction by rememberSaveable { mutableStateOf("") }
        var day by rememberSaveable { mutableStateOf("") }
        var stopIndex by rememberSaveable { mutableStateOf(0) }
        var selectedStopName by rememberSaveable { mutableStateOf("") }
        var status by remember { mutableStateOf("") }
        val scope = rememberCoroutineScope()
        val now = KyivNow()
        val route = routes.find { it.id == routeId }
        val scheduleQualities = remember(routes) {
            routes.associate { r -> r.id to scheduleQuality(r, if (r.city == KHARKIV) patterns[r.type + ":" + r.number] else null) }
        }
        val routeWithLocalTimings = remember(route?.id, route?.stops) { route?.let { loadKyivRouteTrips(applicationContext, it) } }
        val schedules = remember(routeWithLocalTimings?.stops, now.toLocalDate()) {
            routeWithLocalTimings?.let { current ->
                val raw = when {
                    current.city == KYIV && current.type == "metro" -> kyivMetroClockSchedules(current)
                    current.city == KYIV -> kyivSchedules(current, kyivFeed, now.toLocalDate())
                    else -> completeSchedules(current, patterns[current.type + ":" + current.number])
                }
                if (current.city == KHARKIV && current.type != "metro") raw.map(::fillKharkivScheduleGaps) else raw
            } ?: emptyList()
        }
        val directions = remember(schedules, route?.id) { schedules.map { it.key.direction }.distinct().take(2) }
        val activeDirection = direction.takeIf { it in directions } ?: directions.firstOrNull().orEmpty()
        val variants = remember(schedules, activeDirection) { schedules.filter { it.key.direction == activeDirection } }
        val days = variants.map { it.key.day }.distinct()
        val preferredDay = when (now.dayOfWeek) {
            java.time.DayOfWeek.SATURDAY -> "Субота"
            java.time.DayOfWeek.SUNDAY -> "Неділя"
            else -> "Будні"
        }
        val activeDay = day.takeIf { it in days } ?: days.find { it == preferredDay } ?: days.find { appliesToday(it, now) } ?: days.firstOrNull().orEmpty()
        val schedule = variants.filter { it.key.day == activeDay }.maxByOrNull { candidate -> candidate.stops.count { it.times.isNotEmpty() } } ?: variants.firstOrNull()
        fun goBack() {
            page = when (page) {
                "stop" -> "detail"
                "detail" -> "list"
                "list", "settings" -> "home"
                else -> "home"
            }
            if (page == "home") { searchOpen = false; query = ""; favoritesOnly = false }
        }
        fun openHomeSection(section: String) {
            selectedHome = section
            searchOpen = false
            query = ""
            favoritesOnly = section == "favorites"
            when (section) {
                "settings" -> page = "settings"
                "favorites" -> { type = "all"; page = "list" }
                else -> { type = section; page = "list" }
            }
        }
        fun toggleFavorite() {
            val current = route ?: return
            scope.launch {
                val favorite = Favorite(current.id)
                if (favorites.any { it.id == current.id }) db.dao().removeFavorite(favorite) else db.dao().addFavorite(favorite)
            }
        }
        BackHandler(enabled = page != "home") {
            if (page == "list" && searchOpen) { searchOpen = false; query = "" } else goBack()
        }
        Column(Modifier.fillMaxSize().background(CityBg).navigationBarsPadding()) {
            when(page) {
                "home" -> HomeNavigation(selectedHome, railExpanded, city,
                    { selected ->
                    city = selected
                    getSharedPreferences("city_selection", MODE_PRIVATE).edit().putString("city", selected).apply()
                    selectedHome = ""; query = ""; favoritesOnly = false
                }, { railExpanded = !railExpanded }, ::openHomeSection)
                "list" -> {
                    CityHeader(if (favoritesOnly) tr("Улюблені") else listTitle(type),
                        back = true, onBack = ::goBack,
                        onSearch = { searchOpen = !searchOpen; if (!searchOpen) query = "" })
                    if (searchOpen) OutlinedTextField(value = query, onValueChange = { query = it },
                        placeholder = { Text(tr("Номер або зупинка")) }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(12.dp))
                    ScheduleLegend(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
                    val filtered = routes.filter { r ->
                        r.city == city && (type == "all" || r.type == type) && (!favoritesOnly || favorites.any { it.id == r.id }) &&
                            (query.isBlank() || r.number.contains(query, true) || r.name.contains(query, true) || r.stops.contains(query, true))
                    }.sortedWith(compareBy<CachedRoute> { when(scheduleQualities[it.id] ?: ScheduleQuality.MISSING) { ScheduleQuality.COMPLETE -> 0; ScheduleQuality.PARTIAL -> 1; ScheduleQuality.MISSING -> 2 } }.thenBy { it.type }.thenBy { routeNumber(it).toIntOrNull() ?: Int.MAX_VALUE }.thenBy { it.number })
                    if (!dataReady && routes.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else if (filtered.isEmpty()) Box(Modifier.fillMaxWidth().padding(24.dp)) { Text(tr("Маршрутів не знайдено"), color = CityMuted) }
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(filtered, key = { it.id }) { r ->
                            RouteRow(r, if (r.city == KHARKIV) patterns[r.type + ":" + r.number] else null, scheduleQualities[r.id] ?: ScheduleQuality.MISSING) {
                                routeId = r.id; direction = ""; day = ""; stopIndex = 0; page = "detail"
                            }
                        }
                    }
                }
                "detail" -> {
                    CityHeader(if (route == null) tr("Маршрут") else typeLabel(route.type) + " №" + routeNumber(route),
                        back = true, onBack = ::goBack, routeType = route?.type, favorite = favorites.any { it.id == routeId },
                        onFavorite = ::toggleFavorite, onShare = { route?.let { shareRoute(it) } })
                    if (route != null && schedule != null) {
                        val fixes = if (route.type != "metro" && route.city == KHARKIV) routeLiveFixes(route) else emptyList()
                        val labels = directions.mapIndexed { index, _ -> tr(if (index == 0) "Прямий" else "Зворотний") }
                        CityTabs(labels, directions.indexOf(activeDirection).coerceAtLeast(0)) {
                            direction = directions[it]; day = ""; stopIndex = 0
                        }
                        Column(Modifier.fillMaxWidth().background(CityPanel).padding(16.dp)) {
                            Text(tr(if (directions.indexOf(activeDirection) == 0) "Прямий" else "Зворотний"), color = CityText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(tr(if (schedule.key.published) "Зупинки · опублікований графік" else "Зупинки · архівний графік"), color = CityMuted, style = MaterialTheme.typography.bodySmall)
                            val source = if (route.city == KHARKIV) patterns[route.type + ":" + route.number]?.source else null
                            if (source != null) {
                                val uri = LocalUriHandler.current
                                TextButton(onClick = { runCatching { uri.openUri(source) } }, contentPadding = PaddingValues(0.dp)) { Text(tr("Джерело зупинок")) }
                            }
                        }
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(schedule.stops.size) { index ->
                                val stop = schedule.stops[index]
                                val effective = if (route.type == "metro") schedule to index else scheduleAtStop(schedule, variants.filter { it.key.day == schedule.key.day }, index)
                                val effectiveStop = effective.first.stops[effective.second]
                                val next = nextDeparture(effectiveStop, schedule.key.day, now)
                                val scheduledNext = remember(variants, index, now.toEpochSecond() / 60) {
                                    if (route.type != "metro") nextGroundScheduled(variants, stop.name, now, if (route.city == KYIV) index else -1, includeEstimated = route.city == KHARKIV) else null
                                }
                                val delta = if (route.type != "metro") scheduledNext?.minutes else next?.let { ((minutes(it) - (now.hour*60 + now.minute)) % (24*60) + (24*60)) % (24*60) }
                                val liveMinutes = if (route.type != "metro")
                                    fixes.mapNotNull { estimateArrival(schedule.stops, index, it, now.toEpochSecond()) }.minOfOrNull { it.minutes }
                                    else null
                                StopRow(stop.name, index, schedule.stops.size, delta, if (route.type == "metro") metroLineColor(route.number) else CityGreen, stop.times.isEmpty() && stop.estimated.isNotEmpty(), route.type != "metro", liveMinutes, scheduledNext, if (stop.firstLastOnly) listOf(stop.firstTime, stop.lastTime).filter { it.isNotBlank() }.joinToString(" / ") else null) {
                                    stopIndex = index; selectedStopName = stop.name; day = schedule.key.day; page = "stop"
                                }
                            }
                        }
                    } else Box(Modifier.padding(20.dp)) {
                        Text(tr(when {
                            route?.city == KYIV && route.type != "metro" && now.toLocalDate() > kyivFeed.end -> "Термін дії GTFS завершився. Потрібне оновлення розкладу."
                            route?.city == KYIV && route.stops == "[]" -> "Для цього маршруту немає рейсів у завантаженому GTFS."
                            else -> "Розклад недоступний"
                        }), color = CityMuted)
                    }
                }
                "stop" -> {
                    CityHeader(if (route == null) tr("Розклад") else typeLabel(route.type) + " №" + routeNumber(route),
                        back = true, onBack = ::goBack, routeType = route?.type, favorite = favorites.any { it.id == routeId },
                        onFavorite = ::toggleFavorite, onShare = { route?.let { shareRoute(it) } })
                    if (route != null && schedule != null) {
                        val baseIndex = if (route.type == "metro") stopIndex else schedule.stops.indexOfFirst { it.name == selectedStopName }
                        val stop = schedule.stops.getOrNull(baseIndex)
                        if (stop != null) {
                            val selectableDays = days.filterNot { it.matches(Regex("""\d{4}-\d{2}-\d{2}""")) }
                            if (selectableDays.size > 1) CityTabs(selectableDays.map { dayLabel(it) }, selectableDays.indexOf(activeDay).coerceAtLeast(0)) { day = selectableDays[it] }
                            if (route.type == "metro" && stopIndex == schedule.stops.lastIndex && stop.times.isEmpty()) {
                                val reverse = schedules.firstOrNull { it.key.day == activeDay &&
                                    it.key.direction != schedule.key.direction && it.stops.firstOrNull()?.name == stop.name }
                                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(placeName(stop.name), color = CityText, style = MaterialTheme.typography.titleLarge)
                                    Text(tr("Кінцева цього напрямку. Відправлення дивіться у зворотному напрямку."), color = CityMuted)
                                    if (reverse != null) Button(onClick = { direction = reverse.key.direction; day = reverse.key.day; stopIndex = 0 }) {
                                        Text(tr("Зворотний напрямок"))
                                    }
                                }
                            } else {
                                val effective = if (route.type == "metro") schedule to baseIndex else
                                    scheduleAtStop(schedule, variants.filter { it.key.day == activeDay }, baseIndex)
                                Timetable(route, effective.first, effective.first.stops[effective.second], effective.second, now)
                            }
                        } else {
                            Box(Modifier.padding(20.dp)) { Text(tr("Цю зупинку не знайдено в графіку вибраного дня."), color = CityMuted) }
                        }
                    }
                }
                "settings" -> {
                    CityHeader(tr("Налаштування"), back = true, onBack = ::goBack)
                    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("CityMove", style = MaterialTheme.typography.headlineMedium, color = CityText)
                        Text(tr("Тема"), color = CityText, style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(true to "Темна", false to "Світла").forEach { (value, label) ->
                                FilterChip(colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CityAccent.copy(alpha = 0.22f), selectedLabelColor = CityText), selected = Appearance.dark == value, onClick = {
                                    Appearance.dark = value; Appearance.save(this@MainActivity)
                                }, label = { Text(tr(label)) })
                            }
                        }
                        Text(tr("Мова"), color = CityText, style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(false to "Українська", true to "Англійська").forEach { (value, label) ->
                                FilterChip(colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CityAccent.copy(alpha = 0.22f), selectedLabelColor = CityText), selected = Appearance.english == value, onClick = {
                                    Appearance.english = value; Appearance.save(this@MainActivity)
                                }, label = { Text(tr(label)) })
                            }
                        }
                        HorizontalDivider(color = CityLine)
                        Button(onClick = { scope.launch { status = if (RouteData.refresh(db.dao())) "Дані оновлено" else "Сервер недоступний" } }) { Text(tr("Оновити дані")) }
                        Text(tr(status), color = CityMuted)
                        Text(tr("Розклади доступні без мережі."), color = CityMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun RouteRow(route: CachedRoute, pattern: RoutePattern?, quality: ScheduleQuality, onClick: () -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)
        .clip(shape).background(CityPanel).clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).background((if (route.type == "metro") metroLineColor(route.number) else typeColor(route.type)).copy(alpha = 0.15f),
            androidx.compose.foundation.shape.RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            TransitIcon(route.type, Modifier.size(28.dp), if (route.type == "metro") metroLineColor(route.number) else typeColor(route.type))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(typeLabel(route.type) + " №" + routeNumber(route), Modifier.weight(1f), color = if (route.type == "metro") metroLineColor(route.number) else CityAccent,
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                ScheduleStatusDot(quality)
            }
            val ends = pattern?.directions?.firstOrNull()?.let { listOf(it.first(), it.last()) } ?: route.name.split(Regex("""\s+[-–—]\s+"""), limit = 2)
            Text(placeName(ends.first()), color = CityText, style = MaterialTheme.typography.titleMedium,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (ends.size > 1) Text("→  " + placeName(ends[1]), color = CityMuted,
                style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text("›", color = CityAccent, style = MaterialTheme.typography.headlineMedium)
    }
}
@Composable
private fun ScheduleStatusDot(quality: ScheduleQuality) {
    val label = when (quality) {
        ScheduleQuality.COMPLETE -> tr("Розклад наявний для всіх зупинок")
        ScheduleQuality.PARTIAL -> tr("Розклад є не для всіх зупинок")
        ScheduleQuality.MISSING -> tr("Розклад відсутній")
    }
    Box(Modifier.size(14.dp).background(scheduleQualityColor(quality), CircleShape)
        .semantics { contentDescription = label })
}
@Composable
private fun ScheduleLegend(modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(ScheduleQuality.COMPLETE to "Повний", ScheduleQuality.PARTIAL to "Неповний", ScheduleQuality.MISSING to "Немає").forEach { (quality,label) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(10.dp).background(scheduleQualityColor(quality), CircleShape))
                Text(tr(label), color = CityMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}
@Composable
private fun StopRow(name: String, index: Int, count: Int, minutes: Int?, lineColor: Color, estimated: Boolean, scheduled: Boolean, liveMinutes: Int?, scheduledNext: ScheduledNext?, firstLast: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 68.dp).padding(end = 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(56.dp).heightIn(min = 68.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                val x = size.width/2
                val top = if (index == 0) size.height/2 else 0f
                val bottom = if (index == count-1) size.height/2 else size.height
                drawLine(lineColor, Offset(x,top), Offset(x,bottom), 3.dp.toPx())
            }
            Box(Modifier.size(if (index == 0 || index == count-1) 26.dp else 18.dp)
                .background(if (index == 0 || index == count-1) lineColor else CityBg, CircleShape)
                .border(2.dp, lineColor, CircleShape), contentAlignment = Alignment.Center) {
            }
        }
        Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
            Text(placeName(name), color = CityText, style = MaterialTheme.typography.bodyLarge)
        }
        if (firstLast != null) {
            Column(horizontalAlignment = Alignment.End) {
                Text(firstLast.ifBlank { "—" }, color = CityAccent, style = MaterialTheme.typography.labelLarge)
                Text(tr("Перший / останній"), color = CityMuted, style = MaterialTheme.typography.labelSmall)
            }
        } else if (scheduled) {
            Column(horizontalAlignment = Alignment.End) {
                when {
                    liveMinutes != null -> {
                        Text("≈ " + liveMinutes + " " + tr("хв"), color = CityAccent, style = MaterialTheme.typography.labelLarge)
                        Text("GPS", color = CityMuted, style = MaterialTheme.typography.labelSmall)
                    }
                    minutes != null -> {
                        val display = (if (scheduledNext?.estimated == true) "≈ " else "") + if (scheduledNext != null && scheduledNext.dayOffset > 0) {
                            (if (scheduledNext.dayOffset == 1) tr("завтра") else "+" + scheduledNext.dayOffset + " " + tr("дн")) + " " + scheduledNext.time
                        } else if (minutes == 0) tr("Зараз") else tr("через") + " " + minutes + " " + tr("хв")
                        Text(display,
                            color = CityAccent, style = MaterialTheme.typography.labelLarge)
                        Text(tr(if (scheduledNext?.estimated == true) "Розрахунково" else "За графіком"), color = CityMuted, style = MaterialTheme.typography.labelSmall)
                    }
                    else -> {
                        Text("—", color = CityMuted, style = MaterialTheme.typography.labelLarge)
                        Text(tr("Немає даних"), color = CityMuted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        } else if (minutes != null) {
            Column(horizontalAlignment = Alignment.End) {
                Text((if (estimated) "≈ " else "") +
                    (if (minutes == 0) tr("Зараз") else tr("через") + " " + minutes + " " + tr("хв")),
                    color = CityAccent, style = MaterialTheme.typography.labelMedium)
                if (estimated) Text(tr("Розрахунково"), color = CityMuted, style = MaterialTheme.typography.labelSmall)
            }
        }

        Spacer(Modifier.width(8.dp))
        Text("›", color = CityAccent, style = MaterialTheme.typography.headlineMedium)
    }
    HorizontalDivider(Modifier.padding(start = 56.dp), color = CityLine)
}

@Composable
private fun ColumnScope.Timetable(route: CachedRoute, schedule: RouteSchedule, stop: StopTime, stopIndex: Int, now: ZonedDateTime) {
    val uri = LocalUriHandler.current
    Column(Modifier.fillMaxWidth().background(CityPanel).padding(16.dp)) {
        Text(placeName(stop.name), color = CityText, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text("→  " + directionName(schedule.key.direction), color = CityMuted, style = MaterialTheme.typography.bodyMedium)
        if (route.type != "metro" && stop.displayTimes.isNotEmpty()) {
            Text(tr("Розклад із джерела"), color = CityAccent, style = MaterialTheme.typography.labelLarge)
        }
          if (route.city == KYIV && route.type == "metro" && stop.estimated.isNotEmpty()) Text(tr("Орієнтовний графік за інтервалами; офіційні часи окремих поїздів не опубліковані."), color = CityAccent, style = MaterialTheme.typography.bodySmall)
          else if (stop.times.isEmpty() && stop.estimated.isNotEmpty()) Text(tr("Орієнтовний час. Розраховано за сусідніми зупинками."), color = CityAccent, style = MaterialTheme.typography.bodySmall)
    }
    if (stop.firstLastOnly) {
        var metroWeekend by remember(route.id, schedule.key, stop.name) { mutableStateOf(now.dayOfWeek == java.time.DayOfWeek.SATURDAY || now.dayOfWeek == java.time.DayOfWeek.SUNDAY) }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("Перший поїзд") + " · " + stop.firstTime.ifBlank { "—" }, color = CityText)
            Text(tr("Останній поїзд") + " · " + stop.lastTime.ifBlank { "—" }, color = CityText)
            if (stop.headways.isEmpty()) Text(tr("Дні не вказано"), color = CityMuted)
            if (stop.headways.isNotEmpty()) {
                Text(tr("Інтервал руху між поїздами"), color = CityAccent, style = MaterialTheme.typography.titleMedium)
                Text(tr("Інтервали лінії за періодами, а не час кожного поїзда на станції."), color = CityMuted, style = MaterialTheme.typography.bodySmall)
                Text(tr("Окремі часи кожного поїзда в джерелі відсутні."), color = CityMuted, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false to "Будні", true to "Вихідні").forEach { (weekend, label) ->
                        FilterChip(selected = weekend == metroWeekend, onClick = { metroWeekend = weekend }, label = { Text(tr(label)) })
                    }
                }
                Row(Modifier.fillMaxWidth().background(CityPanel).padding(vertical = 8.dp)) {
                    Text(tr("Період"), Modifier.weight(1f), color = CityMuted, style = MaterialTheme.typography.labelMedium)
                    Text(tr("Хв:с"), Modifier.weight(1f), color = CityMuted, style = MaterialTheme.typography.labelMedium)
                }
                stop.headways.forEach { item ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Text(item.period.replace("-", "–"), Modifier.weight(1f), color = CityText)
                        Text(formatHeadwayRange(if (metroWeekend) item.weekends else item.weekdays) + " " + tr("хв:с"), Modifier.weight(1f), color = CityText)
                    }
                    HorizontalDivider(color = CityLine)
                }
            }
            if (schedule.key.source.isNotBlank()) TextButton(onClick = { runCatching { uri.openUri(schedule.key.source) } }) {
                Text(tr("Джерело розкладу"))
            }
        }
        return
    }
    if (route.type != "metro" && stop.displayTimes.isEmpty()) {
        MissingGroundSchedule(route, schedule, stopIndex, now)
        return
    }
    val displayTimes = stop.displayTimes
    scheduledTravelMinutes(schedule, stopIndex)?.let { duration ->
        Text(tr("До наступної зупинки за графіком") + " · " + duration + " " + tr("хв"),
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = CityMuted)
    }
    if (route.type != "metro") Text(tr("Розклад руху"),
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = CityText)
    Row(Modifier.fillMaxWidth().background(CityPanel).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(tr("Години"), Modifier.width(72.dp), color = CityMuted, style = MaterialTheme.typography.labelLarge)
        Text(tr("Хвилини"), color = CityMuted, style = MaterialTheme.typography.labelLarge)
    }
    val next = nextDeparture(stop.copy(times = displayTimes, arrivals = emptyList()), schedule.key.day, now)
    if (stop.displayTimes.isEmpty()) {
        Text(tr("Час для цієї зупинки не опубліковано."), Modifier.padding(20.dp), color = CityMuted)
        return
    }
    val byHour = displayTimes.groupBy { it.substringBefore(":") }
    val initialHour = next?.substringBefore(":")?.let { byHour.keys.indexOf(it) } ?: 0
    val listState = remember(schedule.key, stop.name) { androidx.compose.foundation.lazy.LazyListState(initialHour.coerceAtLeast(0), 0) }
    LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = true), state = listState) {
        items(byHour.entries.toList()) { (hour, times) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(72.dp).heightIn(min = 52.dp).background(CityPanel), contentAlignment = Alignment.Center) {
                    Text(hour, color = if (next?.startsWith(hour + ":") == true) CityText else CityMuted,
                        style = MaterialTheme.typography.titleMedium)
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    times.chunked(6).forEach { chunk ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            chunk.forEach { time ->
                                val highlighted = time == next
                                Box(Modifier.weight(1f).height(34.dp).then(if (highlighted) Modifier.border(2.dp, CityAccent) else Modifier),
                                    contentAlignment = Alignment.Center) {
                                    Text(time.substringAfter(":"), color = if (highlighted) CityText else CityMuted,
                                        style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                            repeat(6 - chunk.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            HorizontalDivider(color = CityLine)
        }
        item {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("□  " + tr(if (stop.times.isEmpty() && stop.arrivals.isEmpty() && stop.estimated.isNotEmpty()) "Розрахунковий час" else "Розклад руху"), color = CityAccent, style = MaterialTheme.typography.bodySmall)
                if (schedule.key.notes.isNotBlank()) Text(schedule.key.notes, color = CityMuted, style = MaterialTheme.typography.bodySmall)
                Text(tr("Можливі зміни руху."), color = CityMuted, style = MaterialTheme.typography.bodySmall)
                if (schedule.key.source.isNotBlank()) TextButton(onClick = { runCatching { uri.openUri(schedule.key.source) } }) {
                    Text(tr("Джерело розкладу"))
                }
            }
        }
    }
}


private fun timetableSeconds(value: String?): Int? {
    val parts = value?.split(":") ?: return null
    if (parts.size !in 2..3) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val s = parts.getOrNull(2)?.toIntOrNull() ?: 0
    if (h !in 0..47 || m !in 0..59 || s !in 0..59) return null
    return h*3600 + m*60 + s
}

// A duration requires the same published trip ID at both stops.
private fun scheduledTravelMinutes(schedule: RouteSchedule, index: Int): String? {
    val current = schedule.stops.getOrNull(index) ?: return null
    val next = schedule.stops.getOrNull(index+1) ?: return null
    val nextTrips = next.trips.associateBy { it.id }
    val minutes = current.trips.mapNotNull { trip ->
        val departure = timetableSeconds(trip.departure) ?: return@mapNotNull null
        val arrival = timetableSeconds(nextTrips[trip.id]?.arrival) ?: return@mapNotNull null
        val seconds = arrival - departure
        if (seconds !in 1..10800) null else (seconds + 59)/60
    }.distinct().sorted()
    if (minutes.isEmpty()) return null
    return if (minutes.size == 1) minutes.first().toString() else minutes.first().toString() + "–" + minutes.last()
}

@Composable
private fun MissingGroundSchedule(route: CachedRoute, schedule: RouteSchedule, stopIndex: Int, now: ZonedDateTime) {
    val uri = LocalUriHandler.current
    var refresh by remember(route.id, schedule.key, stopIndex) { mutableStateOf(0) }
    var loading by remember(route.id, schedule.key, stopIndex) { mutableStateOf(false) }
    var estimate by remember(route.id, schedule.key, stopIndex) { mutableStateOf<LiveEstimate?>(null) }
    val canCheck = route.city == KHARKIV && schedule.stops.getOrNull(stopIndex)?.point != null && appliesToday(schedule.key.day, now)
    LaunchedEffect(route.id, schedule.key, stopIndex, refresh, canCheck) {
        estimate = null
        if (canCheck) {
            loading = true
            estimate = loadLiveEstimate(route, schedule, stopIndex)
            loading = false
        }
    }
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tr("На жаль, точний розклад для цієї зупинки зараз недоступний. Перепрошуємо за незручності."),
            color = CityText, style = MaterialTheme.typography.bodyLarge)
        when {
            loading -> Text(tr("Перевіряємо дані GPS…"), color = CityMuted)
            estimate != null -> {
                Text(tr("Прогноз за GPS") + " · ≈ " + estimate!!.minutes + " " + tr("хв"),
                    color = CityAccent, style = MaterialTheme.typography.titleLarge)
                Text(tr("Оцінка за поточною швидкістю та напрямком руху."), color = CityMuted)
            }
            else -> Text(tr("Приблизний час також недоступний. Немає достатніх свіжих GPS-даних."),
                color = CityMuted)
        }
        if (canCheck) TextButton(onClick = { refresh++ }, enabled = !loading) { Text(tr("Оновити прогноз")) }
        if (canCheck) TextButton(onClick = { runCatching { uri.openUri("https://gortransport.kharkov.ua/news/28238/") } }) {
            Text(tr("Джерело GPS"))
        }
    }
}


@Composable
private fun routeLiveFixes(route: CachedRoute): List<VehicleFix> {
    var fixes by remember(route.id) { mutableStateOf(emptyList<VehicleFix>()) }
    LaunchedEffect(route.id) {
        while (true) {
            fixes = loadVehicleFixes(route)
            kotlinx.coroutines.delay(30000)
        }
    }
    return fixes
}
