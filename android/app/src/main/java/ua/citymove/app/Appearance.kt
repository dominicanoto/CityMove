package ua.citymove.app

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import android.content.Context

object Appearance {
    var dark by mutableStateOf(true)
    var english by mutableStateOf(false)
    fun load(context: Context) {
        val p = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        dark = p.getBoolean("dark", true)
        english = p.getBoolean("english", false)
    }
    fun save(context: Context) {
        context.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit()
            .putBoolean("dark", dark).putBoolean("english", english)
            .apply()
    }
}

val CityBg get() = if (Appearance.dark) Color(0xFF101820) else Color(0xFFF2F6F8)
val CityPanel get() = if (Appearance.dark) Color(0xFF1B2832) else Color(0xFFFFFFFF)
val CityHeader get() = if (Appearance.dark) Color(0xFF173D50) else Color(0xFFDAEBF2)
val CityAccent get() = if (Appearance.dark) Color(0xFF46CCF2) else Color(0xFF006B91)
val CityText get() = if (Appearance.dark) Color(0xFFF0F5F8) else Color(0xFF152B37)
val CityMuted get() = if (Appearance.dark) Color(0xFFA5B7C2) else Color(0xFF526B79)
val CityLine get() = if (Appearance.dark) Color(0xFF344753) else Color(0xFFD0DEE5)
val CityGreen get() = if (Appearance.dark) Color(0xFF95C95C) else Color(0xFF46741F)

private val englishStrings = mapOf(
    "Розрахунково" to "Estimated", "Розрахунковий час" to "Estimated time", "Розклад руху" to "Timetable", "Орієнтовний графік за інтервалами; офіційні часи окремих поїздів не опубліковані." to "Estimated timetable based on headways; official individual train times are not published.",
    "Список метро" to "Metro list", "Список трамваїв" to "Tram list", "Список тролейбусів" to "Trolleybus list", "Список автобусів" to "Bus list", "Список маршрутів" to "Route list", "Маршрути" to "Routes", "Улюблені" to "Favorites", "Налаштування" to "Settings",
    "Метро" to "Metro", "Трамвай" to "Tram", "Трамваї" to "Trams",
    "Тролейбус" to "Trolleybus", "Тролейбуси" to "Trolleybuses",
    "Автобус" to "Bus", "Автобуси" to "Buses", "Транспорт" to "Transport", "Усі" to "All",
    "Назад" to "Back", "Меню" to "Menu", "Пошук" to "Search", "Поділитися" to "Share",
    "Видалити з улюблених" to "Remove from favorites", "Додати до улюблених" to "Add to favorites",
    "Маршрут" to "Route", "Розклад" to "Timetable", "Номер або зупинка" to "Number or stop",
    "Маршрутів не знайдено" to "No routes found", "Прямий" to "Forward", "Зворотний" to "Reverse",
    "Зупинки · архівний графік" to "Stops · archived timetable", "Зупинки · опублікований графік" to "Stops · published timetable",
    "Розклад недоступний" to "Timetable unavailable", "Зараз" to "Now",
    "через" to "in", "хв" to "min", "Години" to "Hours", "Хвилини" to "Minutes",
    "Пн–Сб" to "Mon–Sat", "Субота" to "Saturday", "Неділя" to "Sunday", "Знімок від" to "Snapshot date", "Будні" to "Weekdays", "Вихідні" to "Weekends", "Щоденно" to "Daily",
    "Наступне відправлення за графіком" to "Next scheduled departure",
    "Графік від" to "Schedule dated", "Оновлення публікації" to "Publication updated", "Дні не вказано" to "Days not specified", "Немає" to "Unavailable", "Можливі зміни руху." to "Service may change.",
    "Джерело розкладу" to "Timetable source", "Оновити дані" to "Refresh data",
    "Дані оновлено" to "Data refreshed", "Сервер недоступний" to "Server unavailable",
    "Розклади доступні без мережі." to "Timetables are available offline.",
    "Тема" to "Theme", "Темна" to "Dark", "Світла" to "Light", "Мова" to "Language",
    "Українська" to "Ukrainian", "Англійська" to "English",
    "Час для цієї зупинки не опубліковано." to "No timetable published for this stop.",
    "Орієнтовний час. Розраховано за сусідніми зупинками." to "Estimated time based on nearby stops.", "Орієнтовне відправлення" to "Estimated departure",
    "Кінцева цього напрямку. Відправлення дивіться у зворотному напрямку." to "End of this direction. See departures in the reverse direction.", "Зворотний напрямок" to "Reverse direction",
    "Джерело зупинок" to "Stop sequence source", "Поділитися маршрутом" to "Share route",
    "Цю зупинку не знайдено в графіку вибраного дня." to "This stop is not listed for the selected day.",
    "Розклад із джерела" to "Source timetable", "Дата чинності не вказана." to "Validity date not provided.",
    "Відправлення за графіком" to "Scheduled departures",
    "завтра" to "tomorrow", "дн" to "days",
    "За графіком" to "Scheduled", "Прибуття за графіком" to "Scheduled arrivals",
    "До наступної зупинки за графіком" to "To the next stop, scheduled",
    "На жаль, точний розклад для цієї зупинки зараз недоступний. Перепрошуємо за незручності." to "The exact timetable for this stop is currently unavailable. We apologize for the inconvenience.",
    "Перевіряємо дані GPS…" to "Checking GPS data…", "Прогноз за GPS" to "GPS estimate",
    "Оцінка за поточною швидкістю та напрямком руху." to "Estimated from current speed and direction.",
    "Приблизний час прибуття також недоступний. Немає достатніх свіжих GPS-даних." to "An estimated arrival is also unavailable. There is insufficient recent GPS data.",
    "Оновити прогноз" to "Refresh estimate", "Джерело GPS" to "GPS source",
    "Харків" to "Kharkiv", "Київ" to "Kyiv", "Версія GTFS" to "GTFS version",
    "Перший / останній" to "First / last", "Перший поїзд" to "First train", "Останній поїзд" to "Last train",
    "Дні не вказано" to "Days not specified", "Відправлення" to "Departure", "Прибуття" to "Arrival",
    "Дата рейсів" to "Service date",
    "Термін дії GTFS завершився. Потрібне оновлення розкладу." to "The GTFS feed has expired. A timetable update is needed.",
    "Для цього маршруту немає рейсів у завантаженому GTFS." to "No trips for this route in the downloaded GTFS feed.",
    "Розклад наявний для всіх зупинок" to "Timetable available at every listed stop",
    "Розклад є не для всіх зупинок" to "Timetable missing at some listed stops",
    "Розклад відсутній" to "No timetable available",
    "Повний" to "Complete", "Неповний" to "Partial", "Немає" to "None",
    "Інтервал руху між поїздами" to "Train headway", "Окремі часи кожного поїзда в джерелі відсутні." to "Individual train times are not published in this source.",
    "Інтервали лінії за періодами, а не час кожного поїзда на станції." to "Line headways by time of day, not exact departures at this station.",
    "Період" to "Period", "Хв:с" to "Min:sec", "Маршрути Харкова" to "Kharkiv routes"
)
fun tr(text: String): String = if (Appearance.english) englishStrings[text] ?: text else text

