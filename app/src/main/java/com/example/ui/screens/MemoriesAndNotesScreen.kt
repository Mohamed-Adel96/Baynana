package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.time.EpochDayUtils
import com.example.data.db.AlbumEntity
import com.example.data.db.MemoryPhotoEntity
import com.example.data.db.SharedNoteEntity
import com.example.ui.components.BaynanaTabRow
import com.example.ui.components.CircularCancelButton
import com.example.ui.components.CircularConfirmButton
import com.example.ui.components.EqualWidthDialogActionRow
import com.example.ui.components.PhotoEditorDialog
import com.example.ui.components.VideoPlayerDialog
import com.example.ui.components.ZoomableImageDialog
import com.example.ui.components.rememberSafeMultiMediaPicker
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.HeartGlow
import java.io.File
import java.util.UUID

private const val SMART_FOLDER_PHOTOS = "__PHOTOS__"
private const val SMART_FOLDER_FAVORITES = "__FAVORITES__"
private const val SMART_FOLDER_VIDEOS = "__VIDEOS__"
private const val SMART_FOLDER_NOTES = "__NOTES__"

private fun isVideoUri(context: Context, uri: Uri): Boolean {
    val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
    val raw = uri.toString()
    return mime.startsWith("video/", ignoreCase = true) ||
        raw.endsWith(".mp4", ignoreCase = true) ||
        raw.endsWith(".mov", ignoreCase = true) ||
        raw.endsWith(".mkv", ignoreCase = true) ||
        raw.endsWith(".webm", ignoreCase = true)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun MemoriesAndNotesScreen(
    strings: AppStrings,
    isArabic: Boolean,
    memories: List<MemoryPhotoEntity>,
    notes: List<SharedNoteEntity>,
    albums: List<AlbumEntity> = emptyList(),
    myDisplayName: String = "",
    partnerDisplayName: String = "",
    onAddMemoryMedia: (uri: Uri?, editedPath: String?, isVideo: Boolean, album: String, caption: String, epochDay: Long) -> Unit,
    onAddMemoriesBatch: (uris: List<Uri>, editedPathsByIndex: Map<Int, String>, album: String, caption: String, epochDay: Long) -> Unit = { uris, editedPathsByIndex, album, caption, epochDay ->
        uris.forEachIndexed { idx, u ->
            val editedPath = editedPathsByIndex[idx]
            onAddMemoryMedia(
                if (editedPath != null) null else u,
                editedPath,
                false,
                album,
                caption,
                epochDay
            )
        }
    },
    onToggleMemoryFavorite: (MemoryPhotoEntity) -> Unit,
    onUpdateMemoryMeta: (String, String, String, Long, String?) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onDownloadAllPhotos: () -> Unit,
    onSaveNote: (id: String?, title: String, content: String, mode: String, epochDay: Long, isDraft: Boolean) -> Unit,
    onToggleNoteFavorite: (SharedNoteEntity) -> Unit = {},
    onDeleteNote: (String) -> Unit,
    onCreateAlbum: (name: String, coverUri: Uri?, selectedMemoryIds: List<String>) -> Unit = { _, _, _ -> },
    onUpdateAlbum: (album: AlbumEntity, newName: String, newCoverUri: Uri?, addMemoryIds: List<String>, addNewPhotoUris: List<Uri>, removeMemoryIds: List<String>) -> Unit = { _, _, _, _, _, _ -> },
    onDeleteAlbum: (AlbumEntity) -> Unit = {},
    onDeleteMemories: (Collection<String>) -> Unit = { ids -> ids.forEach(onDeleteMemory) },
    onDeleteNotes: (Collection<String>) -> Unit = { ids -> ids.forEach(onDeleteNote) },
    onDeleteAlbums: (List<AlbumEntity>) -> Unit = { list -> list.forEach(onDeleteAlbum) },
    onAssignMemoriesToAlbum: (Collection<String>, String) -> Unit = { _, _ -> },
    onRemoveMemoriesFromAlbum: (Collection<String>) -> Unit = {},
    onSetMemoriesFavorite: (Collection<String>, Boolean) -> Unit = { _, _ -> },
    onUpdateMemoriesCaption: (Collection<String>, String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var isGridView by remember { mutableStateOf(false) }
    var targetStoryEpochDay by remember { mutableLongStateOf(EpochDayUtils.localTodayEpochDay()) }
    var pendingBatchUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var pendingEditedPathsByIndex by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var editorTargetUri by remember { mutableStateOf<Uri?>(null) }
    var editorPendingBatchIndex by remember { mutableStateOf<Int?>(null) }
    var editorForEditingMemoryId by remember { mutableStateOf<String?>(null) }
    var editingMemoryNewPath by remember { mutableStateOf<String?>(null) }

    var editingMemory by remember { mutableStateOf<MemoryPhotoEntity?>(null) }
    var selectedAlbumFilter by remember { mutableStateOf<String?>(null) }
    var albumMenuTarget by remember { mutableStateOf<AlbumEntity?>(null) }
    var editingAlbumTarget by remember { mutableStateOf<AlbumEntity?>(null) }
    var showCreateAlbumDialog by remember { mutableStateOf(false) }
    var showChooseAlbumForAddDialog by remember { mutableStateOf(false) }
    var targetAlbumForStoryPick by remember { mutableStateOf<String?>(null) }
    var showBatchAssignAlbumDialog by remember { mutableStateOf(false) }
    var showBatchCommentDialog by remember { mutableStateOf(false) }
    var zoomImagePath by remember { mutableStateOf<String?>(null) }
    var zoomImageIsPartner by remember { mutableStateOf(false) }
    var playingVideoPath by remember { mutableStateOf<String?>(null) }
    var playingVideoIsPartner by remember { mutableStateOf(false) }

    var showNoteEditor by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<SharedNoteEntity?>(null) }
    var longPressedNote by remember { mutableStateOf<SharedNoteEntity?>(null) }

    var isMemSelectionMode by remember { mutableStateOf(false) }
    var selectedMemIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isAlbumSelectionMode by remember { mutableStateOf(false) }
    var selectedAlbumIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isNoteSelectionMode by remember { mutableStateOf(false) }
    var selectedNoteIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    var pendingDeleteMemoryIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingDeleteNoteIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingDeleteAlbums by remember { mutableStateOf<List<AlbumEntity>>(emptyList()) }

    BackHandler(enabled = isMemSelectionMode || isAlbumSelectionMode || isNoteSelectionMode || selectedAlbumFilter != null) {
        when {
            isMemSelectionMode -> {
                isMemSelectionMode = false
                selectedMemIds = emptySet()
            }
            isAlbumSelectionMode -> {
                isAlbumSelectionMode = false
                selectedAlbumIds = emptySet()
            }
            isNoteSelectionMode -> {
                isNoteSelectionMode = false
                selectedNoteIds = emptySet()
            }
            selectedAlbumFilter != null -> selectedAlbumFilter = null
        }
    }

    val openMultiMediaPicker = rememberSafeMultiMediaPicker(
        allowVideo = true,
        maxItems = 25,
        noPickerAppMessage = if (isArabic) "لا يوجد تطبيق معرض لاختيار الصور أو الفيديوهات" else "No gallery app available to pick photos or videos"
    ) { uris ->
        pendingEditedPathsByIndex = emptyMap()
        pendingBatchUris = uris
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    when (selectedTab) {
                        2 -> {
                            editingNote = null
                            showNoteEditor = true
                        }
                        1 -> {
                            val currentFilter = selectedAlbumFilter
                            if (currentFilter != null && !currentFilter.startsWith("__")) {
                                targetAlbumForStoryPick = currentFilter
                            } else {
                                showChooseAlbumForAddDialog = true
                            }
                        }
                        else -> {
                            targetStoryEpochDay = EpochDayUtils.localTodayEpochDay()
                            openMultiMediaPicker()
                        }
                    }
                },
                modifier = Modifier.testTag("memories_add_fab")
            ) {
                Icon(
                    if (selectedTab == 2) Icons.Default.NoteAlt else Icons.Default.AddPhotoAlternate,
                    contentDescription = if (selectedTab == 2) strings.writeNoteBtn else strings.pickMediaBtn
                )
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
                titles = listOf(strings.storyTab, strings.albumsTab, strings.notesTab),
                onSelectTab = { idx ->
                    selectedTab = idx
                    when (idx) {
                        0 -> {
                            isAlbumSelectionMode = false
                            isNoteSelectionMode = false
                        }
                        1 -> {
                            isMemSelectionMode = false
                            selectedMemIds = emptySet()
                            isNoteSelectionMode = false
                        }
                        2 -> {
                            isMemSelectionMode = false
                            selectedMemIds = emptySet()
                            isAlbumSelectionMode = false
                        }
                    }
                }
            )

            when (selectedTab) {
                0 -> {
                    // Story Timeline (Photos + Videos) with Grid | List toggle + Multi-Select
                    if (memories.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(strings.emptyMemoriesBody, style = MaterialTheme.typography.bodyLarge)
                        }
                    } else {
                        val grouped = remember(memories) {
                            memories.groupBy { it.storyDateEpochDay }
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (isMemSelectionMode) {
                                val allSelectedFav = selectedMemIds.isNotEmpty() &&
                                    memories.filter { it.id in selectedMemIds }.all { it.isFavorite }
                                MemorySelectionActionBar(
                                    strings = strings,
                                    selectedCount = selectedMemIds.size,
                                    allSelectedFavorite = allSelectedFav,
                                    showRemoveFromAlbum = false,
                                    onSelectAll = { selectedMemIds = memories.map { it.id }.toSet() },
                                    onAddToAlbum = { if (selectedMemIds.isNotEmpty()) showBatchAssignAlbumDialog = true },
                                    onToggleFavorite = {
                                        if (selectedMemIds.isNotEmpty()) {
                                            onSetMemoriesFavorite(selectedMemIds, !allSelectedFav)
                                        }
                                    },
                                    onComment = { if (selectedMemIds.isNotEmpty()) showBatchCommentDialog = true },
                                    onRemoveFromAlbum = {},
                                    onDeleteSelected = {
                                        if (selectedMemIds.isNotEmpty()) {
                                            pendingDeleteMemoryIds = selectedMemIds.toList()
                                        }
                                    },
                                    onCancel = {
                                        isMemSelectionMode = false
                                        selectedMemIds = emptySet()
                                    }
                                )
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = onDownloadAllPhotos,
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("download_all_photos_button")
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            strings.downloadAllPhotosBtn,
                                            maxLines = 2,
                                            textAlign = TextAlign.Center,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            isMemSelectionMode = true
                                            selectedMemIds = emptySet()
                                        },
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        modifier = Modifier.testTag("memories_select_mode_btn")
                                    ) {
                                        Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(strings.selectBtn, maxLines = 2, textAlign = TextAlign.Center)
                                    }
                                    GridListSegmentedToggle(
                                        isGridView = isGridView,
                                        gridLabel = strings.gridViewLabel,
                                        listLabel = strings.listViewLabel,
                                        onToggle = { isGridView = it }
                                    )
                                }
                            }

                            if (isGridView) {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(3),
                                    contentPadding = PaddingValues(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    grouped.forEach { (epochDay, dayItems) ->
                                        item(
                                            key = "grid_header_$epochDay",
                                            span = { GridItemSpan(maxLineSpan) }
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 6.dp, bottom = 2.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    EpochDayUtils.formatEpochDayUtc(epochDay),
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                TextButton(onClick = {
                                                    targetStoryEpochDay = epochDay
                                                    openMultiMediaPicker()
                                                }) {
                                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(strings.pickMediaBtn, maxLines = 2, textAlign = TextAlign.Center)
                                                }
                                            }
                                        }
                                        items(dayItems, key = { it.id }) { item ->
                                            MemoryGridThumbTile(
                                                photo = item,
                                                isSelectionMode = isMemSelectionMode,
                                                isSelected = item.id in selectedMemIds,
                                                onToggleSelect = {
                                                    selectedMemIds = if (item.id in selectedMemIds) selectedMemIds - item.id else selectedMemIds + item.id
                                                },
                                                onOpenMedia = {
                                                    val isPartner = item.addedBy.equals("PARTNER", ignoreCase = true)
                                                    if (item.localImagePath.endsWith(".mp4", ignoreCase = true)) {
                                                        playingVideoIsPartner = isPartner
                                                        playingVideoPath = item.localImagePath
                                                    } else {
                                                        zoomImageIsPartner = isPartner
                                                        zoomImagePath = item.localImagePath
                                                    }
                                                },
                                                onLongPressSelect = {
                                                    isMemSelectionMode = true
                                                    selectedMemIds = selectedMemIds + item.id
                                                }
                                            )
                                        }
                                    }
                                }
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    grouped.forEach { (epochDay, dayItems) ->
                                        item(key = "header_$epochDay") {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    EpochDayUtils.formatEpochDayUtc(epochDay),
                                                    style = MaterialTheme.typography.titleLarge,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                TextButton(onClick = {
                                                    targetStoryEpochDay = epochDay
                                                    openMultiMediaPicker()
                                                }) {
                                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(strings.pickMediaBtn, maxLines = 2, textAlign = TextAlign.Center)
                                                }
                                            }
                                        }
                                        items(dayItems, key = { it.id }) { item ->
                                            MemoryMediaCard(
                                                photo = item,
                                                isArabic = isArabic,
                                                isSelectionMode = isMemSelectionMode,
                                                isSelected = item.id in selectedMemIds,
                                                onToggleSelect = {
                                                    selectedMemIds = if (item.id in selectedMemIds) selectedMemIds - item.id else selectedMemIds + item.id
                                                },
                                                onLongPressSelect = {
                                                    isMemSelectionMode = true
                                                    selectedMemIds = selectedMemIds + item.id
                                                },
                                                onOpenMedia = {
                                                    val isPartner = item.addedBy.equals("PARTNER", ignoreCase = true)
                                                    if (item.localImagePath.endsWith(".mp4", ignoreCase = true)) {
                                                        playingVideoIsPartner = isPartner
                                                        playingVideoPath = item.localImagePath
                                                    } else {
                                                        zoomImageIsPartner = isPartner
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
                    }
                }
                1 -> {
                    // Smart Folders (Photos, Favorites, Videos, Notes) + Custom Albums (Open / Create / Add From Story / Remove / Delete)
                    val photoOnlyItems = remember(memories) {
                        memories.filter { !it.localImagePath.endsWith(".mp4", ignoreCase = true) }
                    }
                    val favoriteItems = remember(memories) { memories.filter { it.isFavorite } }
                    val videoItems = remember(memories) {
                        memories.filter { it.localImagePath.endsWith(".mp4", ignoreCase = true) }
                    }
                    val customAlbumsList = remember(albums, memories) {
                        val existingNames = albums.map { it.name.lowercase() }.toSet()
                        val defaultSmartNames = setOf("photos", "videos", "favorites", "notes", "الصور", "الفيديوهات", "المفضلة", "الملاحظات")
                        val virtualAlbums = memories
                            .map { it.albumName.trim() }
                            .distinct()
                            .filter {
                                it.isNotBlank() &&
                                    it.lowercase() !in existingNames &&
                                    it.lowercase() !in defaultSmartNames
                            }
                            .map { name ->
                                val firstPhoto = memories.firstOrNull {
                                    it.albumName.equals(name, ignoreCase = true) && !it.localImagePath.endsWith(".mp4", true)
                                }?.localImagePath
                                AlbumEntity(
                                    id = "virtual_$name",
                                    name = name,
                                    coverPath = firstPhoto,
                                    updatedAt = 0L
                                )
                            }
                        albums + virtualAlbums
                    }

                    if (selectedAlbumFilter == null) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (isAlbumSelectionMode) {
                                MultiSelectActionBar(
                                    selectedCount = selectedAlbumIds.size,
                                    selectAllText = strings.selectAllBtn,
                                    deleteSelectedText = strings.deleteSelectedBtn,
                                    cancelText = strings.clearSelectionBtn,
                                    onSelectAll = { selectedAlbumIds = customAlbumsList.map { it.id }.toSet() },
                                    onDeleteSelected = {
                                        val picked = customAlbumsList.filter { it.id in selectedAlbumIds }
                                        if (picked.isNotEmpty()) pendingDeleteAlbums = picked
                                    },
                                    onCancel = {
                                        isAlbumSelectionMode = false
                                        selectedAlbumIds = emptySet()
                                    }
                                )
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = { showCreateAlbumDialog = true },
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("create_album_button")
                                    ) {
                                        Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            strings.createAlbumBtn,
                                            maxLines = 2,
                                            textAlign = TextAlign.Center,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (customAlbumsList.isNotEmpty()) {
                                        OutlinedButton(
                                            onClick = {
                                                isAlbumSelectionMode = true
                                                selectedAlbumIds = emptySet()
                                            },
                                            shape = CircleShape,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier.testTag("albums_select_mode_btn")
                                        ) {
                                            Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(strings.selectBtn, maxLines = 1)
                                        }
                                    }
                                    GridListSegmentedToggle(
                                        isGridView = isGridView,
                                        gridLabel = strings.gridViewLabel,
                                        listLabel = strings.listViewLabel,
                                        onToggle = { isGridView = it }
                                    )
                                }
                            }

                            if (isGridView) {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(155.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    item(key = SMART_FOLDER_PHOTOS) {
                                        SmartFolderCard(
                                            title = strings.smartPhotosAlbum,
                                            count = photoOnlyItems.size,
                                            emoji = "📷",
                                            onClick = { selectedAlbumFilter = SMART_FOLDER_PHOTOS }
                                        )
                                    }
                                    item(key = SMART_FOLDER_FAVORITES) {
                                        SmartFolderCard(
                                            title = strings.smartFavoritesAlbum,
                                            count = favoriteItems.size,
                                            emoji = "❤️",
                                            onClick = { selectedAlbumFilter = SMART_FOLDER_FAVORITES }
                                        )
                                    }
                                    item(key = SMART_FOLDER_VIDEOS) {
                                        SmartFolderCard(
                                            title = strings.smartVideosAlbum,
                                            count = videoItems.size,
                                            emoji = "🎬",
                                            onClick = { selectedAlbumFilter = SMART_FOLDER_VIDEOS }
                                        )
                                    }
                                    item(key = SMART_FOLDER_NOTES) {
                                        SmartFolderCard(
                                            title = strings.smartNotesAlbum,
                                            count = notes.size,
                                            emoji = "📝",
                                            onClick = { selectedTab = 2 }
                                        )
                                    }
                                    items(customAlbumsList, key = { it.id }) { album ->
                                        val albumPhotos = memories.filter {
                                            it.albumName.ifBlank { "Photos" }.equals(album.name, ignoreCase = true)
                                        }
                                        val explicitCover = album.coverPath?.takeIf { File(it).exists() }
                                        val coverPath = explicitCover
                                            ?: albumPhotos.firstOrNull { !it.localImagePath.endsWith(".mp4", true) }?.localImagePath
                                            ?: albumPhotos.firstOrNull()?.localImagePath
                                        val coverIsVideo = coverPath?.endsWith(".mp4", ignoreCase = true) == true
                                        val isAlbumSelected = album.id in selectedAlbumIds
                                        Card(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(172.dp)
                                                .combinedClickable(
                                                    onClick = {
                                                        if (isAlbumSelectionMode) {
                                                            selectedAlbumIds = if (isAlbumSelected) selectedAlbumIds - album.id else selectedAlbumIds + album.id
                                                        } else {
                                                            selectedAlbumFilter = album.name
                                                        }
                                                    },
                                                    onLongClick = {
                                                        if (!isAlbumSelectionMode) albumMenuTarget = album
                                                    }
                                                )
                                                .testTag("album_card_${album.name}"),
                                            shape = RoundedCornerShape(20.dp),
                                            border = if (isAlbumSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                                        ) {
                                            Box(modifier = Modifier.fillMaxSize()) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(12.dp),
                                                verticalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                if (coverPath != null && File(coverPath).exists() && !coverIsVideo) {
                                                    AsyncImage(
                                                        model = File(coverPath),
                                                        contentDescription = album.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(96.dp)
                                                            .clip(RoundedCornerShape(14.dp))
                                                    )
                                                } else if (coverIsVideo) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(96.dp)
                                                            .clip(RoundedCornerShape(14.dp))
                                                            .background(Color(0xFF231B1F)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            Icons.Default.PlayCircle,
                                                            contentDescription = album.name,
                                                            tint = Color.White,
                                                            modifier = Modifier.size(38.dp)
                                                        )
                                                    }
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(96.dp)
                                                            .clip(RoundedCornerShape(14.dp))
                                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            Icons.Default.Folder,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(40.dp)
                                                        )
                                                    }
                                                }
                                                Column {
                                                    Text(
                                                        album.name,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text("${albumPhotos.size}", style = MaterialTheme.typography.bodyMedium)
                                                }
                                            }
                                            if (isAlbumSelectionMode) {
                                                Checkbox(
                                                    checked = isAlbumSelected,
                                                    onCheckedChange = {
                                                        selectedAlbumIds = if (isAlbumSelected) selectedAlbumIds - album.id else selectedAlbumIds + album.id
                                                    },
                                                    modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
                                                )
                                            }
                                            }
                                        }
                                    }
                                }
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    item(key = SMART_FOLDER_PHOTOS) {
                                        SmartFolderListRow(
                                            title = strings.smartPhotosAlbum,
                                            count = photoOnlyItems.size,
                                            emoji = "📷",
                                            onClick = { selectedAlbumFilter = SMART_FOLDER_PHOTOS }
                                        )
                                    }
                                    item(key = SMART_FOLDER_FAVORITES) {
                                        SmartFolderListRow(
                                            title = strings.smartFavoritesAlbum,
                                            count = favoriteItems.size,
                                            emoji = "❤️",
                                            onClick = { selectedAlbumFilter = SMART_FOLDER_FAVORITES }
                                        )
                                    }
                                    item(key = SMART_FOLDER_VIDEOS) {
                                        SmartFolderListRow(
                                            title = strings.smartVideosAlbum,
                                            count = videoItems.size,
                                            emoji = "🎬",
                                            onClick = { selectedAlbumFilter = SMART_FOLDER_VIDEOS }
                                        )
                                    }
                                    item(key = SMART_FOLDER_NOTES) {
                                        SmartFolderListRow(
                                            title = strings.smartNotesAlbum,
                                            count = notes.size,
                                            emoji = "📝",
                                            onClick = { selectedTab = 2 }
                                        )
                                    }
                                    items(customAlbumsList, key = { it.id }) { album ->
                                        val albumPhotos = memories.filter {
                                            it.albumName.ifBlank { "Photos" }.equals(album.name, ignoreCase = true)
                                        }
                                        val coverPath = album.coverPath?.takeIf { File(it).exists() }
                                            ?: albumPhotos.firstOrNull { !it.localImagePath.endsWith(".mp4", true) }?.localImagePath
                                        val isAlbumSelected = album.id in selectedAlbumIds
                                        Card(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .combinedClickable(
                                                    onClick = {
                                                        if (isAlbumSelectionMode) {
                                                            selectedAlbumIds = if (isAlbumSelected) selectedAlbumIds - album.id else selectedAlbumIds + album.id
                                                        } else {
                                                            selectedAlbumFilter = album.name
                                                        }
                                                    },
                                                    onLongClick = {
                                                        if (!isAlbumSelectionMode) albumMenuTarget = album
                                                    }
                                                )
                                                .testTag("album_list_row_${album.name}"),
                                            shape = RoundedCornerShape(18.dp),
                                            border = if (isAlbumSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (isAlbumSelectionMode) {
                                                    Checkbox(
                                                        checked = isAlbumSelected,
                                                        onCheckedChange = {
                                                            selectedAlbumIds = if (isAlbumSelected) selectedAlbumIds - album.id else selectedAlbumIds + album.id
                                                        }
                                                    )
                                                }
                                                if (coverPath != null && File(coverPath).exists()) {
                                                    AsyncImage(
                                                        model = File(coverPath),
                                                        contentDescription = album.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .size(64.dp)
                                                            .clip(RoundedCornerShape(12.dp))
                                                    )
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(64.dp)
                                                            .clip(RoundedCornerShape(12.dp))
                                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            Icons.Default.Folder,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(32.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(album.name, style = MaterialTheme.typography.titleMedium)
                                                    Text("${albumPhotos.size}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                                }
                                                if (!isAlbumSelectionMode) {
                                                    IconButton(onClick = { albumMenuTarget = album }) {
                                                        Icon(Icons.Default.Edit, contentDescription = strings.editAlbumTitle)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val activeCustomAlbum = customAlbumsList.firstOrNull { it.name == selectedAlbumFilter }
                        val isCustomAlbum = selectedAlbumFilter != null && !selectedAlbumFilter!!.startsWith("__")
                        val albumTitle = when (selectedAlbumFilter) {
                            SMART_FOLDER_PHOTOS -> strings.smartPhotosAlbum
                            SMART_FOLDER_FAVORITES -> strings.smartFavoritesAlbum
                            SMART_FOLDER_VIDEOS -> strings.smartVideosAlbum
                            else -> selectedAlbumFilter ?: ""
                        }
                        val albumPhotos = when (selectedAlbumFilter) {
                            SMART_FOLDER_PHOTOS -> photoOnlyItems
                            SMART_FOLDER_FAVORITES -> favoriteItems
                            SMART_FOLDER_VIDEOS -> videoItems
                            else -> memories.filter {
                                it.albumName.ifBlank { "Photos" }.equals(selectedAlbumFilter, ignoreCase = true)
                            }
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    IconButton(onClick = {
                                        isMemSelectionMode = false
                                        selectedMemIds = emptySet()
                                        selectedAlbumFilter = null
                                    }) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.closeBtn)
                                    }
                                    Text(
                                        albumTitle,
                                        style = MaterialTheme.typography.titleLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (activeCustomAlbum != null) {
                                        IconButton(onClick = { editingAlbumTarget = activeCustomAlbum }) {
                                            Icon(Icons.Default.Edit, contentDescription = strings.editAlbumTitle)
                                        }
                                    }
                                }
                                if (albumPhotos.isNotEmpty() && !isMemSelectionMode) {
                                    OutlinedButton(
                                        onClick = {
                                            isMemSelectionMode = true
                                            selectedMemIds = emptySet()
                                        },
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(strings.selectBtn, maxLines = 2, textAlign = TextAlign.Center)
                                    }
                                    Spacer(Modifier.width(6.dp))
                                }
                                GridListSegmentedToggle(
                                    isGridView = isGridView,
                                    gridLabel = strings.gridViewLabel,
                                    listLabel = strings.listViewLabel,
                                    onToggle = { isGridView = it }
                                )
                            }
                            if (isMemSelectionMode) {
                                val allSelectedFav = selectedMemIds.isNotEmpty() &&
                                    albumPhotos.filter { it.id in selectedMemIds }.all { it.isFavorite }
                                MemorySelectionActionBar(
                                    strings = strings,
                                    selectedCount = selectedMemIds.size,
                                    allSelectedFavorite = allSelectedFav,
                                    showRemoveFromAlbum = isCustomAlbum,
                                    onSelectAll = { selectedMemIds = albumPhotos.map { it.id }.toSet() },
                                    onAddToAlbum = { if (selectedMemIds.isNotEmpty()) showBatchAssignAlbumDialog = true },
                                    onToggleFavorite = {
                                        if (selectedMemIds.isNotEmpty()) {
                                            onSetMemoriesFavorite(selectedMemIds, !allSelectedFav)
                                        }
                                    },
                                    onComment = { if (selectedMemIds.isNotEmpty()) showBatchCommentDialog = true },
                                    onRemoveFromAlbum = {
                                        if (selectedMemIds.isNotEmpty()) {
                                            onRemoveMemoriesFromAlbum(selectedMemIds)
                                            isMemSelectionMode = false
                                            selectedMemIds = emptySet()
                                        }
                                    },
                                    onDeleteSelected = {
                                        if (selectedMemIds.isNotEmpty()) pendingDeleteMemoryIds = selectedMemIds.toList()
                                    },
                                    onCancel = {
                                        isMemSelectionMode = false
                                        selectedMemIds = emptySet()
                                    }
                                )
                            }
                            if (albumPhotos.isEmpty()) {
                                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                                    Text(strings.emptyMemoriesBody, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                                }
                            } else if (isGridView) {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(3),
                                    contentPadding = PaddingValues(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    items(albumPhotos, key = { it.id }) { item ->
                                        MemoryGridThumbTile(
                                            photo = item,
                                            isSelectionMode = isMemSelectionMode,
                                            isSelected = item.id in selectedMemIds,
                                            onToggleSelect = {
                                                selectedMemIds = if (item.id in selectedMemIds) selectedMemIds - item.id else selectedMemIds + item.id
                                            },
                                            onOpenMedia = {
                                                val isPartner = item.addedBy.equals("PARTNER", ignoreCase = true)
                                                if (item.localImagePath.endsWith(".mp4", ignoreCase = true)) {
                                                    playingVideoIsPartner = isPartner
                                                    playingVideoPath = item.localImagePath
                                                } else {
                                                    zoomImageIsPartner = isPartner
                                                    zoomImagePath = item.localImagePath
                                                }
                                            },
                                            onLongPressSelect = {
                                                isMemSelectionMode = true
                                                selectedMemIds = selectedMemIds + item.id
                                            }
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    items(albumPhotos, key = { it.id }) { item ->
                                        MemoryMediaCard(
                                            photo = item,
                                            isArabic = isArabic,
                                            isSelectionMode = isMemSelectionMode,
                                            isSelected = item.id in selectedMemIds,
                                            onToggleSelect = {
                                                selectedMemIds = if (item.id in selectedMemIds) selectedMemIds - item.id else selectedMemIds + item.id
                                            },
                                            onLongPressSelect = {
                                                isMemSelectionMode = true
                                                selectedMemIds = selectedMemIds + item.id
                                            },
                                            onOpenMedia = {
                                                val isPartner = item.addedBy.equals("PARTNER", ignoreCase = true)
                                                if (item.localImagePath.endsWith(".mp4", ignoreCase = true)) {
                                                    playingVideoIsPartner = isPartner
                                                    playingVideoPath = item.localImagePath
                                                } else {
                                                    zoomImageIsPartner = isPartner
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
                }
                2 -> {
                    // Shared Notes (Long-Press + Multi-Select + Delete Confirm)
                    if (notes.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(strings.emptyNotesBody, style = MaterialTheme.typography.bodyLarge)
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (isNoteSelectionMode) {
                                val editableNotes = notes.filter { it.mode == "TOGETHER" || it.authorId == "ME" }
                                MultiSelectActionBar(
                                    selectedCount = selectedNoteIds.size,
                                    selectAllText = strings.selectAllBtn,
                                    deleteSelectedText = strings.deleteSelectedBtn,
                                    cancelText = strings.clearSelectionBtn,
                                    onSelectAll = { selectedNoteIds = editableNotes.map { it.id }.toSet() },
                                    onDeleteSelected = {
                                        if (selectedNoteIds.isNotEmpty()) pendingDeleteNoteIds = selectedNoteIds.toList()
                                    },
                                    onCancel = {
                                        isNoteSelectionMode = false
                                        selectedNoteIds = emptySet()
                                    }
                                )
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            isNoteSelectionMode = true
                                            selectedNoteIds = emptySet()
                                        },
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("notes_select_mode_btn")
                                    ) {
                                        Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(strings.selectBtn, maxLines = 1)
                                    }
                                }
                            }
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                items(notes, key = { it.id }) { note ->
                                    val canEdit = note.mode == "TOGETHER" || note.authorId == "ME"
                                    val isNoteSelected = note.id in selectedNoteIds
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = {
                                                    if (isNoteSelectionMode) {
                                                        if (canEdit) {
                                                            selectedNoteIds = if (isNoteSelected) selectedNoteIds - note.id else selectedNoteIds + note.id
                                                        }
                                                    } else if (canEdit) {
                                                        editingNote = note
                                                        showNoteEditor = true
                                                    }
                                                },
                                                onLongClick = {
                                                    if (!isNoteSelectionMode) longPressedNote = note
                                                }
                                            )
                                            .testTag("note_card_${note.id}"),
                                        shape = RoundedCornerShape(20.dp),
                                        border = if (isNoteSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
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
                                                if (isNoteSelectionMode && canEdit) {
                                                    Checkbox(
                                                        checked = isNoteSelected,
                                                        onCheckedChange = {
                                                            selectedNoteIds = if (isNoteSelected) selectedNoteIds - note.id else selectedNoteIds + note.id
                                                        }
                                                    )
                                                }
                                                Text(
                                                    note.title.ifBlank { strings.notesTab },
                                                    style = MaterialTheme.typography.titleMedium,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    if (note.isFavorite) {
                                                        Icon(
                                                            Icons.Default.Favorite,
                                                            contentDescription = strings.favoritesTab,
                                                            tint = HeartGlow,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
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
                                            Text(
                                                EpochDayUtils.formatEpochDayUtc(note.displayEpochDay),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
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

    // Batch / Single Media Preview, Selection & Metadata (Date + Caption) before adding to Photos & Videos
    if (pendingBatchUris.isNotEmpty()) {
        val currentAlbumFilter = selectedAlbumFilter
        val preservedAlbum = remember(currentAlbumFilter) {
            if (currentAlbumFilter != null && !currentAlbumFilter.startsWith("__")) currentAlbumFilter else ""
        }
        var caption by remember(pendingBatchUris.size) { mutableStateOf("") }
        var showUploadDatePicker by remember { mutableStateOf(false) }
        var isPendingSelectMode by remember { mutableStateOf(false) }
        var selectedPendingIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }

        val videoFlags = remember(pendingBatchUris) { pendingBatchUris.map { isVideoUri(context, it) } }
        val allVideos = remember(videoFlags) { videoFlags.isNotEmpty() && videoFlags.all { it } }
        val allPhotos = remember(videoFlags) { videoFlags.isNotEmpty() && videoFlags.all { !it } }
        val baseTitle = when {
            allVideos -> strings.addVideosTitle
            allPhotos -> strings.addPhotosTitle
            else -> strings.addPhotosAndVideosTitle
        }
        val modalTitle = if (pendingBatchUris.size > 1) "$baseTitle (${pendingBatchUris.size})" else baseTitle

        AlertDialog(
            onDismissRequest = {
                pendingBatchUris = emptyList()
                pendingEditedPathsByIndex = emptyMap()
            },
            title = { Text(modalTitle) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isPendingSelectMode) {
                        val allSelected = pendingBatchUris.isNotEmpty() && selectedPendingIndices.size == pendingBatchUris.size
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    selectedPendingIndices = if (allSelected) emptySet()
                                    else pendingBatchUris.indices.toSet()
                                },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("pending_media_select_all_btn")
                            ) {
                                Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (allSelected) strings.clearSelectionBtn else strings.selectAllBtn,
                                    maxLines = 2,
                                    textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                enabled = selectedPendingIndices.isNotEmpty(),
                                onClick = {
                                    val remainingPairs = pendingBatchUris.mapIndexedNotNull { idx, uri ->
                                        if (idx in selectedPendingIndices) null else idx to uri
                                    }
                                    val remappedEdits = mutableMapOf<Int, String>()
                                    remainingPairs.forEachIndexed { newIdx, (oldIdx, _) ->
                                        pendingEditedPathsByIndex[oldIdx]?.let { remappedEdits[newIdx] = it }
                                    }
                                    pendingEditedPathsByIndex = remappedEdits
                                    pendingBatchUris = remainingPairs.map { it.second }
                                    selectedPendingIndices = emptySet()
                                    isPendingSelectMode = false
                                },
                                shape = CircleShape,
                                border = BorderStroke(
                                    1.dp,
                                    if (selectedPendingIndices.isNotEmpty()) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("pending_media_delete_selected_btn")
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = if (selectedPendingIndices.isNotEmpty()) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "${strings.deleteBtn} (${selectedPendingIndices.size})",
                                    color = if (selectedPendingIndices.isNotEmpty()) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        Text(
                            text = if (isArabic) {
                                if (allVideos) "اضغط مطولاً على أي فيديو لتحديده أو إزالته"
                                else "اضغط على أي صورة لتعديلها، أو اضغط مطولاً للتحديد"
                            } else {
                                if (allVideos) "Long press any video to select or remove it"
                                else "Tap a photo to edit, or long press to select items"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 96.dp, max = 210.dp)
                            .testTag("pending_media_grid")
                    ) {
                        items(pendingBatchUris.size) { idx ->
                            val uri = pendingBatchUris[idx]
                            val isVid = videoFlags.getOrElse(idx) { false }
                            val editedPath = pendingEditedPathsByIndex[idx]
                            val isSelected = idx in selectedPendingIndices
                            val model: Any = editedPath?.let { File(it) } ?: uri

                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .combinedClickable(
                                        onClick = {
                                            if (isPendingSelectMode) {
                                                selectedPendingIndices = if (isSelected) {
                                                    selectedPendingIndices - idx
                                                } else {
                                                    selectedPendingIndices + idx
                                                }
                                            } else if (!isVid) {
                                                editorPendingBatchIndex = idx
                                                editorForEditingMemoryId = null
                                                editorTargetUri = editedPath?.let { Uri.fromFile(File(it)) } ?: uri
                                            }
                                        },
                                        onLongClick = {
                                            isPendingSelectMode = true
                                            selectedPendingIndices = selectedPendingIndices + idx
                                        }
                                    )
                                    .testTag("pending_media_item_$idx")
                            ) {
                                AsyncImage(
                                    model = model,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (isVid) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.25f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.PlayCircle,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                } else if (!isPendingSelectMode) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (editedPath != null) MaterialTheme.colorScheme.primary
                                        else Color.Black.copy(alpha = 0.62f),
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(5.dp)
                                            .size(24.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (editedPath != null) Icons.Default.Check else Icons.Default.Brush,
                                                contentDescription = strings.editPhotoChoiceBtn,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                                if (isPendingSelectMode) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                        else Color.Black.copy(alpha = 0.45f),
                                        border = BorderStroke(1.5.dp, Color.White),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(5.dp)
                                            .size(22.dp)
                                    ) {
                                        if (isSelected) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { showUploadDatePicker = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upload_memory_date_button")
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("${strings.changeMemoryDateBtn}: ${EpochDayUtils.formatEpochDayUtc(targetStoryEpochDay)}")
                    }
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
                EqualWidthDialogActionRow(
                    cancelText = strings.cancelBtn,
                    confirmText = strings.saveBtn,
                    onCancel = {
                        pendingBatchUris = emptyList()
                        pendingEditedPathsByIndex = emptyMap()
                    },
                    onConfirm = {
                        onAddMemoriesBatch(
                            pendingBatchUris,
                            pendingEditedPathsByIndex,
                            preservedAlbum,
                            caption,
                            targetStoryEpochDay
                        )
                        pendingBatchUris = emptyList()
                        pendingEditedPathsByIndex = emptyMap()
                    }
                )
            }
        )
        if (showUploadDatePicker) {
            val pickerState = rememberDatePickerState(
                initialSelectedDateMillis = EpochDayUtils.epochDayToUtcMillis(targetStoryEpochDay)
            )
            DatePickerDialog(
                onDismissRequest = { showUploadDatePicker = false },
                confirmButton = {
                    CircularConfirmButton(
                        text = strings.saveBtn,
                        onClick = {
                            pickerState.selectedDateMillis?.let {
                                targetStoryEpochDay = EpochDayUtils.datePickerMillisToEpochDay(it)
                            }
                            showUploadDatePicker = false
                        }
                    )
                },
                dismissButton = {
                    CircularCancelButton(
                        text = strings.cancelBtn,
                        onClick = { showUploadDatePicker = false }
                    )
                }
            ) { DatePicker(state = pickerState) }
        }
    }

    editorTargetUri?.let { editUri ->
        PhotoEditorDialog(
            imageUri = editUri,
            isArabic = isArabic,
            saveText = strings.saveBtn,
            cancelText = strings.cancelBtn,
            onSavedEditedPath = { editedPath ->
                val batchIdx = editorPendingBatchIndex
                val editMemId = editorForEditingMemoryId
                when {
                    batchIdx != null -> {
                        pendingEditedPathsByIndex = pendingEditedPathsByIndex + (batchIdx to editedPath)
                    }
                    editMemId != null -> {
                        editingMemoryNewPath = editedPath
                    }
                }
            },
            onDismiss = {
                editorTargetUri = null
                editorPendingBatchIndex = null
                editorForEditingMemoryId = null
            }
        )
    }

    // Edit Uploaded Photo & Memo Dialog
    editingMemory?.let { mem ->
        var caption by remember(mem.id) { mutableStateOf(mem.caption) }
        var epochDay by remember(mem.id) { mutableLongStateOf(mem.storyDateEpochDay) }
        var showDateDialog by remember { mutableStateOf(false) }
        val isPhotoMem = !mem.localImagePath.endsWith(".mp4", ignoreCase = true) &&
            !mem.localImagePath.endsWith(".mov", ignoreCase = true) &&
            !mem.localImagePath.endsWith(".webm", ignoreCase = true)
        val previewPath = editingMemoryNewPath ?: mem.localImagePath

        AlertDialog(
            onDismissRequest = {
                editingMemory = null
                editingMemoryNewPath = null
            },
            title = { Text(strings.editMemoryTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isPhotoMem && previewPath.isNotBlank()) {
                        AsyncImage(
                            model = File(previewPath),
                            contentDescription = mem.caption.ifBlank { strings.editMemoryTitle },
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(136.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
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
                        Text("${strings.changeMemoryDateBtn}: ${EpochDayUtils.formatEpochDayUtc(epochDay)}")
                    }
                    if (isPhotoMem) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val editPhotoBtn: @Composable (Modifier) -> Unit = { mod ->
                                OutlinedButton(
                                    onClick = {
                                        val srcFile = File(previewPath)
                                        if (srcFile.exists()) {
                                            editorForEditingMemoryId = mem.id
                                            editorPendingBatchIndex = null
                                            editorTargetUri = Uri.fromFile(srcFile)
                                        }
                                    },
                                    shape = CircleShape,
                                    border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = mod
                                        .defaultMinSize(minHeight = 44.dp)
                                        .testTag("edit_memory_photo_btn")
                                ) {
                                    Icon(Icons.Default.Brush, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = strings.editPhotoChoiceBtn,
                                        maxLines = 2,
                                        textAlign = TextAlign.Center,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            val deleteBtn: @Composable (Modifier) -> Unit = { mod ->
                                OutlinedButton(
                                    onClick = {
                                        pendingDeleteMemoryIds = listOf(mem.id)
                                        editingMemory = null
                                        editingMemoryNewPath = null
                                    },
                                    shape = CircleShape,
                                    border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.78f)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = mod
                                        .defaultMinSize(minHeight = 44.dp)
                                        .testTag("edit_memory_delete_btn")
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = strings.deleteBtn,
                                        color = MaterialTheme.colorScheme.error,
                                        maxLines = 2,
                                        textAlign = TextAlign.Center,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (isArabic) {
                                // In RTL, index 0 is rendered on the Right, index 1 on the Left
                                editPhotoBtn(Modifier.weight(1f))
                                deleteBtn(Modifier.weight(1f))
                            } else {
                                // In LTR, index 0 is on the Left, index 1 on the Right
                                deleteBtn(Modifier.weight(1f))
                                editPhotoBtn(Modifier.weight(1f))
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                pendingDeleteMemoryIds = listOf(mem.id)
                                editingMemory = null
                                editingMemoryNewPath = null
                            },
                            shape = CircleShape,
                            border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.78f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 44.dp)
                                .testTag("edit_memory_delete_btn")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.deleteBtn, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.saveBtn,
                    onClick = {
                        onUpdateMemoryMeta(mem.id, caption, mem.albumName, epochDay, editingMemoryNewPath)
                        editingMemory = null
                        editingMemoryNewPath = null
                    }
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = {
                        editingMemory = null
                        editingMemoryNewPath = null
                    }
                )
            }
        )

        if (showDateDialog) {
            val pickerState = rememberDatePickerState(initialSelectedDateMillis = EpochDayUtils.epochDayToUtcMillis(epochDay))
            DatePickerDialog(
                onDismissRequest = { showDateDialog = false },
                confirmButton = {
                    CircularConfirmButton(
                        text = strings.saveBtn,
                        onClick = {
                            pickerState.selectedDateMillis?.let { epochDay = EpochDayUtils.datePickerMillisToEpochDay(it) }
                            showDateDialog = false
                        }
                    )
                },
                dismissButton = {
                    CircularCancelButton(
                        text = strings.cancelBtn,
                        onClick = { showDateDialog = false }
                    )
                }
            ) { DatePicker(state = pickerState) }
        }
    }

    // Long-press Note Action Menu (Edit / Favorite / Delete)
    longPressedNote?.let { note ->
        val canEdit = note.mode == "TOGETHER" || note.authorId == "ME"
        AlertDialog(
            onDismissRequest = { longPressedNote = null },
            title = { Text(note.title.ifBlank { strings.notesTab }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (canEdit) {
                        TextButton(
                            onClick = {
                                editingNote = note
                                longPressedNote = null
                                showNoteEditor = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("note_action_edit")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.editNoteAction, modifier = Modifier.weight(1f))
                        }
                    }
                    TextButton(
                        onClick = {
                            onToggleNoteFavorite(note)
                            longPressedNote = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("note_action_favorite")
                    ) {
                        Icon(
                            if (note.isFavorite) Icons.Default.FavoriteBorder else Icons.Default.Favorite,
                            contentDescription = null,
                            tint = if (note.isFavorite) MaterialTheme.colorScheme.onSurfaceVariant else HeartGlow
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (note.isFavorite) strings.removeFromFavoritesAction else strings.addToFavoritesAction,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (canEdit) {
                        TextButton(
                            onClick = {
                                pendingDeleteNoteIds = listOf(note.id)
                                longPressedNote = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("note_action_delete")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.deleteBtn, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {
                CircularCancelButton(
                    text = strings.closeBtn,
                    onClick = { longPressedNote = null }
                )
            }
        )
    }

    // Long-press Album Action Menu (Edit / Delete)
    albumMenuTarget?.let { targetAlbum ->
        AlertDialog(
            onDismissRequest = { albumMenuTarget = null },
            title = { Text(targetAlbum.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            editingAlbumTarget = targetAlbum
                            albumMenuTarget = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("album_action_edit")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.editAlbumTitle, modifier = Modifier.weight(1f))
                    }
                    TextButton(
                        onClick = {
                            pendingDeleteAlbums = listOf(targetAlbum)
                            albumMenuTarget = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("album_action_delete")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.deleteAlbumAction, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                CircularCancelButton(
                    text = strings.closeBtn,
                    onClick = { albumMenuTarget = null }
                )
            }
        )
    }

    if (showCreateAlbumDialog) {
        CreateAlbumDialog(
            strings = strings,
            memories = memories,
            onCreate = { name, coverUri, selectedIds ->
                onCreateAlbum(name, coverUri, selectedIds)
                showCreateAlbumDialog = false
            },
            onDismiss = { showCreateAlbumDialog = false }
        )
    }

    editingAlbumTarget?.let { album ->
        EditAlbumDialog(
            album = album,
            strings = strings,
            memories = memories,
            onSave = { newName, newCoverUri, addIds, addNewUris, removeIds ->
                val resolvedAlbum = if (album.id.startsWith("virtual_")) {
                    album.copy(id = UUID.randomUUID().toString())
                } else {
                    album
                }
                onUpdateAlbum(resolvedAlbum, newName, newCoverUri, addIds, addNewUris, removeIds)
                if (selectedAlbumFilter == album.name) {
                    selectedAlbumFilter = newName.trim().ifBlank { album.name }
                }
                editingAlbumTarget = null
            },
            onDismiss = { editingAlbumTarget = null }
        )
    }

    // Shared Note Composer / Editor
    if (showNoteEditor) {
        val existing = editingNote
        var title by remember(existing) { mutableStateOf(existing?.title ?: "") }
        var content by remember(existing) { mutableStateOf(existing?.content ?: "") }
        var mode by remember(existing) { mutableStateOf(existing?.mode ?: "TOGETHER") }
        var displayEpoch by remember(existing) {
            mutableLongStateOf(existing?.displayEpochDay ?: EpochDayUtils.localTodayEpochDay())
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isTogether = mode == "TOGETHER"
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isTogether) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.5.dp,
                                if (isTogether) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(role = Role.RadioButton) { mode = "TOGETHER" }
                                .testTag("note_mode_together_chip")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = strings.writeTogetherMode,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isTogether) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isTogether) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        val isAlone = mode == "ALONE"
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isAlone) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.5.dp,
                                if (isAlone) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(role = Role.RadioButton) { mode = "ALONE" }
                                .testTag("note_mode_alone_chip")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = strings.writeAloneMode,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isAlone) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isAlone) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { showClockPicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("${strings.changeMemoryDateBtn}: ${EpochDayUtils.formatEpochDayUtc(displayEpoch)}")
                    }
                }
            },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.publishNoteBtn,
                    enabled = title.isNotBlank() || content.isNotBlank(),
                    onClick = {
                        onSaveNote(existing?.id, title, content, mode, displayEpoch, false)
                        showNoteEditor = false
                    }
                )
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CircularCancelButton(
                        text = strings.cancelBtn,
                        onClick = { showNoteEditor = false }
                    )
                    OutlinedButton(
                        enabled = title.isNotBlank() || content.isNotBlank(),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .defaultMinSize(minWidth = 96.dp, minHeight = 44.dp),
                        onClick = {
                            onSaveNote(existing?.id, title, content, mode, displayEpoch, true)
                            showNoteEditor = false
                        }
                    ) { Text(strings.saveDraftBtn, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis) }
                }
            }
        )

        if (showClockPicker) {
            val state = rememberDatePickerState(initialSelectedDateMillis = EpochDayUtils.epochDayToUtcMillis(displayEpoch))
            DatePickerDialog(
                onDismissRequest = { showClockPicker = false },
                confirmButton = {
                    CircularConfirmButton(
                        text = strings.saveBtn,
                        onClick = {
                            state.selectedDateMillis?.let { displayEpoch = EpochDayUtils.datePickerMillisToEpochDay(it) }
                            showClockPicker = false
                        }
                    )
                },
                dismissButton = {
                    CircularCancelButton(
                        text = strings.cancelBtn,
                        onClick = { showClockPicker = false }
                    )
                }
            ) { DatePicker(state = state) }
        }
    }

    zoomImagePath?.let { path ->
        val f = File(path)
        if (f.exists()) {
            val resolvedOwner = if (zoomImageIsPartner) {
                partnerDisplayName.ifBlank { if (isArabic) "شريكي" else "Partner" }
            } else {
                myDisplayName.ifBlank { if (isArabic) "أنا" else "Me" }
            }
            ZoomableImageDialog(
                imageModel = f,
                contentDescription = strings.storyTab,
                ownerName = resolvedOwner,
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
        val f = File(path)
        if (f.exists()) {
            val resolvedOwner = if (playingVideoIsPartner) {
                partnerDisplayName.ifBlank { if (isArabic) "شريكي" else "Partner" }
            } else {
                myDisplayName.ifBlank { if (isArabic) "أنا" else "Me" }
            }
            VideoPlayerDialog(
                videoModel = f,
                ownerName = resolvedOwner,
                closeText = strings.closeBtn,
                onDismiss = { playingVideoPath = null }
            )
        }
    }

    if (showChooseAlbumForAddDialog || showBatchAssignAlbumDialog) {
        val assignMode = showBatchAssignAlbumDialog
        val customAlbumNames = remember(albums, memories) {
            val defaultSmartNames = setOf("photos", "videos", "favorites", "notes", "الصور", "الفيديوهات", "المفضلة", "الملاحظات")
            (albums.map { it.name } + memories.map { it.albumName.trim() }.filter {
                it.isNotBlank() && it.lowercase() !in defaultSmartNames
            }).distinctBy { it.lowercase() }
        }
        AlertDialog(
            onDismissRequest = {
                showChooseAlbumForAddDialog = false
                showBatchAssignAlbumDialog = false
            },
            title = { Text(strings.chooseAlbumTitle) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    if (customAlbumNames.isEmpty()) {
                        Text(
                            text = if (isArabic) "مفيش ألبومات مخصصة لسه — أنشئ ألبوم جديد الأول." else "No custom albums yet — create one first.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        customAlbumNames.forEach { albumName ->
                            OutlinedButton(
                                onClick = {
                                    if (assignMode) {
                                        onAssignMemoriesToAlbum(selectedMemIds, albumName)
                                        showBatchAssignAlbumDialog = false
                                        isMemSelectionMode = false
                                        selectedMemIds = emptySet()
                                    } else {
                                        showChooseAlbumForAddDialog = false
                                        targetAlbumForStoryPick = albumName
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(albumName, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Button(
                        onClick = {
                            showChooseAlbumForAddDialog = false
                            showBatchAssignAlbumDialog = false
                            showCreateAlbumDialog = true
                        },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.createAlbumBtn, maxLines = 2, textAlign = TextAlign.Center)
                    }
                }
            },
            confirmButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = {
                        showChooseAlbumForAddDialog = false
                        showBatchAssignAlbumDialog = false
                    }
                )
            }
        )
    }

    targetAlbumForStoryPick?.let { chosenAlbum ->
        PickFromStoryToAlbumDialog(
            albumName = chosenAlbum,
            strings = strings,
            isArabic = isArabic,
            memories = memories,
            onConfirm = { pickedIds ->
                if (pickedIds.isNotEmpty()) {
                    onAssignMemoriesToAlbum(pickedIds, chosenAlbum)
                }
                targetAlbumForStoryPick = null
                selectedAlbumFilter = chosenAlbum
            },
            onDismiss = { targetAlbumForStoryPick = null }
        )
    }

    if (showBatchCommentDialog) {
        val prefill = if (selectedMemIds.size == 1) {
            memories.firstOrNull { it.id == selectedMemIds.first() }?.caption.orEmpty()
        } else ""
        var commentText by remember(selectedMemIds) { mutableStateOf(prefill) }
        AlertDialog(
            onDismissRequest = { showBatchCommentDialog = false },
            title = { Text(strings.commentMemoryBtn) },
            text = {
                OutlinedTextField(
                    value = commentText,
                    onValueChange = { commentText = it },
                    label = { Text(strings.photoCaptionHint) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                EqualWidthDialogActionRow(
                    cancelText = strings.cancelBtn,
                    confirmText = strings.saveBtn,
                    onCancel = { showBatchCommentDialog = false },
                    onConfirm = {
                        onUpdateMemoriesCaption(selectedMemIds, commentText)
                        showBatchCommentDialog = false
                        isMemSelectionMode = false
                        selectedMemIds = emptySet()
                    }
                )
            }
        )
    }

    if (pendingDeleteMemoryIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingDeleteMemoryIds = emptyList() },
            title = { Text(strings.deleteConfirmTitle) },
            text = {
                Text(
                    if (pendingDeleteMemoryIds.size == 1) strings.deleteMemoryConfirmBody
                    else "${strings.deleteSelectedMemoriesConfirmBody} (${pendingDeleteMemoryIds.size})"
                )
            },
            confirmButton = {
                EqualWidthDialogActionRow(
                    cancelText = strings.cancelBtn,
                    confirmText = strings.deleteBtn,
                    confirmColors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onCancel = { pendingDeleteMemoryIds = emptyList() },
                    onConfirm = {
                        onDeleteMemories(pendingDeleteMemoryIds)
                        pendingDeleteMemoryIds = emptyList()
                        isMemSelectionMode = false
                        selectedMemIds = emptySet()
                    },
                    confirmTag = "confirm_delete_memories_btn"
                )
            }
        )
    }

    if (pendingDeleteNoteIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingDeleteNoteIds = emptyList() },
            title = { Text(strings.deleteConfirmTitle) },
            text = {
                Text(
                    if (pendingDeleteNoteIds.size == 1) strings.deleteNoteConfirmBody
                    else "${strings.deleteSelectedNotesConfirmBody} (${pendingDeleteNoteIds.size})"
                )
            },
            confirmButton = {
                EqualWidthDialogActionRow(
                    cancelText = strings.cancelBtn,
                    confirmText = strings.deleteBtn,
                    confirmColors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onCancel = { pendingDeleteNoteIds = emptyList() },
                    onConfirm = {
                        onDeleteNotes(pendingDeleteNoteIds)
                        pendingDeleteNoteIds = emptyList()
                        isNoteSelectionMode = false
                        selectedNoteIds = emptySet()
                    },
                    confirmTag = "confirm_delete_notes_btn"
                )
            }
        )
    }

    if (pendingDeleteAlbums.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingDeleteAlbums = emptyList() },
            title = { Text(strings.deleteConfirmTitle) },
            text = {
                Text(
                    if (pendingDeleteAlbums.size == 1) strings.deleteAlbumConfirmBody
                    else "${strings.deleteSelectedAlbumsConfirmBody} (${pendingDeleteAlbums.size})"
                )
            },
            confirmButton = {
                EqualWidthDialogActionRow(
                    cancelText = strings.cancelBtn,
                    confirmText = strings.deleteBtn,
                    confirmColors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onCancel = { pendingDeleteAlbums = emptyList() },
                    onConfirm = {
                        val names = pendingDeleteAlbums.map { it.name }.toSet()
                        onDeleteAlbums(pendingDeleteAlbums)
                        if (selectedAlbumFilter in names) selectedAlbumFilter = null
                        pendingDeleteAlbums = emptyList()
                        isAlbumSelectionMode = false
                        selectedAlbumIds = emptySet()
                    },
                    confirmTag = "confirm_delete_albums_btn"
                )
            }
        )
    }
}

@Composable
private fun MemorySelectionActionBar(
    strings: AppStrings,
    selectedCount: Int,
    allSelectedFavorite: Boolean,
    showRemoveFromAlbum: Boolean,
    onSelectAll: () -> Unit,
    onAddToAlbum: () -> Unit,
    onToggleFavorite: () -> Unit,
    onComment: () -> Unit,
    onRemoveFromAlbum: () -> Unit,
    onDeleteSelected: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape,
                    modifier = Modifier.defaultMinSize(minWidth = 36.dp, minHeight = 36.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "$selectedCount",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1
                        )
                    }
                }
                SelectionBarActionButton(
                    label = strings.selectAllBtn,
                    icon = Icons.Default.SelectAll,
                    onClick = onSelectAll,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("multiselect_select_all_btn")
                )
                SelectionBarActionButton(
                    label = strings.clearSelectionBtn,
                    icon = Icons.Default.Close,
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("multiselect_cancel_btn")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SelectionBarActionButton(
                    label = strings.addToAlbumBtn,
                    icon = Icons.Default.CreateNewFolder,
                    enabled = selectedCount > 0,
                    onClick = onAddToAlbum,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("multiselect_add_to_album_btn")
                )
                SelectionBarActionButton(
                    label = if (allSelectedFavorite) strings.removeFromFavoritesAction else strings.addToFavoritesAction,
                    icon = if (allSelectedFavorite) Icons.Default.FavoriteBorder else Icons.Default.Favorite,
                    iconTint = if (allSelectedFavorite) MaterialTheme.colorScheme.onSurfaceVariant else HeartGlow,
                    enabled = selectedCount > 0,
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("multiselect_favorite_btn")
                )
            }

            if (showRemoveFromAlbum) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SelectionBarActionButton(
                        label = strings.commentMemoryBtn,
                        icon = Icons.Default.ChatBubbleOutline,
                        enabled = selectedCount > 0,
                        onClick = onComment,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("multiselect_comment_btn")
                    )
                    SelectionBarActionButton(
                        label = strings.removeFromAlbumSelectedBtn,
                        icon = Icons.Default.Close,
                        enabled = selectedCount > 0,
                        onClick = onRemoveFromAlbum,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("multiselect_remove_from_album_btn")
                    )
                }
                SelectionBarActionButton(
                    label = strings.deleteSelectedBtn,
                    icon = Icons.Default.Delete,
                    isDestructive = true,
                    enabled = selectedCount > 0,
                    onClick = onDeleteSelected,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("multiselect_delete_selected_btn")
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SelectionBarActionButton(
                        label = strings.commentMemoryBtn,
                        icon = Icons.Default.ChatBubbleOutline,
                        enabled = selectedCount > 0,
                        onClick = onComment,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("multiselect_comment_btn")
                    )
                    SelectionBarActionButton(
                        label = strings.deleteSelectedBtn,
                        icon = Icons.Default.Delete,
                        isDestructive = true,
                        enabled = selectedCount > 0,
                        onClick = onDeleteSelected,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("multiselect_delete_selected_btn")
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiSelectActionBar(
    selectedCount: Int,
    selectAllText: String,
    deleteSelectedText: String,
    cancelText: String,
    onSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape,
                    modifier = Modifier.defaultMinSize(minWidth = 36.dp, minHeight = 36.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "$selectedCount",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1
                        )
                    }
                }
                SelectionBarActionButton(
                    label = selectAllText,
                    icon = Icons.Default.SelectAll,
                    onClick = onSelectAll,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("multiselect_select_all_btn")
                )
                SelectionBarActionButton(
                    label = cancelText,
                    icon = Icons.Default.Close,
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("multiselect_cancel_btn")
                )
            }
            SelectionBarActionButton(
                label = deleteSelectedText,
                icon = Icons.Default.Delete,
                isDestructive = true,
                enabled = selectedCount > 0,
                onClick = onDeleteSelected,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("multiselect_delete_selected_btn")
            )
        }
    }
}

@Composable
private fun SelectionBarActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isDestructive: Boolean = false,
    iconTint: Color? = null
) {
    val contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
    if (isDestructive) {
        Button(
            enabled = enabled,
            onClick = onClick,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError
            ),
            contentPadding = contentPadding,
            modifier = modifier.heightIn(min = 48.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    } else {
        OutlinedButton(
            enabled = enabled,
            onClick = onClick,
            shape = CircleShape,
            border = BorderStroke(
                1.dp,
                if (enabled) MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)
            ),
            contentPadding = contentPadding,
            modifier = modifier.heightIn(min = 48.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) (iconTint ?: MaterialTheme.colorScheme.primary)
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun GridListSegmentedToggle(
    isGridView: Boolean,
    gridLabel: String,
    listLabel: String,
    onToggle: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.testTag("memories_view_mode_toggle")
    ) {
        Row(modifier = Modifier.padding(3.dp)) {
            listOf(true to gridLabel, false to listLabel).forEach { (grid, label) ->
                val selected = isGridView == grid
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .clickable { onToggle(grid) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (grid) Icons.Default.GridView else Icons.AutoMirrored.Filled.ViewList,
                            contentDescription = label,
                            tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = label,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MemoryGridThumbTile(
    photo: MemoryPhotoEntity,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onOpenMedia: () -> Unit,
    onLongPressSelect: () -> Unit
) {
    val isVideo = photo.localImagePath.endsWith(".mp4", ignoreCase = true)
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(
                if (isSelected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp))
                else Modifier
            )
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) onToggleSelect() else onOpenMedia()
                },
                onLongClick = {
                    if (isSelectionMode) onToggleSelect() else onLongPressSelect()
                }
            )
    ) {
        if (isVideo) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF231B1F)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.PlayCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
            }
        } else if (File(photo.localImagePath).exists()) {
            AsyncImage(
                model = File(photo.localImagePath),
                contentDescription = photo.caption,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (isSelectionMode) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleSelect() },
                modifier = Modifier.align(Alignment.TopStart)
            )
        }
        if (photo.isFavorite) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Favorite, contentDescription = null, tint = HeartGlow, modifier = Modifier.size(13.dp))
            }
        }
    }
}

@Composable
private fun PickFromStoryToAlbumDialog(
    albumName: String,
    strings: AppStrings,
    isArabic: Boolean,
    memories: List<MemoryPhotoEntity>,
    onConfirm: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val alreadyInAlbumIds = remember(albumName, memories) {
        memories.filter { it.albumName.equals(albumName, ignoreCase = true) }.map { it.id }.toSet()
    }
    val availableMemories = remember(memories, alreadyInAlbumIds) {
        memories.filter { it.id !in alreadyInAlbumIds }
    }
    var selectedIds by remember(albumName) { mutableStateOf<Set<String>>(emptySet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.addFromPhotosBtn} → $albumName", maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (availableMemories.isEmpty()) {
                    Text(
                        text = if (isArabic) "كل الصور والفيديوهات مضافة للألبوم ده بالفعل أو لا توجد وسائط بعد."
                        else "All photos and videos are already in this album, or none added yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${selectedIds.size} / ${availableMemories.size}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(
                            onClick = {
                                selectedIds = if (selectedIds.size == availableMemories.size) emptySet()
                                else availableMemories.map { it.id }.toSet()
                            }
                        ) {
                            Text(
                                if (selectedIds.size == availableMemories.size) strings.clearSelectionBtn
                                else strings.selectAllBtn,
                                maxLines = 2,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        availableMemories.forEach { mem ->
                            val checked = mem.id in selectedIds
                            val isVid = mem.localImagePath.endsWith(".mp4", ignoreCase = true)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedIds = if (checked) selectedIds - mem.id else selectedIds + mem.id
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        selectedIds = if (checked) selectedIds - mem.id else selectedIds + mem.id
                                    }
                                )
                                if (isVid) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF231B1F)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.PlayCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                                    }
                                } else if (File(mem.localImagePath).exists()) {
                                    AsyncImage(
                                        model = File(mem.localImagePath),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp))
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mem.caption.ifBlank {
                                            if (isVid) strings.smartVideosAlbum else strings.smartPhotosAlbum
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = EpochDayUtils.formatEpochDayUtc(mem.storyDateEpochDay),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            EqualWidthDialogActionRow(
                cancelText = strings.cancelBtn,
                confirmText = strings.addToAlbumBtn,
                confirmEnabled = selectedIds.isNotEmpty(),
                onCancel = onDismiss,
                onConfirm = { onConfirm(selectedIds.toList()) }
            )
        }
    )
}

@Composable
private fun CreateAlbumDialog(
    strings: AppStrings,
    memories: List<MemoryPhotoEntity>,
    onCreate: (name: String, coverUri: Uri?, selectedMemoryIds: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var coverUri by remember { mutableStateOf<Uri?>(null) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showCoverMemoryPicker by remember { mutableStateOf(false) }

    val photoMemories = remember(memories) {
        memories.filter { !it.localImagePath.endsWith(".mp4", ignoreCase = true) && File(it.localImagePath).exists() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.createAlbumBtn) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.albumNameHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    enabled = photoMemories.isNotEmpty(),
                    onClick = { showCoverMemoryPicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_album_cover_from_memories_btn")
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (coverUri != null) "${strings.albumCoverLabel} ✓" else strings.albumCoverLabel)
                }
                if (memories.isNotEmpty()) {
                    Text(strings.addPhotosToAlbumBtn, style = MaterialTheme.typography.labelLarge)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        memories.forEach { mem ->
                            val checked = mem.id in selectedIds
                            val isVid = mem.localImagePath.endsWith(".mp4", ignoreCase = true)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedIds = if (checked) selectedIds - mem.id else selectedIds + mem.id
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                Checkbox(checked = checked, onCheckedChange = {
                                    selectedIds = if (checked) selectedIds - mem.id else selectedIds + mem.id
                                })
                                if (isVid) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF231B1F)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.PlayCircle,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                } else if (File(mem.localImagePath).exists()) {
                                    AsyncImage(
                                        model = File(mem.localImagePath),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(
                                    text = mem.caption.ifBlank { if (isVid) "🎬 ${strings.smartVideosAlbum}" else mem.albumName },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            CircularConfirmButton(
                text = strings.saveBtn,
                enabled = name.isNotBlank(),
                onClick = { onCreate(name.trim(), coverUri, selectedIds.toList()) }
            )
        },
        dismissButton = {
            CircularCancelButton(
                text = strings.cancelBtn,
                onClick = onDismiss
            )
        }
    )

    if (showCoverMemoryPicker) {
        SelectCoverFromMemoriesDialog(
            title = strings.albumCoverLabel,
            cancelText = strings.cancelBtn,
            photoMemories = photoMemories,
            onPickedUri = { uri ->
                coverUri = uri
                showCoverMemoryPicker = false
            },
            onDismiss = { showCoverMemoryPicker = false }
        )
    }
}

@Composable
private fun EditAlbumDialog(
    album: AlbumEntity,
    strings: AppStrings,
    memories: List<MemoryPhotoEntity>,
    onSave: (newName: String, newCoverUri: Uri?, addMemoryIds: List<String>, addNewPhotoUris: List<Uri>, removeMemoryIds: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(album) { mutableStateOf(album.name) }
    var newCoverUri by remember(album) { mutableStateOf<Uri?>(null) }
    var showCoverMemoryPicker by remember { mutableStateOf(false) }
    val initialInAlbumIds = remember(album, memories) {
        memories.filter { it.albumName.ifBlank { "Photos" }.equals(album.name, ignoreCase = true) }.map { it.id }.toSet()
    }
    var selectedExistingIds by remember(album) { mutableStateOf(initialInAlbumIds) }
    val photoMemories = remember(memories) {
        memories.filter { !it.localImagePath.endsWith(".mp4", ignoreCase = true) && File(it.localImagePath).exists() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.editAlbumTitle) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.albumNameHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    enabled = photoMemories.isNotEmpty(),
                    onClick = { showCoverMemoryPicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_album_cover_from_memories_btn")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (newCoverUri != null) "${strings.albumCoverLabel} ✓" else strings.albumCoverLabel)
                }
                if (memories.isNotEmpty()) {
                    Text(strings.addPhotosToAlbumBtn, style = MaterialTheme.typography.labelLarge)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        memories.forEach { mem ->
                            val isChecked = mem.id in selectedExistingIds
                            val isVid = mem.localImagePath.endsWith(".mp4", ignoreCase = true)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedExistingIds = if (isChecked) selectedExistingIds - mem.id else selectedExistingIds + mem.id
                                    }
                                    .padding(vertical = 3.dp)
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = {
                                        selectedExistingIds = if (isChecked) selectedExistingIds - mem.id else selectedExistingIds + mem.id
                                    }
                                )
                                if (isVid) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF231B1F)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.PlayCircle,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                } else if (File(mem.localImagePath).exists()) {
                                    AsyncImage(
                                        model = File(mem.localImagePath),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(
                                    text = mem.caption.ifBlank { if (isVid) "🎬 ${strings.smartVideosAlbum}" else mem.albumName },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (mem.id in initialInAlbumIds && !isChecked) {
                                    Icon(Icons.Default.Close, contentDescription = strings.removeFromAlbumBtn, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                } else if (isChecked) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            CircularConfirmButton(
                text = strings.saveBtn,
                enabled = name.isNotBlank(),
                onClick = {
                    val addIds = (selectedExistingIds - initialInAlbumIds).toList()
                    val removeIds = (initialInAlbumIds - selectedExistingIds).toList()
                    onSave(name.trim(), newCoverUri, addIds, emptyList(), removeIds)
                }
            )
        },
        dismissButton = {
            CircularCancelButton(
                text = strings.cancelBtn,
                onClick = onDismiss
            )
        }
    )

    if (showCoverMemoryPicker) {
        SelectCoverFromMemoriesDialog(
            title = strings.albumCoverLabel,
            cancelText = strings.cancelBtn,
            photoMemories = photoMemories,
            onPickedUri = { uri ->
                newCoverUri = uri
                showCoverMemoryPicker = false
            },
            onDismiss = { showCoverMemoryPicker = false }
        )
    }
}

@Composable
private fun SelectCoverFromMemoriesDialog(
    title: String,
    cancelText: String,
    photoMemories: List<MemoryPhotoEntity>,
    onPickedUri: (Uri) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
            ) {
                items(photoMemories, key = { it.id }) { mem ->
                    AsyncImage(
                        model = File(mem.localImagePath),
                        contentDescription = mem.caption,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onPickedUri(Uri.fromFile(File(mem.localImagePath)))
                            }
                    )
                }
            }
        },
        confirmButton = {
            CircularCancelButton(
                text = cancelText,
                onClick = onDismiss
            )
        }
    )
}

@Composable
private fun SmartFolderListRow(
    title: String,
    count: Int,
    emoji: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(emoji, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("$count", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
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
            .height(172.dp)
            .clickable(onClick = onClick)
            .testTag("smart_folder_card_$title"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center
            ) {
                Text(emoji, style = MaterialTheme.typography.displaySmall)
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text("$count", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MemoryMediaCard(
    photo: MemoryPhotoEntity,
    isArabic: Boolean,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onLongPressSelect: () -> Unit = {},
    onOpenMedia: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEditMeta: () -> Unit
) {
    val isVideo = photo.localImagePath.endsWith(".mp4", ignoreCase = true)
    val file = File(photo.localImagePath)
    val displayTitle = photo.caption.ifBlank {
        photo.albumName.ifBlank { if (isArabic) "ذكرى" else "Memory" }
    }
    val dateLabel = EpochDayUtils.formatDateTime12h(photo.createdAt, isArabic)
    val metaSubtitle = if (photo.caption.isNotBlank() && photo.albumName.isNotBlank()) {
        "${photo.albumName} • $dateLabel"
    } else {
        dateLabel
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("memory_list_row_${photo.id}")
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) onToggleSelect() else onOpenMedia()
                },
                onLongClick = {
                    if (isSelectionMode) onToggleSelect() else onLongPressSelect()
                }
            ),
        shape = RoundedCornerShape(16.dp),
        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // In Arabic RTL the first child appears on the RIGHT like a file manager list row.
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (file.exists()) {
                    if (isVideo) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF231B1F)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.PlayCircle,
                                contentDescription = if (isArabic) "تشغيل الفيديو" else "Play video",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    } else {
                        AsyncImage(
                            model = file,
                            contentDescription = displayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    Icon(
                        imageVector = if (isVideo) Icons.Default.PlayCircle else Icons.Default.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metaSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (photo.updatedAt > photo.createdAt + 2_000L && photo.albumName.isNotBlank() && photo.albumName !in listOf("Photos", "Videos")) {
                    Text(
                        text = "${if (isArabic) "أضيف للألبوم:" else "Added to album:"} ${EpochDayUtils.formatDateTime12h(photo.updatedAt, isArabic)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (isSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelect() }
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.testTag("memory_list_fav_${photo.id}")
                    ) {
                        Icon(
                            if (photo.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = if (isArabic) "مفضلة" else "Favorite",
                            tint = if (photo.isFavorite) HeartGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onEditMeta,
                        modifier = Modifier.testTag("memory_list_edit_${photo.id}")
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = if (isArabic) "تعديل" else "Edit",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
