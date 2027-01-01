package com.neon.calendar

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

// Flagship Apple System Palette
val AppleRed = Color(0xFFFF3B30)
val AppleBlue = Color(0xFF0A84FF)
val AppleGreen = Color(0xFF30D158)
val AppleOrange = Color(0xFFFF9F0A)
val ApplePurple = Color(0xFFBF5AF2)
val ApplePalette = listOf(AppleRed, AppleBlue, AppleGreen, AppleOrange, ApplePurple)
val AppleTagNames = listOf("Personal", "Work", "Health", "Focus", "Social")

enum class AccentTheme(val title: String, val primary: Color, val secondary: Color) {
    APPLE_RED("Apple Red", Color(0xFFFF3B30), Color(0xFFFF6961)),
    ELECTRIC_BLUE("Electric Blue", Color(0xFF0A84FF), Color(0xFF5AC8FA)),
    EMERALD("Emerald", Color(0xFF30D158), Color(0xFF63E6BE)),
    MIDNIGHT_GOLD("Midnight Gold", Color(0xFFFF9F0A), Color(0xFFFFD60A)),
    COSMIC_PURPLE("Cosmic Purple", Color(0xFFBF5AF2), Color(0xFF9D4EDD))
}

enum class DayShapeStyle(val title: String) {
    SQUIRCLE("Squircle"),
    CIRCLE("Circle"),
    SWISS("Swiss Tile"),
    RING("Neon Ring");

    fun toShape(): Shape = when (this) {
        SQUIRCLE -> RoundedCornerShape(12.dp)
        CIRCLE -> CircleShape
        SWISS -> RoundedCornerShape(6.dp)
        RING -> RoundedCornerShape(13.dp)
    }
}

enum class CalendarTab(val label: String, val icon: ImageVector) {
    MONTH("Month", Icons.Rounded.CalendarMonth),
    TIMELINE("Timeline", Icons.Rounded.ViewWeek),
    AGENDA("Agenda", Icons.Rounded.ViewAgenda)
}

data class CalendarEvent(
    val id: Long = System.currentTimeMillis(),
    val date: LocalDate,
    val title: String,
    val startHour: Int = 10,
    val startMinute: Int = 0,
    val durationMinutes: Int = 60,
    val isAllDay: Boolean = false,
    val location: String = "",
    val notes: String = "",
    val colorIndex: Int = 1,
    val reminderMinutesBefore: Int = 10 // -1 = None, 0 = At time, 10, 30, 60
) {
    val color: Color get() = ApplePalette.getOrElse(colorIndex) { AppleBlue }

    fun formattedTime(): String {
        if (isAllDay) return "All-Day"
        val period = if (startHour < 12) "AM" else "PM"
        val h = when {
            startHour == 0 -> 12
            startHour > 12 -> startHour - 12
            else -> startHour
        }
        return String.format(Locale.US, "%d:%02d %s", h, startMinute, period)
    }
}

// Local Notification Receiver & Scheduler
class EventNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: "Upcoming Event"
        val body = intent.getStringExtra("body") ?: "Scheduled in Neon Calendar"
        val notifId = intent.getIntExtra("id", 0)

        val channelId = "neon_calendar_events"
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Event Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for scheduled Neon Calendar events"
            }
            nm.createNotificationChannel(channel)
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            notifId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPending)
            .build()

        nm.notify(notifId, notification)
    }
}

object EventReminderScheduler {
    fun schedule(context: Context, event: CalendarEvent) {
        cancel(context, event.id)
        if (event.reminderMinutesBefore < 0) return

        val hour = if (event.isAllDay) 9 else event.startHour
        val minute = if (event.isAllDay) 0 else event.startMinute
        val eventMillis = event.date.atTime(hour, minute)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val triggerAt = eventMillis - (event.reminderMinutesBefore * 60_000L)

        if (triggerAt <= System.currentTimeMillis()) return

        val body = buildString {
            append(event.formattedTime())
            if (event.location.isNotBlank()) append(" • ${event.location}")
        }

        val intent = Intent(context, EventNotificationReceiver::class.java).apply {
            putExtra("id", event.id.toInt())
            putExtra("title", event.title)
            putExtra("body", body)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            event.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
    }

    fun cancel(context: Context, eventId: Long) {
        val intent = Intent(context, EventNotificationReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            eventId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pending)
    }
}

object AppStore {
    private const val PREFS = "neon_calendar_v4"
    private const val KEY_EVENTS = "events_json"
    private const val KEY_THEME = "accent_theme"
    private const val KEY_SHAPE = "day_shape"