private val letters = mapOf(
    'а' to "a", 'б' to "b", 'в' to "v", 'г' to "h", 'ґ' to "g", 'д' to "d",
    'е' to "e", 'ж' to "zh", 'з' to "z", 'и' to "y", 'і' to "i", 'к' to "k",
    'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r",
    'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts",
    'ч' to "ch", 'ш' to "sh", 'щ' to "shch", 'ь' to "", 'й' to "i"
)
fun placeName(name: String): String {
    if (!Appearance.english) return name
    val expanded = name.replace("ст. м. ", "Metro ").replace("м. ", "Metro ")
        .replace("вул. ", "St. ").replace("пр. ", "Ave. ").replace("бул. ", "Blvd. ")
        .replace(Regex("""(\d+)-й"""), "$1")
        .replace("мікрорайон", "district")
    return buildString {
        expanded.forEachIndexed { i, c ->
            val lower = c.lowercaseChar()
            val initial = i == 0 || !expanded[i-1].isLetter()
            val value = when (lower) {
                'є' -> if (initial) "ye" else "ie"
                'ї' -> if (initial) "yi" else "i"
                'ю' -> if (initial) "yu" else "iu"
                'я' -> if (initial) "ya" else "ia"
                'й' -> if (initial) "y" else "i"
                else -> letters[lower]
            }
            if (value == null) append(c) else append(if (c.isUpperCase()) value.replaceFirstChar { it.uppercase() } else value)
        }
    }
}


