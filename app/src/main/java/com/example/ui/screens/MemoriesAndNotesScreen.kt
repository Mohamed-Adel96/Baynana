package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.db.MemoryPhotoEntity
import com.example.data.db.SharedNoteEntity
import com.example.ui.components.PhotoEditorDialog
import com.example.ui.components.ZoomableImageDialog
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.HeartGlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val SMART_FOLDER_FAVORITES = "__FAVORITES__"
private const val SMART_FOLDER_VIDEOS = "__VIDEOS__"
private const val SMART_FOLDER_NOTES = "__NOTES__"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoriesAndNotesScreen(
    strings: AppStrings,
    isArabic: Boolean,
    memories: List<MemoryPhotoEntity>,
    notes: List<SharedNoteEntity>,
    onAddMemoryMedia: (uri: Uri?, editedPath: String?, isVideo: Boolean, album: String, caption: String, epochDay: Long) -> Unit,
    onToggleMemoryFavorite: (MemoryPhotoEntity) -> Unit,
    onUpdateMemoryMeta: (String, String, String, Long) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onDownloadAllPhotos: () -> Unit,
    onSaveNote: (id: String?, title: String, content: String, mode: String, epochDay: Long, isDraft: Boolean) -> Unit,
    onDeleteNote: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var targetStoryEpochDay by remember { mutableLongStateOf(System.currentTimeMillis() / 86_400_000L) }
    var pendingPickedMediaUri by remember { mutableStateOf<Uri?>(null) }
    var pendingEditedPhotoPath by remember { mutableStateOf<String?>(null) }
    var pendingIsVideo by remember { mutableStateOf(false) }
    var showPhotoEditorUri by remember { mutableStateOf<Uri?>(null) }

    var editingMemory by remember { mutableStateOf<MemoryPhotoEntity?>(null) }
    var selectedAlbumFilter by remember { mutableStateOf<String?>(null) }
    var zoomImagePath by remember { mutableStateOf<String?>(null) }
    var playingVideoPath by remember { mutableStateOf<String?>(null) }

    var showNoteEditor by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<SharedNoteEntity?>(null) }
    var showMediaTypeDialog by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingIsVideo = false
            pendingEditedPhotoPath = null
            pendingPickedMediaUri = uri
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingIsVideo = true
            pendingEditedPhotoPath = null
            pendingPickedMediaUri = uri
        }
    }

    val dateFormatter = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (selectedTab == 2) {
                        editingNote = null
                        showNoteEditor = true
                    } else {
                        targetStoryEpochDay = System.currentTimeMillis() / 86_400_000L
                        showMediaTypeDialog = true
                    }
                },
                modifier = Modifier.testTag("memories_add_fab")
            ) {
                Icon(
                    if (selectedTab == 2) Icons.Default.NoteAlt else Icons.Default.AddPhotoAlternate,
                    contentDescription = if (selectedTab == 2) strings.writeNoteBtn else strings.addPhotoBtn
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text(strings.storyTab) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text(strings.albumsTab) })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text(strings.notesTab) })
            }

            when (selectedTab) {
                0 -> {
                    // Story Timeline (Photos + Videos)
                    if (memories.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(strings.emptyMemoriesBody, style = MaterialTheme.typography.bodyLarge)
                        }
                    } else {
                        val grouped = remember(memories) {
                            memories.groupBy { it.storyDateEpochDay }
                        }
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            item {
                                OutlinedButton(
                                    onClick = onDownloadAllPhotos,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("download_all_photos_button")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(strings.downloadAllPhotosBtn)
                                }
                            }
                            grouped.forEach { (epochDay, dayItems) ->
                                item(key = "header_$epochDay") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            dateFormatter.format(Date(epochDay * 86_400_000L)),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        TextButton(onClick = {
                                            targetStoryEpochDay = epochDay
                                            showMediaTypeDialog = true
                                        }) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(strings.addPhotoBtn)
                                        }
                                    }
                                }
                                items(dayItems, key = { it.id }) { item ->
                                    MemoryMediaCard(
                                        photo = item,
                                        isArabic = isArabic,
                                        onOpenMedia = {
                                            if (item.localImagePath.endsWith(".mp4", ignoreCase = true)) {
                                                playingVideoPath = item.localImagePath
                                            } else {
                                                zoomImagePath = item.localImagePath
                                            }
                                        },
                                        onToggleFavorite = { onToggleMemoryFavorite(item) },
                                        onEditMeta = { editingMemory = item }
                                    )
                                }
                            }
                        }
                    }
                }
                1 -> {
                    // Smart Folders (Favorites, Videos, Notes) + Custom Albums
                    val favoriteItems = remember(memories) { memories.filter { it.isFavorite } }
                    val videoItems = remember(memories) {
                        memories.filter { it.localImagePath.endsWith(".mp4", ignoreCase = true) }
                    }
                    val customAlbums = remember(memories) {
                        memories.groupBy { it.albumName.ifBlank { "Photos" } }
                    }

                    if (selectedAlbumFilter == null) {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(155.dp),
                            contentPadding = PaddingValues(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item(key = SMART_FOLDER_FAVORITES) {
                                SmartFolderCard(
                                    title = strings.favoritesTab,
                                    count = favoriteItems.size,
                                    emoji = "❤️",
                                    onClick = { selectedAlbumFilter = SMART_FOLDER_FAVORITES }
                                )
                            }
                            item(key = SMART_FOLDER_VIDEOS) {
                                SmartFolderCard(
                                    title = if (isArabic) "الفيديوهات" else "Videos",
                                    count = videoItems.size,
                                    emoji = "🎬",
                                    onClick = { selectedAlbumFilter = SMART_FOLDER_VIDEOS }
                                )
                            }
                            item(key = SMART_FOLDER_NOTES) {
                                SmartFolderCard(
                                    title = strings.notesTab,
                                    count = notes.size,
                                    emoji = "📝",
                                    onClick = { selectedTab = 2 }
                                )
                            }
                            customAlbums.forEach { (albumName, photos) ->
                                item(key = albumName) {
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedAlbumFilter = albumName },
                                        shape = RoundedCornerShape(20.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            val cover = photos.firstOrNull { !it.localImagePath.endsWith(".mp4", true) }?.localImagePath
                                            if (cover != null && File(cover).exists()) {
                                                AsyncImage(
                                                    model = File(cover),
                                                    contentDescription = albumName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(100.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                )
                                            } else {
                                                Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(48.dp))
                                            }
                                            Spacer(Modifier.height(8.dp))
                                            Text(albumName, style = MaterialTheme.typography.titleMedium)
                                            Text("${photos.size}", style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val albumTitle = when (selectedAlbumFilter) {
                            SMART_FOLDER_FAVORITES -> strings.favoritesTab
                            SMART_FOLDER_VIDEOS -> if (isArabic) "الفيديوهات" else "Videos"
                            else -> selectedAlbumFilter ?: ""
                        }
                        val albumPhotos = when (selectedAlbumFilter) {
                            SMART_FOLDER_FAVORITES -> favoriteItems
                            SMART_FOLDER_VIDEOS -> videoItems
                            else -> customAlbums[selectedAlbumFilter].orEmpty()
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(albumTitle, style = MaterialTheme.typography.titleLarge)
                                TextButton(onClick = { selectedAlbumFilter = null }) {
                                    Text(strings.closeBtn)
                                }
                            }
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(albumPhotos, key = { it.id }) { item ->
                                    MemoryMediaCard(
                                        photo = item,
                                        isArabic = isArabic,
                                        onOpenMedia = {
                                            if (item.localImagePath.endsWith(".mp4", ignoreCase = true)) {
                                                playingVideoPath = item.localImagePath
                                            } else {
                                                zoomImagePath = item.localImagePath
                                            }
                                        },
                                        onToggleFavorite = { onToggleMemoryFavorite(item) },
                                        onEditMeta = { editingMemory = item }
                                    )
                                }
                            }
                        }
                    }
                }
                2 -> {
                    // Shared Notes (Write Alone vs Write Together + Clock Date + Drafts)
                    if (notes.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(strings.emptyNotesBody, style = MaterialTheme.typography.bodyLarge)
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(notes, key = { it.id }) { note ->
                                val canEdit = note.mode == "TOGETHER" || note.authorId == "ME"
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = canEdit) {
                                            editingNote = note
                                            showNoteEditor = true
                                        },
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                note.title.ifBlank { strings.notesTab },
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (note.isDraft) {
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = MaterialTheme.colorScheme.primaryContainer
                                                    ) {
                                                        Text(
                                                            strings.draftBadge,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                    Spacer(Modifier.width(6.dp))
                                                }
                                                Icon(
                                                    if (note.mode == "TOGETHER") Icons.Default.Group else Icons.Default.Lock,
                                                    contentDescription = note.mode,
                                                    modifier = Modifier.size(18.dp),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(note.content, style = MaterialTheme.typography.bodyLarge)
                                        Spacer(Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                dateFormatter.format(Date(note.displayEpochDay * 86_400_000L)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (canEdit) {
                                                IconButton(onClick = { onDeleteNote(note.id) }) {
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
        }
    }

    if (showMediaTypeDialog) {
        AlertDialog(
            onDismissRequest = { showMediaTypeDialog = false },
            title = { Text(if (isArabic) "إضافة ذكرى جديدة" else "Add New Memory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            showMediaTypeDialog = false
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.addPhotoBtn)
                    }
                    OutlinedButton(
                        onClick = {
                            showMediaTypeDialog = false
                            videoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.addVideoBtn)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMediaTypeDialog = false }) { Text(strings.cancelBtn) }
            }
        )
    }

    // New Photo/Video Metadata + Optional In-App Photo Editor
    pendingPickedMediaUri?.let { uri ->
        var albumName by remember {
            mutableStateOf(
                when {
                    pendingIsVideo -> "Videos"
                    selectedAlbumFilter != null && !selectedAlbumFilter!!.startsWith("__") -> selectedAlbumFilter!!
                    isArabic -> "ذكرياتنا"
                    else -> "Our Story"
                }
            )
        }
        var caption by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingPickedMediaUri = null },
            title = { Text(if (pendingIsVideo) strings.addVideoBtn else strings.addPhotoBtn) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!pendingIsVideo) {
                        OutlinedButton(
                            onClick = { showPhotoEditorUri = uri },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Brush, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (pendingEditedPhotoPath != null) (if (isArabic) "تم تعديل الصورة ✓" else "Photo Edited ✓")
                                else (if (isArabic) "تعديل ورسم على الصورة" else "Edit / Doodle Photo")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = albumName,
                        onValueChange = { albumName = it },
                        label = { Text(strings.albumNameHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it },
                        label = { Text(strings.photoCaptionHint) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAddMemoryMedia(
                        if (pendingEditedPhotoPath == null) uri else null,
                        pendingEditedPhotoPath,
                        pendingIsVideo,
                        albumName,
                        caption,
                        targetStoryEpochDay
                    )
                    pendingPickedMediaUri = null
                    pendingEditedPhotoPath = null
                }) { Text(strings.saveBtn) }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingPickedMediaUri = null
                    pendingEditedPhotoPath = null
                }) { Text(strings.cancelBtn) }
            }
        )
    }

    showPhotoEditorUri?.let { editUri ->
        PhotoEditorDialog(
            imageUri = editUri,
            isArabic = isArabic,
            saveText = strings.saveBtn,
            cancelText = strings.cancelBtn,
            onSavedEditedPath = { editedPath ->
                pendingEditedPhotoPath = editedPath
            },
            onDismiss = { showPhotoEditorUri = null }
        )
    }

    // Edit Uploaded Photo & Memo Dialog
    editingMemory?.let { mem ->
        var albumName by remember { mutableStateOf(mem.albumName) }
        var caption by remember { mutableStateOf(mem.caption) }
        var epochDay by remember { mutableLongStateOf(mem.storyDateEpochDay) }
        var showDateDialog by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { editingMemory = null },
            title = { Text(strings.editMemoryTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = albumName,
                        onValueChange = { albumName = it },
                        label = { Text(strings.albumNameHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it },
                        label = { Text(strings.photoCaptionHint) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { showDateDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("${strings.changeMemoryDateBtn}: ${dateFormatter.format(Date(epochDay * 86_400_000L))}")
                    }
                    TextButton(
                        onClick = {
                            onDeleteMemory(mem.id)
                            editingMemory = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.deleteBtn)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateMemoryMeta(mem.id, caption, albumName, epochDay)
                    editingMemory = null
                }) { Text(strings.saveBtn) }
            },
            dismissButton = {
                TextButton(onClick = { editingMemory = null }) { Text(strings.cancelBtn) }
            }
        )

        if (showDateDialog) {
            val pickerState = rememberDatePickerState(initialSelectedDateMillis = epochDay * 86_400_000L)
            DatePickerDialog(
                onDismissRequest = { showDateDialog = false },
                confirmButton = {
                    TextButton(onClick = {
                        pickerState.selectedDateMillis?.let { epochDay = it / 86_400_000L }
                        showDateDialog = false
                    }) { Text(strings.saveBtn) }
                },
                dismissButton = {
                    TextButton(onClick = { showDateDialog = false }) { Text(strings.cancelBtn) }
                }
            ) { DatePicker(state = pickerState) }
        }
    }

    // Shared Note Composer / Editor
    if (showNoteEditor) {
        val existing = editingNote
        var title by remember(existing) { mutableStateOf(existing?.title ?: "") }
        var content by remember(existing) { mutableStateOf(existing?.content ?: "") }
        var mode by remember(existing) { mutableStateOf(existing?.mode ?: "TOGETHER") }
        var displayEpoch by remember(existing) {
            mutableLongStateOf(existing?.displayEpochDay ?: (System.currentTimeMillis() / 86_400_000L))
        }
        var showClockPicker by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = {
                if (title.isNotBlank() || content.isNotBlank()) {
                    onSaveNote(existing?.id, title, content, mode, displayEpoch, true)
                }
                showNoteEditor = false
            },
            title = { Text(strings.writeNoteBtn) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(strings.eventTitleHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text(strings.notesTab) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = mode == "TOGETHER",
                            onClick = { mode = "TOGETHER" },
                            label = { Text(strings.writeTogetherMode, style = MaterialTheme.typography.labelSmall) }
                        )
                        FilterChip(
                            selected = mode == "ALONE",
                            onClick = { mode = "ALONE" },
                            label = { Text(strings.writeAloneMode, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    OutlinedButton(
                        onClick = { showClockPicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("${strings.changeMemoryDateBtn}: ${dateFormatter.format(Date(displayEpoch * 86_400_000L))}")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = title.isNotBlank() || content.isNotBlank(),
                    onClick = {
                        onSaveNote(existing?.id, title, content, mode, displayEpoch, false)
                        showNoteEditor = false
                    }
                ) { Text(strings.publishNoteBtn) }
            },
            dismissButton = {
                TextButton(
                    enabled = title.isNotBlank() || content.isNotBlank(),
                    onClick = {
                        onSaveNote(existing?.id, title, content, mode, displayEpoch, true)
                        showNoteEditor = false
                    }
                ) { Text(strings.saveDraftBtn) }
            }
        )

        if (showClockPicker) {
            val state = rememberDatePickerState(initialSelectedDateMillis = displayEpoch * 86_400_000L)
            DatePickerDialog(
                onDismissRequest = { showClockPicker = false },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { displayEpoch = it / 86_400_000L }
                        showClockPicker = false
                    }) { Text(strings.saveBtn) }
                },
                dismissButton = {
                    TextButton(onClick = { showClockPicker = false }) { Text(strings.cancelBtn) }
                }
            ) { DatePicker(state = state) }
        }
    }

    zoomImagePath?.let { path ->
        val f = File(path)
        if (f.exists()) {
            ZoomableImageDialog(
                imageModel = f,
                contentDescription = strings.storyTab,
                closeText = strings.closeBtn,
                saveText = strings.savePhotoBtn,
                confirmSaveTitle = strings.savePhotoConfirmTitle,
                confirmSaveBody = strings.savePhotoConfirmBody,
                confirmSaveYesText = strings.saveBtn,
                confirmSaveCancelText = strings.cancelBtn,
                savedSuccessText = strings.photoSavedMsg,
                saveFailedText = strings.photoSaveFailedMsg,
                onDismiss = { zoomImagePath = null }
            )
        }
    }

    playingVideoPath?.let { path ->
        VideoPlayerDialog(
            videoPath = path,
            closeText = strings.closeBtn,
            onDismiss = { playingVideoPath = null }
        )
    }
}

@Composable
private fun SmartFolderCard(
    title: String,
    count: Int,
    emoji: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(emoji, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text("$count", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun MemoryMediaCard(
    photo: MemoryPhotoEntity,
    isArabic: Boolean,
    onOpenMedia: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEditMeta: () -> Unit
) {
    val isVideo = photo.localImagePath.endsWith(".mp4", ignoreCase = true)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column {
            val file = File(photo.localImagePath)
            if (file.exists()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clickable { onOpenMedia() },
                    contentAlignment = Alignment.Center
                ) {
                    if (isVideo) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF231B1F)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Default.PlayCircle,
                                    contentDescription = "Play video",
                                    tint = Color.White,
                                    modifier = Modifier.size(56.dp)
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    if (isArabic) "فيديو محفوظ — اضغط للتشغيل" else "Tap to Play Video",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    } else {
                        AsyncImage(
                            model = file,
                            contentDescription = photo.caption,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                            color = Color.Black.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                        ) {
                            Icon(
                                Icons.Default.ZoomIn,
                                contentDescription = "Zoom",
                                tint = Color.White,
                                modifier = Modifier.padding(6.dp).size(18.dp)
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(photo.albumName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    if (photo.caption.isNotBlank()) {
                        Text(photo.caption, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Row {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            if (photo.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (photo.isFavorite) HeartGlow else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onEditMeta) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit")
                    }
                }
            }
        }
    }
}
