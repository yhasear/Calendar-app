package com.neon.calendar

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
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
    val colorIndex: Int = 1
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

object EventStore {
    private const val PREFS = "neon_calendar_v3"
    private const val KEY = "events_json"

    fun load(context: Context): List<CalendarEvent> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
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
                    colorIndex = obj.optInt("colorIndex", 1)
                )
            }
        } catch (_: Exception) {
            defaultEvents()
        }
    }

    fun save(context: Context, events: List<CalendarEvent>) {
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
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }

    private fun defaultEvents(): List<CalendarEvent> {
        val today = LocalDate.now()
        return listOf(
            CalendarEvent(1L, today, "Design Architecture", 9, 30, 90, false, "Studio A", "Liquid glass & motion polish", 1),
            CalendarEvent(2L, today, "Deep Work Sprint", 13, 0, 120, false, "Home Office", "Ship v3.0 flagship build", 4),
            CalendarEvent(3L, today, "Evening Conditioning", 18, 0, 60, false, "Equinox", "Strength & mobility", 2),
            CalendarEvent(4L, today.plusDays(1), "Neon v3.0 Release", 10, 0, 60, true, "GitHub Actions", "Automated APK delivery", 0)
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
            NeonFlagshipTheme {
                NeonCalendarV3()
            }
        }
    }
}

@Composable
fun NeonFlagshipTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) {
        darkColorScheme(
            primary = AppleRed,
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
            primary = AppleRed,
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
fun NeonCalendarV3() {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val isDark = isSystemInDarkTheme()

    val today = remember { LocalDate.now() }
    val baseMonth = remember { YearMonth.from(today) }
    val initialPage = 1200
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { 2400 })
    val displayedMonth = remember(pagerState.currentPage) {
        baseMonth.plusMonths((pagerState.currentPage - initialPage).toLong())
    }

    var activeTab by remember { mutableStateOf(CalendarTab.MONTH) }
    var selectedDate by remember { mutableStateOf(today) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var editingEvent by remember { mutableStateOf<CalendarEvent?>(null) }
    var showEditorSheet by remember { mutableStateOf(false) }

    val events = remember { mutableStateListOf<CalendarEvent>().apply { addAll(EventStore.load(context)) } }
    fun persist() = EventStore.save(context, events)

    val dayEvents = remember(events.toList(), selectedDate) {
        events.filter { it.date == selectedDate }.sortedWith(compareByDescending<CalendarEvent> { it.isAllDay }.thenBy { it.startHour * 60 + it.startMinute })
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
        // Subtle Ambient Aura Glow at Top
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            AppleRed.copy(alpha = if (isDark) 0.14f else 0.08f),
                            AppleBlue.copy(alpha = if (isDark) 0.06f else 0.03f),
                            Color.Transparent
                        ),
                        center = Offset(200f, 0f),
                        radius = 850f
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
                        Text(
                            text = if (activeTab == CalendarTab.MONTH) displayedMonth.year.toString() else selectedDate.year.toString(),
                            color = AppleRed,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        )
                        Spacer(Modifier.width(8.dp))
                        // Live Today Pill
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(AppleRed.copy(alpha = 0.14f))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedDate = today
                                    scope.launch { pagerState.animateScrollToPage(initialPage) }
                                }
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Today",
                                color = AppleRed,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Text(
                        text = when (activeTab) {
                            CalendarTab.MONTH -> displayedMonth.month.getDisplayName(JavaTextStyle.FULL, Locale.getDefault())
                            CalendarTab.TIMELINE -> "${selectedDate.month.getDisplayName(JavaTextStyle.SHORT, Locale.getDefault())} ${selectedDate.dayOfMonth}"
                            CalendarTab.AGENDA -> "Schedule"
                        },
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.9).sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                // Glass Search Button
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.85f else 0.95f))
                        .border(
                            0.6.dp,
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = if (isDark) 0.2f else 0.9f),
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                )
                            ),
                            CircleShape
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp)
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
                            cursorBrush = SolidColor(AppleRed),
                            textStyle = TextStyle(color = MaterialTheme.colorScheme.onBackground, fontSize = 15.sp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Main Content Switcher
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
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.78f else 0.96f))
                                        .border(
                                            width = 0.7.dp,
                                            brush = Brush.verticalGradient(
                                                listOf(
                                                    Color.White.copy(alpha = if (isDark) 0.16f else 1f),
                                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                                )
                                            ),
                                            shape = RoundedCornerShape(24.dp)
                                        )
                                        .padding(vertical = 12.dp)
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
                                                    color = if (idx == 0 || idx == 6) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { page ->
                                            val month = baseMonth.plusMonths((page - initialPage).toLong())
                                            FlagshipMonthGrid(
                                                month = month,
                                                today = today,
                                                selectedDate = selectedDate,
                                                events = events,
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
                                        fontWeight = FontWeight.Medium,
                                        color = AppleRed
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
            // Segmented Glass Pill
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
                    val selected = activeTab == tab
                    val bgColor by animateColorAsState(
                        if (selected) AppleRed else Color.Transparent,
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
                    .shadow(18.dp, CircleShape, ambientColor = AppleRed.copy(alpha = 0.45f))
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(AppleRed, Color(0xFFFF5E57))))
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

    if (showEditorSheet) {
        FlagshipEventSheet(
            initialEvent = editingEvent,
            defaultDate = selectedDate,
            isDark = isDark,
            onDismiss = { showEditorSheet = false },
            onSave = { saved ->
                val idx = events.indexOfFirst { it.id == saved.id }
                if (idx >= 0) events[idx] = saved else events.add(saved)
                persist()
                showEditorSheet = false
            },
            onDelete = { toDelete ->
                events.removeAll { it.id == toDelete.id }
                persist()
                showEditorSheet = false
            }
        )
    }
}

