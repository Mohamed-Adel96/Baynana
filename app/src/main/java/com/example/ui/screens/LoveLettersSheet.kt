package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.audio.AmbientMusicPlayer
import com.example.core.audio.AppSoundEffect
import com.example.core.audio.LocalSoundEffects
import com.example.core.time.EpochDayUtils
import com.example.data.db.LoveLetterEntity
import com.example.ui.components.CircularCancelButton
import com.example.ui.components.CircularConfirmButton
import com.example.ui.i18n.AppStrings

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun LoveLettersScreen(
    strings: AppStrings,
    isArabic: Boolean,
    letters: List<LoveLetterEntity>,
    musicPlayer: AmbientMusicPlayer,
    onSendLetter: (title: String, body: String, stationeryId: String, musicTrackId: String, delayHours: Int) -> Unit,
    onMarkOpened: (String) -> Unit,
    onDeleteLetters: (Collection<String>) -> Unit = {},
    onBack: () -> Unit
) {
    val playSound = LocalSoundEffects.current
    var showComposer by remember { mutableStateOf(false) }
    var readingLetter by remember { mutableStateOf<LoveLetterEntity?>(null) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDeleteIds by remember { mutableStateOf<Set<String>?>(null) }

    BackHandler(enabled = isSelectionMode) {
        isSelectionMode = false
        selectedIds = emptySet()
    }

    DisposableEffect(readingLetter?.id) {
        val letter = readingLetter
        if (letter != null) {
            onMarkOpened(letter.id)
            musicPlayer.playMelody(letter.musicTrackId)
        } else {
            musicPlayer.stop()
        }
        onDispose { musicPlayer.stop() }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top),
                title = {
                    Text(
                        text = if (isSelectionMode) {
                            "${strings.selectBtn} (${selectedIds.size})"
                        } else {
                            strings.loveLettersTitle
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (isSelectionMode) {
                                isSelectionMode = false
                                selectedIds = emptySet()
                            } else {
                                onBack()
                            }
                        }
                    ) {
                        Icon(
                            if (isSelectionMode) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.closeBtn
                        )
                    }
                },
                actions = {
                    if (isSelectionMode) {
                        val allSelected = letters.isNotEmpty() && selectedIds.size == letters.size
                        TextButton(
                            onClick = {
                                selectedIds = if (allSelected) emptySet() else letters.map { it.id }.toSet()
                            },
                            modifier = Modifier.testTag("love_letters_select_all_btn")
                        ) {
                            Text(if (allSelected) strings.clearSelectionBtn else strings.selectAllBtn)
                        }
                        IconButton(
                            enabled = selectedIds.isNotEmpty(),
                            onClick = { pendingDeleteIds = selectedIds },
                            modifier = Modifier.testTag("love_letters_delete_selected_btn")
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = strings.deleteSelectedBtn,
                                tint = if (selectedIds.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (letters.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                isSelectionMode = true
                                selectedIds = emptySet()
                            },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .testTag("love_letters_select_mode_btn")
                        ) {
                            Icon(Icons.Default.Checklist, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.selectBtn, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (!isSelectionMode) {
                FloatingActionButton(
                    onClick = {
                        playSound(AppSoundEffect.TAP)
                        showComposer = true
                    },
                    modifier = Modifier.testTag("love_letter_add_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = strings.writeLoveLetter)
                }
            }
        }
    ) { innerPadding ->
        if (letters.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(strings.emptyLettersBody, style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(letters, key = { it.id }) { letter ->
                    val isLockedScheduled = letter.senderId == "PARTNER" &&
                        letter.deliverAt > System.currentTimeMillis()
                    val isSelected = letter.id in selectedIds
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .then(
                                if (isSelected) {
                                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(22.dp))
                                } else {
                                    Modifier
                                }
                            )
                            .combinedClickable(
                                onClick = {
                                    if (isSelectionMode) {
                                        selectedIds = if (isSelected) selectedIds - letter.id else selectedIds + letter.id
                                    } else if (!isLockedScheduled) {
                                        playSound(AppSoundEffect.LOVE_LETTER)
                                        readingLetter = letter
                                    }
                                },
                                onLongClick = {
                                    isSelectionMode = true
                                    selectedIds = selectedIds + letter.id
                                }
                            ),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = stationeryGradient(letter.stationeryId).first.copy(alpha = 0.28f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isSelectionMode) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) selectedIds + letter.id else selectedIds - letter.id
                                    }
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Icon(
                                if (isLockedScheduled) Icons.Default.LockClock else Icons.Default.MailOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(letter.title, style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (isLockedScheduled) {
                                        "${strings.scheduledLockedPrefix} ${EpochDayUtils.formatDateTime12h(letter.deliverAt, isArabic)}"
                                    } else {
                                        "${letter.senderName} • ${EpochDayUtils.formatDateTime12h(letter.createdAt, isArabic)}"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (letter.musicTrackId != "none") {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                            if (!isSelectionMode) {
                                IconButton(
                                    onClick = { pendingDeleteIds = setOf(letter.id) },
                                    modifier = Modifier.testTag("delete_letter_${letter.id}")
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = strings.deleteBtn,
                                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showComposer) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var stationery by remember { mutableStateOf("rose_parchment") }
        var musicTrack by remember { mutableStateOf("moonlight") }
        var delayHours by remember { mutableIntStateOf(0) }

        AlertDialog(
            onDismissRequest = { showComposer = false },
            title = { Text(strings.writeLoveLetter) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(strings.letterTitleHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text(strings.letterBodyHint) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(strings.stationeryLabel, style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("rose_parchment", "cream_linen", "starry_plum").forEach { st ->
                            FilterChip(
                                selected = stationery == st,
                                onClick = { stationery = st },
                                label = {
                                    Text(
                                        when (st) {
                                            "rose_parchment" -> if (isArabic) "وردي" else "Rose"
                                            "cream_linen" -> if (isArabic) "كريمي" else "Cream"
                                            else -> if (isArabic) "ليلي" else "Starry"
                                        }
                                    )
                                }
                            )
                        }
                    }
                    Text(strings.backgroundMusicLabel, style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("moonlight", "rose_waltz", "none").forEach { tr ->
                            FilterChip(
                                selected = musicTrack == tr,
                                onClick = { musicTrack = tr },
                                label = {
                                    Text(
                                        when (tr) {
                                            "moonlight" -> if (isArabic) "ضوء القمر" else "Moonlight"
                                            "rose_waltz" -> if (isArabic) "فالس الورد" else "Rose Waltz"
                                            else -> if (isArabic) "بدون" else "None"
                                        }
                                    )
                                }
                            )
                        }
                    }
                    Text(strings.scheduleDeliveryLabel, style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            0 to strings.deliverNow,
                            1 to strings.deliverLater1Hr,
                            24 to strings.deliverTomorrow,
                            72 to strings.deliverIn3Days,
                            168 to strings.deliverIn7Days,
                            240 to strings.deliverIn10Days
                        ).forEach { (hrs, lbl) ->
                            FilterChip(
                                selected = delayHours == hrs,
                                onClick = { delayHours = hrs },
                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.sendLetterBtn,
                    enabled = title.isNotBlank() && body.isNotBlank(),
                    onClick = {
                        onSendLetter(title, body, stationery, musicTrack, delayHours)
                        showComposer = false
                    }
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = { showComposer = false }
                )
            }
        )
    }

    pendingDeleteIds?.let { targets ->
        AlertDialog(
            onDismissRequest = { pendingDeleteIds = null },
            title = { Text(strings.deleteConfirmTitle) },
            text = { Text(strings.deleteSelectedLettersConfirmBody) },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.deleteBtn,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("love_letters_confirm_delete_btn"),
                    onClick = {
                        onDeleteLetters(targets)
                        pendingDeleteIds = null
                        isSelectionMode = false
                        selectedIds = emptySet()
                    }
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = { pendingDeleteIds = null }
                )
            }
        )
    }

    readingLetter?.let { letter ->
        val colors = stationeryGradient(letter.stationeryId)
        AlertDialog(
            onDismissRequest = { readingLetter = null },
            title = { Text(letter.title, style = MaterialTheme.typography.headlineLarge) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(listOf(colors.first.copy(alpha = 0.25f), colors.second.copy(alpha = 0.25f))),
                            RoundedCornerShape(18.dp)
                        )
                        .padding(18.dp)
                ) {
                    Column {
                        Text(
                            letter.body,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.height(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${letter.senderName} • ${EpochDayUtils.formatDateTime12h(letter.createdAt, isArabic)}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    shape = CircleShape,
                    onClick = { readingLetter = null }
                ) { Text(strings.closeBtn) }
            }
        )
    }
}

private fun stationeryGradient(id: String): Pair<Color, Color> = when (id) {
    "cream_linen" -> Color(0xFFE7C8A6) to Color(0xFFF7EFE7)
    "starry_plum" -> Color(0xFF84678C) to Color(0xFFD6C2DE)
    else -> Color(0xFFE08C9D) to Color(0xFFFFE5EA)
}
