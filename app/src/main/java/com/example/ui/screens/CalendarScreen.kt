package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.time.EpochDayUtils
import com.example.core.time.HolidayCatalog
import com.example.core.time.HolidayEntry
import com.example.data.db.CalendarItemEntity
import com.example.ui.components.BaynanaTabRow
import com.example.ui.components.CircularCancelButton
import com.example.ui.components.CircularConfirmButton
import com.example.ui.components.EqualWidthDialogActionRow
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.HeartGlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CalendarScreen(
    strings: AppStrings,
    isArabic: Boolean,
    items: List<CalendarItemEntity>,
    onSaveItem: (
        id: String?,
        kind: String,
        title: String,
        notes: String,
        epochDay: Long,
        timeMinutes: Int,
        alertMinutes: Int,
        countFromDayOne: Boolean,
        repeatAnnually: Boolean,
        showOnHome: Boolean,
        colorTag: String
    ) -> Unit,
    onDeleteItem: (String) -> Unit,
    onExportToSystemCalendar: (CalendarItemEntity) -> Unit,
    holidayCountries: Set<String> = setOf("EG"),
    onToggleHolidayCountry: (String) -> Unit = {},
    pairingAnchorMs: Long = 0L
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showEditor by remember { mutableStateOf(false) }
    var showHolidayDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<CalendarItemEntity?>(null) }
    var pendingDeleteItemId by remember { mutableStateOf<String?>(null) }

    val todayEpoch = EpochDayUtils.localTodayEpochDay()

    var displayedYear by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.YEAR)) }
    var displayedMonth by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.MONTH)) }
    var selectedEpochFilter by remember { mutableStateOf<Long?>(null) }

    val holidayRefreshTick by HolidayCatalog.holidayUpdateVersion.collectAsState()
    val yearHolidays = remember(displayedYear, holidayCountries, holidayRefreshTick) {
        HolidayCatalog.holidaysForYear(displayedYear, holidayCountries)
    }
    val monthHolidays = remember(displayedYear, displayedMonth, holidayCountries, holidayRefreshTick) {
        HolidayCatalog.holidaysForMonth(displayedYear, displayedMonth, holidayCountries)
    }
    val selectedDayHolidays = remember(monthHolidays, selectedEpochFilter) {
        if (selectedEpochFilter == null) emptyList()
        else monthHolidays[selectedEpochFilter].orEmpty()
    }
    val selectedDaySpecialOccasions = remember(items, selectedEpochFilter) {
        if (selectedEpochFilter == null) emptyList()
        else items.filter { it.kind == "SPECIAL_DAY" && it.epochDay == selectedEpochFilter }
    }

    val filtered = remember(items, selectedTab, selectedEpochFilter) {
        val targetKind = if (selectedTab == 0) "EVENT" else "SPECIAL_DAY"
        items.filter {
            it.kind == targetKind && (selectedTab != 0 || selectedEpochFilter == null || it.epochDay == selectedEpochFilter)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingItem = null
                    showEditor = true
                },
                modifier = Modifier.testTag("calendar_add_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = strings.addCalendarItem)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            BaynanaTabRow(
                selectedTabIndex = selectedTab,
                titles = listOf(strings.eventsTab, strings.specialDaysTab),
                onSelectTab = { selectedTab = it },
                tabTestTags = listOf("calendar_tab_events", "calendar_tab_special_days")
            )

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    val forward = targetState >= initialState
                    (slideInHorizontally(
                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                        initialOffsetX = { w -> if (forward) -w else w }
                    ) + fadeIn(tween(180))) togetherWith (slideOutHorizontally(
                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                        targetOffsetX = { w -> if (forward) w else -w }
                    ) + fadeOut(tween(180)))
                },
                label = "calendar_tab_transition",
                modifier = Modifier.weight(1f)
            ) { currentTab ->
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (currentTab == 0) {
                    item(key = "monthly_grid") {
                        MonthlyCalendarGridCard(
                            year = displayedYear,
                            month = displayedMonth,
                            todayEpoch = todayEpoch,
                            selectedEpochDay = selectedEpochFilter,
                            eventEpochDays = remember(items) { items.map { it.epochDay }.toSet() },
                            holidayEpochDays = monthHolidays.keys,
                            holidaysBtnLabel = strings.setHolidaysBtn,
                            onOpenHolidaysSettings = { showHolidayDialog = true },
                            isArabic = isArabic,
                            onPrevMonth = {
                                if (displayedMonth == 0) {
                                    displayedMonth = 11
                                    displayedYear -= 1
                                } else displayedMonth -= 1
                            },
                            onNextMonth = {
                                if (displayedMonth == 11) {
                                    displayedMonth = 0
                                    displayedYear += 1
                                } else displayedMonth += 1
                            },
                            onSelectDay = { epochDay ->
                                selectedEpochFilter = if (selectedEpochFilter == epochDay) null else epochDay
                            }
                        )
                    }
                    if (selectedEpochFilter != null && (selectedDayHolidays.isNotEmpty() || selectedDaySpecialOccasions.isNotEmpty())) {
                        item(key = "selected_day_holidays_card") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("calendar_selected_day_holidays_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "📅 ${EpochDayUtils.formatEpochDayUtc(selectedEpochFilter!!)}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    selectedDayHolidays.forEach { h ->
                                        Text(
                                            text = "🎉 ${if (isArabic) h.titleAr else h.titleEn}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = HeartGlow
                                        )
                                    }
                                    selectedDaySpecialOccasions.forEach { sp ->
                                        Text(
                                            text = "💞 ${sp.title}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item(key = "empty_state") {
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = if (selectedEpochFilter != null) {
                                        if (isArabic) "مفيش مواعيد متسجلة في اليوم ده — اضغط + للإضافة"
                                        else "No events on selected day — tap + to add"
                                    } else strings.addCalendarItem,
                                    style = MaterialTheme.typography.bodyLarge,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { item ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editingItem = item
                                    showEditor = true
                                },
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (item.showOnHome) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(
                                            if (item.kind == "SPECIAL_DAY") Icons.Default.Favorite else Icons.Default.Event,
                                            contentDescription = null,
                                            tint = if (item.kind == "SPECIAL_DAY") HeartGlow else MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text(item.title, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = if (item.kind == "EVENT") {
                                                    "${EpochDayUtils.formatEpochDayUtc(item.epochDay)} • ${EpochDayUtils.formatTimeMinutes(item.timeMinutes, isArabic)}"
                                                } else {
                                                    EpochDayUtils.formatEpochDayUtc(item.epochDay)
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (item.alertMinutes >= 0) {
                                        Icon(
                                            Icons.Default.NotificationsActive,
                                            contentDescription = strings.alertLabel,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp).padding(end = 4.dp)
                                        )
                                    }
                                    if (item.showOnHome) {
                                        Icon(Icons.Default.PushPin, contentDescription = "Pinned", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }

                                if (item.kind == "SPECIAL_DAY") {
                                    Spacer(Modifier.height(8.dp))
                                    val anchorMs = item.createdAt.takeIf { it > 0L }
                                        ?: pairingAnchorMs.takeIf { it > 0L }
                                        ?: item.updatedAt
                                    val counterState = EpochDayUtils.computeSpecialDayCounter(
                                        epochDay = item.epochDay,
                                        countFromDayOne = item.countFromDayOne,
                                        repeatAnnually = item.repeatAnnually,
                                        todayEpochDay = todayEpoch,
                                        anchorTimestampMs = anchorMs
                                    )
                                    val daysLabel = when {
                                        counterState.isCountdown && counterState.isToday -> strings.todayCountdownLabel
                                        counterState.isCountdown -> "${strings.daysLeftPrefix} ${counterState.days} ${strings.dayLabel}"
                                        counterState.days == 0L -> "${strings.togetherForDays} ${strings.lessThanOneDayLabel}"
                                        counterState.days == 1L -> strings.togetherOneDayLabel
                                        else -> "${strings.togetherForDays} ${counterState.days} ${strings.dayLabel}"
                                    }
                                    Text(
                                        daysLabel,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (!counterState.isCountdown && counterState.days > 0) {
                                        val next100 = ((counterState.days / 100) + 1) * 100
                                        val daysTo100 = next100 - counterState.days
                                        Text(
                                            "${strings.milestone100Days}: ${next100} (${strings.daysLeftPrefix} $daysTo100 ${strings.dayLabel})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (item.alertMinutes >= 0) {
                                    Spacer(Modifier.height(4.dp))
                                    val alertText = when (item.alertMinutes) {
                                        0 -> strings.alertAtTime
                                        60 -> strings.alert1Hour
                                        1440 -> strings.alert1Day
                                        else -> strings.alertAtTime
                                    }
                                    Text(
                                        "🔔 ${strings.alertLabel}: $alertText",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                if (item.notes.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(item.notes, style = MaterialTheme.typography.bodyMedium)
                                }

                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    TextButton(onClick = { onExportToSystemCalendar(item) }) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(strings.exportToPhoneCal)
                                    }
                                    IconButton(
                                        onClick = { pendingDeleteItemId = item.id },
                                        modifier = Modifier.testTag("calendar_delete_item_btn_${item.id}")
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = strings.deleteBtn)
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

    if (showEditor) {
        val ex = editingItem
        val kind = remember(ex, selectedTab) { ex?.kind ?: if (selectedTab == 0) "EVENT" else "SPECIAL_DAY" }
        var title by remember(ex) { mutableStateOf(ex?.title ?: "") }
        var notes by remember(ex) { mutableStateOf(ex?.notes ?: "") }
        var epochDay by remember(ex) { mutableLongStateOf(ex?.epochDay ?: (selectedEpochFilter ?: todayEpoch)) }
        var timeMinutes by remember(ex) { mutableIntStateOf(ex?.timeMinutes ?: 540) }
        var alertMinutes by remember(ex) { mutableIntStateOf(ex?.alertMinutes ?: -1) }
        var countDayOne by remember(ex) { mutableStateOf(ex?.countFromDayOne ?: true) }
        var repeatAnnual by remember(ex) { mutableStateOf(ex?.repeatAnnually ?: false) }
        var showOnHome by remember(ex) { mutableStateOf(ex?.showOnHome ?: false) }
        var showDatePicker by remember { mutableStateOf(false) }
        var showTimePicker by remember { mutableStateOf(false) }

        val editorTitle = when {
            ex != null && kind == "SPECIAL_DAY" -> strings.specialDaysTab
            ex != null -> strings.eventsTab
            kind == "SPECIAL_DAY" -> strings.addSpecialDayTitle
            else -> strings.addEventTitle
        }

        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(editorTitle) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(strings.eventTitleHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(strings.eventNotesHint) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(EpochDayUtils.formatEpochDayUtc(epochDay))
                    }
                    if (kind == "EVENT") {
                        OutlinedButton(
                            onClick = { showTimePicker = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("calendar_event_time_btn")
                        ) {
                            Icon(Icons.Default.Schedule, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("${strings.eventTimeLabel}: ${EpochDayUtils.formatTimeMinutes(timeMinutes, isArabic)}")
                        }
                    }
                    Text(strings.alertLabel, style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            -1 to strings.alertNone,
                            0 to strings.alertAtTime,
                            60 to strings.alert1Hour,
                            1440 to strings.alert1Day
                        ).forEach { (mins, label) ->
                            FilterChip(
                                selected = alertMinutes == mins,
                                onClick = { alertMinutes = mins },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    if (kind == "SPECIAL_DAY") {
                        val previewAnchorMs = ex?.createdAt?.takeIf { it > 0L }
                            ?: pairingAnchorMs.takeIf { it > 0L }
                            ?: ex?.updatedAt
                            ?: 0L
                        val previewState = EpochDayUtils.computeSpecialDayCounter(
                            epochDay = epochDay,
                            countFromDayOne = countDayOne,
                            repeatAnnually = repeatAnnual,
                            todayEpochDay = todayEpoch,
                            anchorTimestampMs = previewAnchorMs
                        )
                        val previewText = when {
                            previewState.isCountdown && previewState.isToday -> strings.todayCountdownLabel
                            previewState.isCountdown -> "${strings.daysLeftPrefix} ${previewState.days} ${strings.dayLabel}"
                            previewState.days == 0L -> "${strings.togetherForDays} ${strings.lessThanOneDayLabel}"
                            previewState.days == 1L -> strings.togetherOneDayLabel
                            else -> "${strings.togetherForDays} ${previewState.days} ${strings.dayLabel}"
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "💞 $previewText",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp, horizontal = 12.dp)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(strings.countFromDayOneLabel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = countDayOne,
                                onCheckedChange = {
                                    countDayOne = it
                                    if (it) repeatAnnual = false
                                }
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(strings.repeatAnnuallyLabel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = repeatAnnual,
                                onCheckedChange = {
                                    repeatAnnual = it
                                    if (it) countDayOne = false
                                }
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(strings.pinToHomeLabel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = showOnHome, onCheckedChange = { showOnHome = it })
                        }
                    }
                }
            },
            confirmButton = {
                EqualWidthDialogActionRow(
                    cancelText = strings.cancelBtn,
                    confirmText = strings.saveBtn,
                    confirmEnabled = title.isNotBlank(),
                    onCancel = { showEditor = false },
                    onConfirm = {
                        onSaveItem(
                            ex?.id, kind, title, notes, epochDay,
                            timeMinutes, alertMinutes, countDayOne, repeatAnnual, showOnHome, "rose"
                        )
                        showEditor = false
                    }
                )
            }
        )

        if (showDatePicker) {
            val state = rememberDatePickerState(initialSelectedDateMillis = EpochDayUtils.epochDayToUtcMillis(epochDay))
            DatePickerDialog(
                onDismissRequest = { showDatePicker = false },
                confirmButton = {
                    CircularConfirmButton(
                        text = strings.saveBtn,
                        onClick = {
                            state.selectedDateMillis?.let { epochDay = EpochDayUtils.datePickerMillisToEpochDay(it) }
                            showDatePicker = false
                        }
                    )
                },
                dismissButton = {
                    CircularCancelButton(
                        text = strings.cancelBtn,
                        onClick = { showDatePicker = false }
                    )
                }
            ) { DatePicker(state = state) }
        }

        if (showTimePicker) {
            val timeState = rememberTimePickerState(
                initialHour = (timeMinutes / 60).coerceIn(0, 23),
                initialMinute = (timeMinutes % 60).coerceIn(0, 59),
                is24Hour = false
            )
            AlertDialog(
                onDismissRequest = { showTimePicker = false },
                title = { Text(strings.eventTimeLabel) },
                text = { TimePicker(state = timeState) },
                confirmButton = {
                    CircularConfirmButton(
                        text = strings.saveBtn,
                        onClick = {
                            timeMinutes = timeState.hour * 60 + timeState.minute
                            showTimePicker = false
                        }
                    )
                },
                dismissButton = {
                    CircularCancelButton(
                        text = strings.cancelBtn,
                        onClick = { showTimePicker = false }
                    )
                }
            )
        }
    }

    if (showHolidayDialog) {
        AlertDialog(
            onDismissRequest = { showHolidayDialog = false },
            title = {
                Text(
                    text = "🎉 ${strings.setHolidaysBtn} — $displayedYear",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HolidayCatalog.availableCountries.forEach { preset ->
                            val selected = preset.code in holidayCountries
                            FilterChip(
                                selected = selected,
                                onClick = { onToggleHolidayCountry(preset.code) },
                                label = { Text(if (isArabic) preset.nameAr else preset.nameEn) },
                                modifier = Modifier.testTag("holiday_country_chip_${preset.code}")
                            )
                        }
                    }
                    if (yearHolidays.isEmpty()) {
                        Text(
                            text = if (isArabic) "فعّل مصر لعرض كل الأعياد الرسمية."
                            else "Enable Egypt to view all official holidays.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp)
                                .testTag("calendar_year_holidays_list"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(yearHolidays, key = { "${it.epochDay}|${it.titleEn}" }) { h ->
                                val isTodayHoliday = h.epochDay == todayEpoch
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isTodayHoliday) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (isArabic) h.titleAr else h.titleEn,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (isTodayHoliday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = EpochDayUtils.formatEpochDayUtc(h.epochDay),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (isTodayHoliday) {
                                            Text(
                                                text = if (isArabic) "اليوم" else "Today",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                CircularCancelButton(
                    text = strings.closeBtn,
                    onClick = { showHolidayDialog = false }
                )
            }
        )
    }

    pendingDeleteItemId?.let { targetId ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItemId = null },
            title = { Text(strings.deleteConfirmTitle) },
            text = { Text(strings.deleteCalendarItemConfirmBody) },
            confirmButton = {
                EqualWidthDialogActionRow(
                    cancelText = strings.cancelBtn,
                    confirmText = strings.deleteBtn,
                    confirmColors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onCancel = { pendingDeleteItemId = null },
                    onConfirm = {
                        onDeleteItem(targetId)
                        pendingDeleteItemId = null
                    },
                    confirmTag = "calendar_confirm_delete_btn"
                )
            }
        )
    }
}

@Composable
private fun MonthlyCalendarGridCard(
    year: Int,
    month: Int,
    todayEpoch: Long,
    selectedEpochDay: Long?,
    eventEpochDays: Set<Long>,
    holidayEpochDays: Set<Long>,
    holidaysBtnLabel: String,
    onOpenHolidaysSettings: () -> Unit,
    isArabic: Boolean,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDay: (Long) -> Unit
) {
    val cal = remember(year, month) {
        Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
    val monthTitle = remember(year, month, isArabic) {
        val locale = if (isArabic) Locale.forLanguageTag("ar-EG") else Locale.ENGLISH
        SimpleDateFormat("MMMM yyyy", locale).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }.format(cal.time)
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDayOffset = cal.get(Calendar.DAY_OF_WEEK) - 1 // Sunday = 0
    val startEpoch = EpochDayUtils.ymdToEpochDay(year, month, 1)

    val weekDays = if (isArabic) listOf("ح", "ن", "ث", "ر", "خ", "ج", "س") else listOf("S", "M", "T", "W", "T", "F", "S")

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = onOpenHolidaysSettings,
                    shape = CircleShape,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("calendar_set_holidays_button")
                ) {
                    Text(
                        text = "🎉 $holidaysBtnLabel",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrevMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous")
                }
                Text(
                    text = monthTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                IconButton(onClick = onNextMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next")
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                weekDays.forEach { d ->
                    Text(
                        text = d,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            val totalCells = firstDayOffset + daysInMonth
            val rows = (totalCells + 6) / 7
            for (r in 0 until rows) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (c in 0 until 7) {
                        val idx = r * 7 + c
                        val dayNum = idx - firstDayOffset + 1
                        if (dayNum !in 1..daysInMonth) {
                            Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                        } else {
                            val epoch = startEpoch + (dayNum - 1)
                            val isSelected = selectedEpochDay == epoch
                            val isToday = todayEpoch == epoch
                            val hasEvent = epoch in eventEpochDays
                            val hasHoliday = epoch in holidayEpochDays
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .padding(2.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isSelected -> MaterialTheme.colorScheme.primary
                                            isToday -> MaterialTheme.colorScheme.primaryContainer
                                            hasHoliday -> HeartGlow.copy(alpha = 0.16f)
                                            hasEvent -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                            else -> androidx.compose.ui.graphics.Color.Transparent
                                        }
                                    )
                                    .border(
                                        width = if (isToday && !isSelected) 1.5.dp else 0.dp,
                                        color = if (isToday && !isSelected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable { onSelectDay(epoch) },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "$dayNum",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = if (isToday || isSelected || hasHoliday) FontWeight.Bold else FontWeight.Normal
                                        ),
                                        color = when {
                                            isSelected -> MaterialTheme.colorScheme.onPrimary
                                            hasHoliday -> HeartGlow
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    if (hasEvent || hasHoliday) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            if (hasEvent) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary)
                                                )
                                            }
                                            if (hasHoliday) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(if (isSelected) MaterialTheme.colorScheme.onPrimary else HeartGlow)
                                                )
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
    }
}