@Composable
fun FlagshipMonthGrid(
    month: YearMonth,
    today: LocalDate,
    selectedDate: LocalDate,
    events: List<CalendarEvent>,
    onSelect: (LocalDate) -> Unit
) {
    val firstOffset = month.atDay(1).dayOfWeek.value % 7
    val daysInMonth = month.lengthOfMonth()
    val rows = (firstOffset + daysInMonth + 6) / 7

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

                        val circleSize by animateDpAsState(
                            targetValue = if (isSelected) 36.dp else 32.dp,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                            label = "daySize"
                        )
                        val bg by animateColorAsState(
                            when {
                                isSelected && isToday -> AppleRed
                                isSelected -> MaterialTheme.colorScheme.onBackground
                                else -> Color.Transparent
                            },
                            label = "dayBg"
                        )
                        val fg = when {
                            isSelected && isToday -> Color.White
                            isSelected -> MaterialTheme.colorScheme.background
                            isToday -> AppleRed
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
                            Box(modifier = Modifier.height(36.dp), contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(circleSize)
                                        .clip(CircleShape)
                                        .background(bg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = day.toString(),
                                        fontSize = 15.sp,
                                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                        color = fg
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.height(5.dp)
                            ) {
                                dayEvs.take(3).forEach { ev ->
                                    Box(Modifier.size(5.dp).clip(CircleShape).background(ev.color))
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
fun TimelineScreen(
    selectedDate: LocalDate,
    today: LocalDate,
    events: List<CalendarEvent>,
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
    val startHour = 6
    val endHour = 23

    Column(modifier = Modifier.fillMaxSize()) {
        // 7-Day Interactive Strip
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
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) (if (isToday) AppleRed else MaterialTheme.colorScheme.onBackground) else Color.Transparent)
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
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            isSelected && isToday -> Color.White
                            isSelected -> MaterialTheme.colorScheme.background
                            isToday -> AppleRed
                            else -> MaterialTheme.colorScheme.onBackground
                        }
                    )
                }
            }
        }

        // All-Day Banner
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

        // Scrollable 24h-Style Timeline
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

            // Event Blocks Positioned by Hour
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

            // Live Red Current-Time Indicator
            if (selectedDate == today && now.hour in startHour..endHour) {
                val nowOffset = ((now.hour - startHour) + now.minute / 60f) * hourHeight.value
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 58.dp, end = 16.dp)
                        .offset(y = nowOffset.dp + 7.dp)
                        .height(10.dp)
                ) {
                    drawCircle(color = AppleRed, radius = 5.dp.toPx(), center = Offset(0f, size.height / 2))
                    drawLine(
                        color = AppleRed,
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

    val sheetBg = if (isDark) Color(0xFF0A0A0C) else Color(0xFFF2F2F7)
    val cardBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val hourSlots = listOf(8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20)
    val durations = listOf(30 to "30m", 60 to "1h", 90 to "1.5h", 120 to "2h")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetBg,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Cancel", color = AppleRed, fontSize = 17.sp, modifier = Modifier.clickable { onDismiss() })
                Text(
                    if (initialEvent == null) "New Event" else "Edit Event",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    "Save",
                    color = if (title.isNotBlank()) AppleRed else MaterialTheme.colorScheme.onSurfaceVariant,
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
                                colorIndex = colorIndex
                            )
                        )
                    }
                )
            }

            // Title & Location
            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cardBg)) {
                SheetInputRow(title, { title = it }, "Title")
                HorizontalDivider(Modifier.padding(start = 16.dp), 0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                SheetInputRow(location, { location = it }, "Location or Link")
            }

            // All-day + Hour + Duration Picker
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
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        hourSlots.forEach { h ->
                            val selected = startHour == h
                            val label = if (h == 12) "12 PM" else if (h > 12) "${h - 12} PM" else "$h AM"
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) AppleRed else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { startHour = h }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (selected) Color.White else MaterialTheme.colorScheme.onBackground)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        durations.forEach { (mins, label) ->
                            val selected = duration == mins
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { duration = mins }
                                    .padding(vertical = 7.dp),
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
                SheetInputRow(notes, { notes = it }, "Notes")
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
fun SheetInputRow(value: String, onValueChange: (String) -> Unit, placeholder: String) {
    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        if (value.isEmpty()) Text(placeholder, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(AppleRed),
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onBackground, fontSize = 16.sp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