    fun loadTheme(context: Context): AccentTheme {
        val idx = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_THEME, 0)
        return AccentTheme.entries.getOrElse(idx) { AccentTheme.APPLE_RED }
    }

    fun saveTheme(context: Context, theme: AccentTheme) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_THEME, theme.ordinal).apply()
    }

    fun loadShape(context: Context): DayShapeStyle {
        val idx = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_SHAPE, 0)
        return DayShapeStyle.entries.getOrElse(idx) { DayShapeStyle.SQUIRCLE }
    }

    fun saveShape(context: Context, shape: DayShapeStyle) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_SHAPE, shape.ordinal).apply()
    }

    fun loadEvents(context: Context): List<CalendarEvent> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EVENTS, null)
            ?: return defaultEvents()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                CalendarEvent(
                    id = obj.getLong("id"),
                    date = LocalDate.parse(obj.getString("date")),
                    title = obj.getString("title"),
                    startHour = obj.optInt("startHour", 10),
                    startMinute = obj.optInt("startMinute", 0),
                    durationMinutes = obj.optInt("durationMinutes", 60),
                    isAllDay = obj.optBoolean("isAllDay", false),
                    location = obj.optString("location", ""),
                    notes = obj.optString("notes", ""),
                    colorIndex = obj.optInt("colorIndex", 1),
                    reminderMinutesBefore = obj.optInt("reminderMinutesBefore", 10)
                )
            }
        } catch (_: Exception) {
            defaultEvents()
        }
    }

    fun saveEvents(context: Context, events: List<CalendarEvent>) {
        val arr = JSONArray()
        events.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("date", e.date.toString())
                put("title", e.title)
                put("startHour", e.startHour)
                put("startMinute", e.startMinute)
                put("durationMinutes", e.durationMinutes)
                put("isAllDay", e.isAllDay)
                put("location", e.location)
                put("notes", e.notes)
                put("colorIndex", e.colorIndex)
                put("reminderMinutesBefore", e.reminderMinutesBefore)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_EVENTS, arr.toString()).apply()
    }

    private fun defaultEvents(): List<CalendarEvent> {
        val today = LocalDate.now()
        return listOf(
            CalendarEvent(1L, today, "Design Architecture", 9, 30, 90, false, "Studio A", "Year View & Shape Studio", 1, 10),
            CalendarEvent(2L, today, "Deep Work Sprint", 13, 0, 120, false, "Home Office", "Ship v4.1 flagship build", 4, 10),
            CalendarEvent(3L, today, "Evening Conditioning", 18, 0, 60, false, "Gym", "Strength & mobility", 2, 30),
            CalendarEvent(4L, today.plusDays(2), "Neon v4.1 Release", 10, 0, 60, true, "GitHub Actions", "Automated APK delivery", 0, 0)
        )
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val context = LocalContext.current
            var accentTheme by remember { mutableStateOf(AppStore.loadTheme(context)) }
            var dayShape by remember { mutableStateOf(AppStore.loadShape(context)) }

            NeonFlagshipTheme(accent = accentTheme.primary) {
                NeonCalendarV4(
                    accentTheme = accentTheme,
                    dayShape = dayShape,
                    onThemeChange = {
                        accentTheme = it
                        AppStore.saveTheme(context, it)
                    },
                    onShapeChange = {
                        dayShape = it
                        AppStore.saveShape(context, it)
                    }
                )
            }
        }
    }
}

