package com.neon.calendar

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import java.time.YearMonth
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

// Apple System Palette
val AppleRed = Color(0xFFFF3B30)
val AppleBlue = Color(0xFF007AFF)
val AppleGreen = Color(0xFF34C759)
val AppleOrange = Color(0xFFFF9500)
val ApplePurple = Color(0xFFAF52DE)
val ApplePalette = listOf(AppleRed, AppleBlue, AppleGreen, AppleOrange, ApplePurple)
val AppleTagNames = listOf("Personal", "Work", "Health", "Focus", "Social")

data class CalendarEvent(
    val id: Long = System.currentTimeMillis(),
    val date: LocalDate,
    val title: String,
    val time: String,
    val isAllDay: Boolean = false,
    val location: String = "",
    val notes: String = "",
    val colorIndex: Int = 1
) {
    val color: Color get() = ApplePalette.getOrElse(colorIndex) { AppleBlue }
}

object EventStore {
    private const val PREFS = "neon_calendar_prefs"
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
                    time = obj.getString("time"),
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
                put("time", e.time)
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
            CalendarEvent(1L, today, "Product Design Sync", "10:00 AM", false, "Studio A", "Finalize v2.0 animations", 1),
            CalendarEvent(2L, today, "Evening Run", "6:30 PM", false, "Waterfront Park", "5K tempo pace", 2),
            CalendarEvent(3L, today.plusDays(1), "Launch Neon Calendar", "All-Day", true, "GitHub Actions", "Ship flagship build", 0)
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
            AppleCalendarTheme {
                NeonCalendarRoot()
            }
        }
    }
}