@Composable
fun NeonFlagshipTheme(accent: Color, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) {
        darkColorScheme(
            primary = accent,
            background = Color(0xFF000000),
            surface = Color(0xFF141416),
            surfaceVariant = Color(0xFF242426),
            onBackground = Color(0xFFFFFFFF),
            onSurface = Color(0xFFFFFFFF),
            onSurfaceVariant = Color(0xFF8E8E93),
            outline = Color(0xFF2C2C2E)
        )
    } else {
        lightColorScheme(
            primary = accent,
            background = Color(0xFFF5F5F7),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFE9E9EE),
            onBackground = Color(0xFF0A0A0C),
            onSurface = Color(0xFF0A0A0C),
            onSurfaceVariant = Color(0xFF6E6E73),
            outline = Color(0xFFD1D1D6)
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun NeonCalendarV4(
    accentTheme: AccentTheme,
    dayShape: DayShapeStyle,
    onThemeChange: (AccentTheme) -> Unit,
    onShapeChange: (DayShapeStyle) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val isDark = isSystemInDarkTheme()
    val accent = accentTheme.primary

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { }
    )

    val today = remember { LocalDate.now() }
    val baseMonth = remember { YearMonth.from(today) }
    val initialPage = 1200
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { 2400 })
    val displayedMonth = remember(pagerState.currentPage) {
        baseMonth.plusMonths((pagerState.currentPage - initialPage).toLong())
    }

    var activeTab by remember { mutableStateOf(CalendarTab.MONTH) }
    var selectedDate by remember { mutableStateOf(today) }
    var showYearView by remember { mutableStateOf(false) }
    var yearViewYear by remember { mutableStateOf(today.year) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showAppearanceSheet by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<CalendarEvent?>(null) }
    var showEditorSheet by remember { mutableStateOf(false) }

    val events = remember { mutableStateListOf<CalendarEvent>().apply { addAll(AppStore.loadEvents(context)) } }
    fun persist() = AppStore.saveEvents(context, events)

    val dayEvents = remember(events.toList(), selectedDate) {
        events.filter { it.date == selectedDate }
            .sortedWith(compareByDescending<CalendarEvent> { it.isAllDay }.thenBy { it.startHour * 60 + it.startMinute })
    }

    val searchResults = remember(events.toList(), searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else events.filter {
            it.title.contains(searchQuery, true) ||
                it.location.contains(searchQuery, true) ||
                it.notes.contains(searchQuery, true)
        }.sortedBy { it.date }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Dynamic Ambient Aura synced with Custom Theme
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = if (isDark) 0.18f else 0.10f),
                            accentTheme.secondary.copy(alpha = if (isDark) 0.07f else 0.04f),
                            Color.Transparent
                        ),
                        center = Offset(220f, 0f),
                        radius = 900f
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Tappable Year Pill -> Opens Year View
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(accent.copy(alpha = 0.14f))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    yearViewYear = displayedMonth.year
                                    showYearView = !showYearView
                                }
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (showYearView) yearViewYear.toString()
                                else if (activeTab == CalendarTab.MONTH) displayedMonth.year.toString()
                                else selectedDate.year.toString(),
                                color = accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            )
                            Spacer(Modifier.width(2.dp))
                            Icon(
                                if (showYearView) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Year View",
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Spacer(Modifier.width(8.dp))

                        // Live Today Pill
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showYearView = false
                                    selectedDate = today
                                    scope.launch { pagerState.animateScrollToPage(initialPage) }
                                }
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "Today",
                                color = MaterialTheme.colorScheme.onBackground,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Spacer(Modifier.height(2.dp))

                    Text(
                        text = when {
                            showYearView -> "Year Overview"
                            activeTab == CalendarTab.MONTH -> displayedMonth.month.getDisplayName(JavaTextStyle.FULL, Locale.getDefault())
                            activeTab == CalendarTab.TIMELINE -> "${selectedDate.month.getDisplayName(JavaTextStyle.SHORT, Locale.getDefault())} ${selectedDate.dayOfMonth}"
                            else -> "Schedule"
                        },
                        fontSize = 31.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.9).sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                // Right Glass Action Buttons (Theme Studio + Search)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassCircleButton(
                        icon = Icons.Rounded.Palette,
                        tint = accent,
                        isDark = isDark,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showAppearanceSheet = true
                        }
                    )
                    GlassCircleButton(
                        icon = if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                        tint = MaterialTheme.colorScheme.onBackground,
                        isDark = isDark,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        }
                    )
                }
            }

            // Animated Glass Search Bar
            AnimatedVisibility(
                visible = showSearch,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text("Search events, places, notes...", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            cursorBrush = SolidColor(accent),
                            textStyle = TextStyle(color = MaterialTheme.colorScheme.onBackground, fontSize = 15.sp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Main Content
            if (showSearch && searchQuery.isNotBlank()) {
                LazyColumn(
                    modifier = Modifier.weight(1f).padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 120.dp)
                ) {
                    items(searchResults, key = { it.id }) { ev ->
                        GlassEventCard(
                            event = ev,
                            isDark = isDark,
                            showDate = true,
                            onClick = {
                                editingEvent = ev
                                showEditorSheet = true
                            }
                        )
                    }
                }
            } else if (showYearView) {
                YearOverviewScreen(
                    year = yearViewYear,
                    today = today,
                    events = events,
                    accent = accent,
                    isDark = isDark,
                    onChangeYear = { yearViewYear = it },
                    onSelectMonth = { ym ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val diffMonths = (ym.year - baseMonth.year) * 12 + (ym.monthValue - baseMonth.monthValue)
                        showYearView = false
                        activeTab = CalendarTab.MONTH
                        selectedDate = if (ym == YearMonth.from(today)) today else ym.atDay(1)
                        scope.launch { pagerState.scrollToPage(initialPage + diffMonths) }
                    }
                )
            } else {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    modifier = Modifier.weight(1f),
                    label = "tabContent"
                ) { tab ->
                    when (tab) {
                        CalendarTab.MONTH -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // Glass Month Container
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp)
                                        .clip(RoundedCornerShape(26.dp))
                                        .background(MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.80f else 0.96f))
                                        .border(
                                            width = 0.7.dp,
                                            brush = Brush.verticalGradient(
                                                listOf(
                                                    Color.White.copy(alpha = if (isDark) 0.18f else 1f),
                                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                                )
                                            ),
                                            shape = RoundedCornerShape(26.dp)
                                        )
                                        .padding(vertical = 14.dp)
                                ) {
                                    Column {
                                        val days = listOf("S", "M", "T", "W", "T", "F", "S")
                                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                                            days.forEachIndexed { idx, d ->
                                                Text(
                                                    text = d,
                                                    modifier = Modifier.weight(1f),
                                                    textAlign = TextAlign.Center,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (idx == 0 || idx == 6) accent.copy(alpha = 0.7f)
                                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { page ->
                                            val month = baseMonth.plusMonths((page - initialPage).toLong())
                                            RedesignedMonthGrid(
                                                month = month,
                                                today = today,
                                                selectedDate = selectedDate,
                                                events = events,
                                                accent = accent,
                                                accentSecondary = accentTheme.secondary,
                                                dayShape = dayShape,
                                                isDark = isDark,
                                                onSelect = { date ->
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    selectedDate = date
                                                }
                                            )
                                        }
                                    }
                                }

                                // Selected Day Summary Header
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 22.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (selectedDate == today) "TODAY"
                                        else "${selectedDate.dayOfWeek.getDisplayName(JavaTextStyle.FULL, Locale.getDefault()).uppercase()}, ${selectedDate.month.getDisplayName(JavaTextStyle.SHORT, Locale.getDefault()).uppercase()} ${selectedDate.dayOfMonth}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${dayEvents.size} ${if (dayEvents.size == 1) "event" else "events"}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accent
                                    )
                                }

                                if (dayEvents.isEmpty()) {
                                    EmptyStateView()
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(bottom = 120.dp)
                                    ) {
                                        items(dayEvents, key = { it.id }) { ev ->
                                            GlassEventCard(
                                                event = ev,
                                                isDark = isDark,
                                                showDate = false,
                                                onClick = {
                                                    editingEvent = ev
                                                    showEditorSheet = true
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        CalendarTab.TIMELINE -> {
                            TimelineScreen(
                                selectedDate = selectedDate,
                                today = today,
                                events = dayEvents,
                                accent = accent,
                                dayShape = dayShape,
                                isDark = isDark,
                                onSelectDate = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedDate = it
                                },
                                onEventClick = {
                                    editingEvent = it
                                    showEditorSheet = true
                                }
                            )
                        }

                        CalendarTab.AGENDA -> {
                            val upcoming = remember(events.toList()) {
                                events.filter { !it.date.isBefore(today) }
                                    .sortedWith(compareBy<CalendarEvent> { it.date }.thenBy { it.startHour * 60 + it.startMinute })
                            }
                            if (upcoming.isEmpty()) {
                                EmptyStateView()
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(top = 8.dp, bottom = 120.dp)
                                ) {
                                    items(upcoming, key = { it.id }) { ev ->
                                        GlassEventCard(
                                            event = ev,
                                            isDark = isDark,
                                            showDate = true,
                                            onClick = {
                                                editingEvent = ev
                                                showEditorSheet = true
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Liquid Glass Dock + Add Button
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .shadow(18.dp, RoundedCornerShape(50), ambientColor = Color.Black.copy(alpha = 0.25f))
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (isDark) Color(0xFF1C1C1E).copy(alpha = 0.94f)
                        else Color(0xFFFFFFFF).copy(alpha = 0.96f)
                    )
                    .border(
                        width = 0.8.dp,
                        brush = Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (isDark) 0.22f else 1f),
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                        ),
                        shape = RoundedCornerShape(50)
                    )
                    .padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CalendarTab.entries.forEach { tab ->
                    val selected = !showYearView && activeTab == tab
                    val bgColor by animateColorAsState(
                        if (selected) accent else Color.Transparent,
                        label = "dockBg"
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(bgColor)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showYearView = false
                                activeTab = tab
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            tab.icon,
                            contentDescription = tab.label,
                            tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        AnimatedVisibility(visible = selected) {
                            Text(
                                text = tab.label,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Floating Glass Add Button
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .shadow(18.dp, CircleShape, ambientColor = accent.copy(alpha = 0.45f))
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(accent, accentTheme.secondary)))
                    .border(0.8.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        editingEvent = null
                        showEditorSheet = true
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "New Event", tint = Color.White, modifier = Modifier.size(26.dp))
            }
        }
    }

    if (showAppearanceSheet) {
        AppearanceStudioSheet(
            currentTheme = accentTheme,
            currentShape = dayShape,
            isDark = isDark,
            onSelectTheme = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onThemeChange(it)
            },
            onSelectShape = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onShapeChange(it)
            },
            onDismiss = { showAppearanceSheet = false }
        )
    }

    if (showEditorSheet) {
        FlagshipEventSheet(
            initialEvent = editingEvent,
            defaultDate = selectedDate,
            accent = accent,
            isDark = isDark,
            onDismiss = { showEditorSheet = false },
            onSave = { saved ->
                if (saved.reminderMinutesBefore >= 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                val idx = events.indexOfFirst { it.id == saved.id }
                if (idx >= 0) events[idx] = saved else events.add(saved)
                persist()
                EventReminderScheduler.schedule(context, saved)
                showEditorSheet = false
            },
            onDelete = { toDelete ->
                EventReminderScheduler.cancel(context, toDelete.id)
                events.removeAll { it.id == toDelete.id }
                persist()
                showEditorSheet = false
            }
        )
    }
}

@Composable
fun GlassCircleButton(icon: ImageVector, tint: Color, isDark: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.85f else 0.96f))
            .border(
                0.6.dp,
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (isDark) 0.22f else 0.95f),
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                    )
                ),
                CircleShape
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun RedesignedMonthGrid(
    month: YearMonth,
    today: LocalDate,
    selectedDate: LocalDate,
    events: List<CalendarEvent>,
    accent: Color,
    accentSecondary: Color,
    dayShape: DayShapeStyle,
    isDark: Boolean,
    onSelect: (LocalDate) -> Unit
) {
    val firstOffset = month.atDay(1).dayOfWeek.value % 7
    val daysInMonth = month.lengthOfMonth()
    val rows = (firstOffset + daysInMonth + 6) / 7
    val cellShape = dayShape.toShape()

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        for (r in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                for (c in 0 until 7) {
                    val day = r * 7 + c - firstOffset + 1
                    if (day in 1..daysInMonth) {
                        val date = month.atDay(day)
                        val isToday = date == today
                        val isSelected = date == selectedDate
                        val isWeekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
                        val dayEvs = events.filter { it.date == date }

                        val cellSize by animateDpAsState(
                            targetValue = if (isSelected) 38.dp else 34.dp,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                            label = "daySize"
                        )

                        val isRingMode = dayShape == DayShapeStyle.RING
                        val tileBrush: Brush = when {
                            isSelected && isToday && !isRingMode -> Brush.linearGradient(listOf(accent, accentSecondary))
                            isSelected && !isRingMode -> SolidColor(MaterialTheme.colorScheme.onBackground)
                            isSelected && isRingMode -> SolidColor(accent.copy(alpha = 0.16f))
                            dayEvs.isNotEmpty() -> SolidColor(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.45f else 0.55f))
                            else -> SolidColor(Color.Transparent)
                        }

                        val borderModifier = when {
                            isSelected && isRingMode -> Modifier.border(2.dp, if (isToday) accent else MaterialTheme.colorScheme.onBackground, cellShape)
                            isSelected && !isRingMode -> Modifier.border(0.8.dp, Color.White.copy(alpha = 0.35f), cellShape)
                            isToday && !isSelected -> Modifier.border(1.2.dp, accent.copy(alpha = 0.65f), cellShape)
                            else -> Modifier
                        }

                        val textColor = when {
                            isSelected && isRingMode -> if (isToday) accent else MaterialTheme.colorScheme.onBackground
                            isSelected && isToday -> Color.White
                            isSelected -> MaterialTheme.colorScheme.background
                            isToday -> accent
                            isWeekend -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> MaterialTheme.colorScheme.onBackground
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { onSelect(date) },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(modifier = Modifier.height(38.dp), contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(cellSize)
                                        .clip(cellShape)
                                        .background(tileBrush)
                                        .then(borderModifier),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = day.toString(),
                                        style = TextStyle(
                                            fontSize = 15.sp,
                                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                            fontFeatureSettings = "tnum",
                                            color = textColor
                                        )
                                    )
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.height(4.dp)
                            ) {
                                dayEvs.take(3).forEach { ev ->
                                    Box(
                                        Modifier
                                            .width(if (dayEvs.size == 1) 12.dp else 6.dp)
                                            .height(3.5.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(ev.color)
                                    )
                                }
                            }
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
fun YearOverviewScreen(
    year: Int,
    today: LocalDate,
    events: List<CalendarEvent>,
    accent: Color,
    isDark: Boolean,
    onChangeYear: (Int) -> Unit,
    onSelectMonth: (YearMonth) -> Unit
) {
    val density = LocalDensity.current
    val miniFontSize = with(density) { 7.5.dp.toSp() }
    val miniTextStyle = remember(miniFontSize) {
        TextStyle(
            fontSize = miniFontSize,
            lineHeight = miniFontSize,
            fontFeatureSettings = "tnum",
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        )
    }

    val eventDatesInYear = remember(events.toList(), year) {
        events.filter { it.date.year == year }.map { it.date }.toSet()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
            .padding(bottom = 120.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { onChangeYear(year - 1) }) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous Year", tint = accent)
            }
            Text(
                text = year.toString(),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            IconButton(onClick = { onChangeYear(year + 1) }) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = "Next Year", tint = accent)
            }
        }

        for (row in 0 until 4) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (col in 0 until 3) {
                    val monthNum = row * 3 + col + 1
                    val ym = YearMonth.of(year, monthNum)
                    val isCurrentMonth = ym == YearMonth.from(today)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.85f else 0.98f))
                            .border(
                                width = if (isCurrentMonth) 1.2.dp else 0.6.dp,
                                color = if (isCurrentMonth) accent.copy(alpha = 0.75f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable { onSelectMonth(ym) }
                            .padding(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = ym.month.getDisplayName(JavaTextStyle.SHORT, Locale.getDefault()),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isCurrentMonth) accent else MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(start = 2.dp)
                        )
                        Spacer(Modifier.height(5.dp))

                        val firstOffset = ym.atDay(1).dayOfWeek.value % 7
                        val daysInMonth = ym.lengthOfMonth()

                        for (mr in 0 until 6) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 1.dp)
                            ) {
                                for (mc in 0 until 7) {
                                    val d = mr * 7 + mc - firstOffset + 1
                                    if (d in 1..daysInMonth) {
                                        val date = ym.atDay(d)
                                        val isToday = date == today
                                        val hasEvent = date in eventDatesInYear
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isToday -> accent
                                                        hasEvent -> accent.copy(alpha = 0.22f)
                                                        else -> Color.Transparent
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = d.toString(),
                                                style = miniTextStyle,
                                                fontWeight = if (isToday || hasEvent) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isToday) Color.White else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    } else {
                                        Box(modifier = Modifier.weight(1f).aspectRatio(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceStudioSheet(
    currentTheme: AccentTheme,
    currentShape: DayShapeStyle,
    isDark: Boolean,
    onSelectTheme: (AccentTheme) -> Unit,
    onSelectShape: (DayShapeStyle) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetBg = if (isDark) Color(0xFF0E0E10) else Color(0xFFF2F2F7)
    val cardBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetBg,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Appearance Studio", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                Text(
                    "Done",
                    color = currentTheme.primary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onDismiss() }
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardBg)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("ACCENT THEME", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AccentTheme.entries.forEach { theme ->
                        val active = theme == currentTheme
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable { onSelectTheme(theme) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(theme.primary, theme.secondary)))
                                    .border(
                                        width = if (active) 3.dp else 0.dp,
                                        color = if (active) MaterialTheme.colorScheme.onBackground else Color.Transparent,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (active) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = theme.title.split(" ").last(),
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) theme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardBg)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("CALENDAR NUMBER SHAPE", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DayShapeStyle.entries.forEach { style ->
                        val active = style == currentShape
                        val previewShape = style.toShape()
                        val isRing = style == DayShapeStyle.RING

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) currentTheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .border(
                                    width = if (active) 1.4.dp else 0.6.dp,
                                    color = if (active) currentTheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onSelectShape(style) }
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(previewShape)
                                    .background(if (isRing) currentTheme.primary.copy(alpha = 0.15f) else currentTheme.primary)
                                    .then(if (isRing) Modifier.border(2.dp, currentTheme.primary, previewShape) else Modifier),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "24",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isRing) currentTheme.primary else Color.White
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = style.title,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TimelineScreen(
    selectedDate: LocalDate,
    today: LocalDate,
    events: List<CalendarEvent>,
    accent: Color,
    dayShape: DayShapeStyle,
    isDark: Boolean,
    onSelectDate: (LocalDate) -> Unit,
    onEventClick: (CalendarEvent) -> Unit
) {
    val weekStart = remember(selectedDate) {
        selectedDate.minusDays((selectedDate.dayOfWeek.value % 7).toLong())
    }
    val allDayEvents = events.filter { it.isAllDay }
    val timedEvents = events.filter { !it.isAllDay }
    val now = remember { LocalTime.now() }
    val hourHeight = 68.dp
    val startHour = 0
    val endHour = 23

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                .padding(vertical = 10.dp, horizontal = 6.dp)
        ) {
            for (i in 0..6) {
                val d = weekStart.plusDays(i.toLong())
                val isSelected = d == selectedDate
                val isToday = d == today
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(dayShape.toShape())
                        .background(if (isSelected) (if (isToday) accent else MaterialTheme.colorScheme.onBackground) else Color.Transparent)
                        .clickable { onSelectDate(d) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = d.dayOfWeek.getDisplayName(JavaTextStyle.SHORT, Locale.getDefault()).take(1),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) (if (isToday) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.background.copy(alpha = 0.7f))
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = d.dayOfMonth.toString(),
                        style = TextStyle(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                            color = when {
                                isSelected && isToday -> Color.White
                                isSelected -> MaterialTheme.colorScheme.background
                                isToday -> accent
                                else -> MaterialTheme.colorScheme.onBackground
                            }
                        )
                    )
                }
            }
        }

        if (allDayEvents.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                allDayEvents.forEach { ev ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(ev.color.copy(alpha = 0.18f))
                            .border(0.8.dp, ev.color.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .clickable { onEventClick(ev) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(ev.color))
                        Spacer(Modifier.width(8.dp))
                        Text(ev.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = 120.dp)
        ) {
            Column {
                for (hour in startHour..endHour) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(hourHeight)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        val label = when {
                            hour == 0 -> "12 AM"
                            hour == 12 -> "12 PM"
                            hour > 12 -> "${hour - 12} PM"
                            else -> "$hour AM"
                        }
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(46.dp)
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(top = 7.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        )
                    }
                }
            }

            timedEvents.forEach { ev ->
                val offsetHours = (ev.startHour - startHour).coerceAtLeast(0) + (ev.startMinute / 60f)
                val topOffset = (offsetHours * hourHeight.value).dp + 7.dp
                val blockHeight = ((ev.durationMinutes / 60f) * hourHeight.value).dp.coerceAtLeast(46.dp)

                Row(
                    modifier = Modifier
                        .padding(start = 66.dp, end = 16.dp)
                        .offset(y = topOffset)
                        .fillMaxWidth()
                        .height(blockHeight)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ev.color.copy(alpha = if (isDark) 0.24f else 0.14f))
                        .border(0.8.dp, ev.color.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable { onEventClick(ev) }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(2.dp))
                            .background(ev.color)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = ev.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (ev.location.isNotBlank()) "${ev.formattedTime()} • ${ev.location}" else ev.formattedTime(),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (selectedDate == today) {
                val nowOffset = ((now.hour - startHour) + now.minute / 60f) * hourHeight.value
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 58.dp, end = 16.dp)
                        .offset(y = nowOffset.dp + 7.dp)
                        .height(10.dp)
                ) {
                    drawCircle(color = accent, radius = 5.dp.toPx(), center = Offset(0f, size.height / 2))
                    drawLine(
                        color = accent,
                        start = Offset(0f, size.height / 2),
                        end = Offset(size.width, size.height / 2),
                        strokeWidth = 1.6.dp.toPx()
                    )
                }
            }
        }
    }
}

@Composable
fun GlassEventCard(
    event: CalendarEvent,
    isDark: Boolean,
    showDate: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        event.color.copy(alpha = if (isDark) 0.22f else 0.13f),
                        MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.9f else 0.98f)
                    )
                )
            )
            .border(
                width = 0.7.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        event.color.copy(alpha = 0.35f),
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    )
                ),
                shape = RoundedCornerShape(18.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(44.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(event.color)
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = event.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (event.reminderMinutesBefore >= 0) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Rounded.NotificationsActive,
                        contentDescription = "Reminder set",
                        tint = event.color.copy(alpha = 0.85f),
                        modifier = Modifier.size(14.dp)
                    )
                }
                if (showDate) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(event.color.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${event.date.month.getDisplayName(JavaTextStyle.SHORT, Locale.getDefault())} ${event.date.dayOfMonth}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = event.color
                        )
                    }
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = buildString {
                    append(event.formattedTime())
                    if (event.location.isNotBlank()) append("  •  ${event.location}")
                },
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (event.notes.isNotBlank()) {
                Text(
                    text = event.notes,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun EmptyStateView() {
    Box(modifier = Modifier.fillMaxSize().padding(bottom = 100.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Rounded.Event,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                modifier = Modifier.size(44.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text("Clear Schedule", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Tap + to add an event", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlagshipEventSheet(
    initialEvent: CalendarEvent?,
    defaultDate: LocalDate,
    accent: Color,
    isDark: Boolean,
    onDismiss: () -> Unit,
    onSave: (CalendarEvent) -> Unit,
    onDelete: (CalendarEvent) -> Unit
) {
    var title by remember { mutableStateOf(initialEvent?.title ?: "") }
    var location by remember { mutableStateOf(initialEvent?.location ?: "") }
    var notes by remember { mutableStateOf(initialEvent?.notes ?: "") }
    var isAllDay by remember { mutableStateOf(initialEvent?.isAllDay ?: false) }
    var startHour by remember { mutableStateOf(initialEvent?.startHour ?: 10) }
    var duration by remember { mutableStateOf(initialEvent?.durationMinutes ?: 60) }
    var colorIndex by remember { mutableStateOf(initialEvent?.colorIndex ?: 1) }
    var reminderMinutes by remember { mutableStateOf(initialEvent?.reminderMinutesBefore ?: 10) }

    val sheetBg = if (isDark) Color(0xFF0A0A0C) else Color(0xFFF2F2F7)
    val cardBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val hourSlots = (0..23).toList()
    val durations = listOf(
        15 to "15m",
        30 to "30m",
        60 to "1h",
        90 to "1.5h",
        120 to "2h",
        180 to "3h",
        240 to "4h",
        360 to "6h",
        480 to "8h"
    )
    val reminderOptions = listOf(
        -1 to "None",
        0 to "At time",
        10 to "10m before",
        30 to "30m before",
        60 to "1h before"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetBg,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Cancel", color = accent, fontSize = 17.sp, modifier = Modifier.clickable { onDismiss() })
                Text(
                    if (initialEvent == null) "New Event" else "Edit Event",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    "Save",
                    color = if (title.isNotBlank()) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(enabled = title.isNotBlank()) {
                        onSave(
                            CalendarEvent(
                                id = initialEvent?.id ?: System.currentTimeMillis(),
                                date = initialEvent?.date ?: defaultDate,
                                title = title.trim(),
                                startHour = startHour,
                                startMinute = 0,
                                durationMinutes = duration,
                                isAllDay = isAllDay,
                                location = location.trim(),
                                notes = notes.trim(),
                                colorIndex = colorIndex,
                                reminderMinutesBefore = reminderMinutes
                            )
                        )
                    }
                )
            }

            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cardBg)) {
                SheetInputRow(title, { title = it }, "Title", accent)
                HorizontalDivider(Modifier.padding(start = 16.dp), 0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                SheetInputRow(location, { location = it }, "Location or Link", accent)
            }

            // All-Day + Full 24h Picker + Expanded Durations
            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cardBg)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("All-day", fontSize = 16.sp, color = MaterialTheme.colorScheme.onBackground)
                    Switch(
                        checked = isAllDay,
                        onCheckedChange = { isAllDay = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AppleGreen)
                    )
                }

                if (!isAllDay) {
                    HorizontalDivider(Modifier.padding(start = 16.dp), 0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    Text(
                        text = "START TIME (24H)",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, top = 10.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        hourSlots.forEach { h ->
                            val selected = startHour == h
                            val label = when {
                                h == 0 -> "12 AM"
                                h == 12 -> "12 PM"
                                h > 12 -> "${h - 12} PM"
                                else -> "$h AM"
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) accent else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { startHour = h }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (selected) Color.White else MaterialTheme.colorScheme.onBackground)
                            }
                        }
                    }

                    Text(
                        text = "DURATION",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, top = 2.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        durations.forEach { (mins, label) ->
                            val selected = duration == mins
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { duration = mins }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                }
            }

            // Event Notification Reminder Picker
            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cardBg)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Text(
                        text = "NOTIFICATION REMINDER",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    reminderOptions.forEach { (mins, label) ->
                        val selected = reminderMinutes == mins
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) accent else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { reminderMinutes = mins }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }

            // Color Tags & Notes
            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cardBg)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ApplePalette.forEachIndexed { idx, color ->
                        val active = colorIndex == idx
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) color.copy(alpha = 0.22f) else Color.Transparent)
                                .border(if (active) 1.5.dp else 0.8.dp, if (active) color else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(50))
                                .clickable { colorIndex = idx }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(color))
                            Text(AppleTagNames[idx], fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(start = 16.dp), 0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                SheetInputRow(notes, { notes = it }, "Notes", accent)
            }

            if (initialEvent != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(AppleRed.copy(alpha = 0.14f))
                        .clickable { onDelete(initialEvent) }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Delete Event", color = AppleRed, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun SheetInputRow(value: String, onValueChange: (String) -> Unit, placeholder: String, accent: Color) {
    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        if (value.isEmpty()) Text(placeholder, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(accent),
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onBackground, fontSize = 16.sp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