@Composable
fun AppleCalendarTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) {
        darkColorScheme(
            primary = AppleRed,
            background = Color(0xFF000000),
            surface = Color(0xFF1C1C1E),
            surfaceVariant = Color(0xFF2C2C2E),
            onBackground = Color(0xFFFFFFFF),
            onSurface = Color(0xFFFFFFFF),
            onSurfaceVariant = Color(0xFF8E8E93),
            outline = Color(0xFF38383A)
        )
    } else {
        lightColorScheme(
            primary = AppleRed,
            background = Color(0xFFFFFFFF),
            surface = Color(0xFFF2F2F7),
            surfaceVariant = Color(0xFFE5E5EA),
            onBackground = Color(0xFF000000),
            onSurface = Color(0xFF000000),
            onSurfaceVariant = Color(0xFF8E8E93),
            outline = Color(0xFFC6C6C8)
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun NeonCalendarRoot() {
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

    var selectedDate by remember { mutableStateOf(today) }
    var showAddSheet by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showAllUpcoming by remember { mutableStateOf(false) }

    val events = remember { mutableStateListOf<CalendarEvent>().apply { addAll(EventStore.load(context)) } }

    fun persist() = EventStore.save(context, events)

    val visibleEvents = remember(events.toList(), selectedDate, showSearch, searchQuery, showAllUpcoming) {
        when {
            showSearch && searchQuery.isNotBlank() ->
                events.filter {
                    it.title.contains(searchQuery, ignoreCase = true) ||
                        it.location.contains(searchQuery, ignoreCase = true) ||
                        it.notes.contains(searchQuery, ignoreCase = true)
                }.sortedBy { it.date }
            showAllUpcoming ->
                events.filter { !it.date.isBefore(today) }.sortedBy { it.date }
            else ->
                events.filter { it.date == selectedDate }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            // Flagship iOS Bottom Bar
            Column {
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isDark) Color(0xFF161618) else Color(0xFFF9F9FB))
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Today",
                        color = AppleRed,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedDate = today
                            showAllUpcoming = false
                            scope.launch { pagerState.animateScrollToPage(initialPage) }
                        }
                    )

                    Text(
                        text = if (showAllUpcoming) "Month View" else "Upcoming (${events.count { !it.date.isBefore(today) }})",
                        color = AppleRed,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showAllUpcoming = !showAllUpcoming
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Top Apple Navigation Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable {
                        scope.launch { pagerState.animateScrollToPage(initialPage) }
                        selectedDate = today
                    }
                ) {
                    Icon(
                        Icons.Rounded.ChevronLeft,
                        contentDescription = null,
                        tint = AppleRed,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = displayedMonth.year.toString(),
                        color = AppleRed,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        showSearch = !showSearch
                        if (!showSearch) searchQuery = ""
                    }) {
                        Icon(
                            if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "Search",
                            tint = AppleRed,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    IconButton(onClick = { showAddSheet = true }) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "Add Event",
                            tint = AppleRed,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            // Large Apple Title
            Text(
                text = displayedMonth.month.getDisplayName(JavaTextStyle.FULL, Locale.getDefault()),
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.8).sp,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            // Animated iOS Search Field
            AnimatedVisibility(
                visible = showSearch,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    "Search events, locations...",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 16.sp
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                cursorBrush = SolidColor(AppleRed),
                                textStyle = TextStyle(
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontSize = 16.sp
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            if (!showAllUpcoming) {
                Spacer(Modifier.height(10.dp))

                // Weekday Header Row
                val weekdays = listOf("S", "M", "T", "W", "T", "F", "S")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    weekdays.forEachIndexed { idx, label ->
                        val isWeekend = idx == 0 || idx == 6
                        Text(
                            text = label,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isWeekend) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                            else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                        )
                    }
                }

                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

                // Swipeable Month Grid
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth()
                ) { page ->
                    val month = baseMonth.plusMonths((page - initialPage).toLong())
                    AppleMonthGrid(
                        month = month,
                        today = today,
                        selectedDate = selectedDate,
                        events = events,
                        onSelectDate = { date ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedDate = date
                        }
                    )
                }

                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            }

            // Agenda Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(if (isDark) Color(0xFF0A0A0C) else Color(0xFFF2F2F7))
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = when {
                        showSearch && searchQuery.isNotBlank() -> "SEARCH RESULTS"
                        showAllUpcoming -> "ALL UPCOMING"
                        selectedDate == today -> "TODAY • ${selectedDate.month.getDisplayName(JavaTextStyle.SHORT, Locale.getDefault()).uppercase()} ${selectedDate.dayOfMonth}"
                        else -> "${selectedDate.dayOfWeek.getDisplayName(JavaTextStyle.FULL, Locale.getDefault()).uppercase()}, ${selectedDate.month.getDisplayName(JavaTextStyle.SHORT, Locale.getDefault()).uppercase()} ${selectedDate.dayOfMonth}"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 10.dp)
                )

                if (visibleEvents.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "No Events",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Tap + to schedule something",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(visibleEvents, key = { it.id }) { event ->
                            AppleEventCard(
                                event = event,
                                showDateBadge = showAllUpcoming || (showSearch && searchQuery.isNotBlank()),
                                isDark = isDark,
                                onDelete = {
                                    events.remove(event)
                                    persist()
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        AppleNewEventSheet(
            date = selectedDate,
            isDark = isDark,
            onDismiss = { showAddSheet = false },
            onSave = { newEvent ->
                events.add(newEvent)
                persist()
                showAddSheet = false
            }
        )
    }
}

@Composable
fun AppleMonthGrid(
    month: YearMonth,
    today: LocalDate,
    selectedDate: LocalDate,
    events: List<CalendarEvent>,
    onSelectDate: (LocalDate) -> Unit
) {
    val firstDayOffset = month.atDay(1).dayOfWeek.value % 7
    val daysInMonth = month.lengthOfMonth()
    val rows = (firstDayOffset + daysInMonth + 6) / 7

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        for (row in 0 until rows) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                for (col in 0 until 7) {
                    val dayNum = row * 7 + col - firstDayOffset + 1
                    if (dayNum in 1..daysInMonth) {
                        val date = month.atDay(dayNum)
                        val isToday = date == today
                        val isSelected = date == selectedDate
                        val isWeekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
                        val dayEvents = events.filter { it.date == date }

                        val circleColor by animateColorAsState(
                            when {
                                isSelected && isToday -> AppleRed
                                isSelected -> MaterialTheme.colorScheme.onBackground
                                else -> Color.Transparent
                            },
                            label = "circleColor"
                        )
                        val textColor = when {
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
                                ) { onSelectDate(date) },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(circleColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = dayNum.toString(),
                                    fontSize = 16.sp,
                                    fontWeight = if (isSelected || isToday) FontWeight.SemiBold else FontWeight.Normal,
                                    color = textColor
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.height(5.dp)
                            ) {
                                dayEvents.take(3).forEach { ev ->
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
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
fun AppleEventCard(
    event: CalendarEvent,
    showDateBadge: Boolean,
    isDark: Boolean,
    onDelete: () -> Unit
) {
    val tintBg = event.color.copy(alpha = if (isDark) 0.18f else 0.11f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tintBg)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(42.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(event.color)
        )
        Spacer(Modifier.width(12.dp))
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
                if (showDateBadge) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${event.date.month.getDisplayName(JavaTextStyle.SHORT, Locale.getDefault())} ${event.date.dayOfMonth}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = event.color
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            val subtitle = buildString {
                append(if (event.isAllDay) "All-Day" else event.time)
                if (event.location.isNotBlank()) append("  •  ${event.location}")
            }
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (event.notes.isNotBlank()) {
                Text(
                    text = event.notes,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Rounded.DeleteOutline,
                contentDescription = "Delete",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppleNewEventSheet(
    date: LocalDate,
    isDark: Boolean,
    onDismiss: () -> Unit,
    onSave: (CalendarEvent) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var isAllDay by remember { mutableStateOf(false) }
    var time by remember { mutableStateOf("10:00 AM") }
    var colorIndex by remember { mutableStateOf(1) }

    val sheetBg = if (isDark) Color(0xFF000000) else Color(0xFFF2F2F7)
    val groupBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val timePresets = listOf("9:00 AM", "12:00 PM", "3:00 PM", "6:00 PM", "8:30 PM")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetBg,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // iOS Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cancel",
                    color = AppleRed,
                    fontSize = 17.sp,
                    modifier = Modifier.clickable { onDismiss() }
                )
                Text(
                    text = "New Event",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Add",
                    color = if (title.isNotBlank()) AppleRed else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(enabled = title.isNotBlank()) {
                        onSave(
                            CalendarEvent(
                                id = System.currentTimeMillis(),
                                date = date,
                                title = title.trim(),
                                time = if (isAllDay) "All-Day" else time.trim(),
                                isAllDay = isAllDay,
                                location = location.trim(),
                                notes = notes.trim(),
                                colorIndex = colorIndex
                            )
                        )
                    }
                )
            }

            // Grouped Inset Section 1: Title & Location
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(groupBg)
            ) {
                IosTextFieldRow(value = title, onValueChange = { title = it }, placeholder = "Title")
                HorizontalDivider(
                    modifier = Modifier.padding(start = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                )
                IosTextFieldRow(value = location, onValueChange = { location = it }, placeholder = "Location or Video Call")
            }

            // Grouped Inset Section 2: All-Day & Time
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(groupBg)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("All-day", fontSize = 16.sp, color = MaterialTheme.colorScheme.onBackground)
                    Switch(
                        checked = isAllDay,
                        onCheckedChange = { isAllDay = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AppleGreen
                        )
                    )
                }

                if (!isAllDay) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    )
                    IosTextFieldRow(value = time, onValueChange = { time = it }, placeholder = "Time (e.g. 2:30 PM)")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        timePresets.forEach { preset ->
                            val selected = time == preset
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) AppleRed else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { time = preset }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = preset,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                }
            }

            // Grouped Inset Section 3: Calendar Color Tag & Notes
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(groupBg)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ApplePalette.forEachIndexed { index, color ->
                        val active = colorIndex == index
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (active) color.copy(alpha = 0.2f) else Color.Transparent)
                                .border(
                                    width = if (active) 1.5.dp else 1.dp,
                                    color = if (active) color else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                    shape = RoundedCornerShape(20.dp)
                                )
                                .clickable { colorIndex = index }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                            Text(
                                text = AppleTagNames[index],
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(start = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                )
                IosTextFieldRow(value = notes, onValueChange = { notes = it }, placeholder = "Notes")
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun IosTextFieldRow(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(AppleRed),
            textStyle = TextStyle(
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 16.sp
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
