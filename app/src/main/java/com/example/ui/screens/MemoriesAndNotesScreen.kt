package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Brush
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
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import com.example.ui.components.PhotoEditorDialog
import com.example.ui.components.ZoomableImageDialog
import com.example.ui.i18n.AppStrings
import com.example.ui.theme.HeartGlow
import java.io.File
import java.util.UUID

private const val SMART_FOLDER_FAVORITES = "__FAVORITES__"
private const val SMART_FOLDER_VIDEOS = "__VIDEOS__"
private const val SMART_FOLDER_NOTES = "__NOTES__"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MemoriesAndNotesScreen(
    strings: AppStrings,
    isArabic: Boolean,
    memories: List<MemoryPhotoEntity>,
    notes: List<SharedNoteEntity>,
    albums: List<AlbumEntity> = emptyList(),
    onAddMemoryMedia: (uri: Uri?, editedPath: String?, isVideo: Boolean, album: String, caption: String, epochDay: Long) -> Unit,
    onToggleMemoryFavorite: (MemoryPhotoEntity) -> Unit,
    onUpdateMemoryMeta: (String, String, String, Long) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onDownloadAllPhotos: () -> Unit,
    onSaveNote: (id: String?, title: String, content: String, mode: String, epochDay: Long, isDraft: Boolean) -> Unit,
    onToggleNoteFavorite: (SharedNoteEntity) -> Unit = {},
    onDeleteNote: (String) -> Unit,
    onCreateAlbum: (name: String, coverUri: Uri?, selectedMemoryIds: List<String>) -> Unit = { _, _, _ -> },
    onUpdateAlbum: (album: AlbumEntity, newName: String, newCoverUri: Uri?, addMemoryIds: List<String>, addNewPhotoUris: List<Uri>, removeMemoryIds: List<String>) -> Unit = { _, _, _, _, _, _ -> },
    onDeleteAlbum: (AlbumEntity) -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var isGridView by remember { mutableStateOf(false) }
    var targetStoryEpochDay by remember { mutableLongStateOf(EpochDayUtils.localTodayEpochDay()) }
    var pendingPickedMediaUri by remember { mutableStateOf<Uri?>(null) }
    var pendingEditedPhotoPath by remember { mutableStateOf<String?>(null) }
    var pendingIsVideo by remember { mutableStateOf(false) }
    var showPhotoEditorUri by remember { mutableStateOf<Uri?>(null) }

    var editingMemory by remember { mutableStateOf<MemoryPhotoEntity?>(null) }
    var selectedAlbumFilter by remember { mutableStateOf<String?>(null) }
    var albumMenuTarget by remember { mutableStateOf<AlbumEntity?>(null) }
    var editingAlbumTarget by remember { mutableStateOf<AlbumEntity?>(null) }
    var showCreateAlbumDialog by remember { mutableStateOf(false) }
    var zoomImagePath by remember { mutableStateOf<String?>(null) }
    var playingVideoPath by remember { mutableStateOf<String?>(null) }

    var showNoteEditor by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<SharedNoteEntity?>(null) }
    var longPressedNote by remember { mutableStateOf<SharedNoteEntity?>(null) }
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

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (selectedTab == 2) {
                        editingNote = null
                        showNoteEditor = true
                    } else {
                        targetStoryEpochDay = EpochDayUtils.localTodayEpochDay()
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
                    // Story Timeline (Photos + Videos) with Grid | List toggle
                    if (memories.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(strings.emptyMemoriesBody, style = MaterialTheme.typography.bodyLarge)
                        }
                    } else {
                        val grouped = remember(memories) {
                            memories.groupBy { it.storyDateEpochDay }
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = onDownloadAllPhotos,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("download_all_photos_button")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        strings.downloadAllPhotosBtn,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                GridListSegmentedToggle(
                                    isGridView = isGridView,
                                    gridLabel = strings.gridViewLabel,
                                    listLabel = strings.listViewLabel,
                                    onToggle = { isGridView = it }
                                )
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
                                                    showMediaTypeDialog = true
                                                }) {
                                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(strings.addPhotoBtn)
                                                }
                                            }
                                        }
                                        items(dayItems, key = { it.id }) { item ->
                                            MemoryGridThumbTile(
                                                photo = item,
                                                onOpenMedia = {
                                                    if (item.localImagePath.endsWith(".mp4", ignoreCase = true)) {
                                                        playingVideoPath = item.localImagePath
                                                    } else {
                                                        zoomImagePath = item.localImagePath
                                                    }
                                                },
                                                onLongPressEdit = { editingMemory = item }
                                            )
                                        }
                                    }
                                }
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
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
                    }
                }
                1 -> {
                    // Smart Folders (Favorites, Videos, Notes) + Custom Albums (Create / Long-Press Edit / Delete)
                    val favoriteItems = remember(memories) { memories.filter { it.isFavorite } }
                    val videoItems = remember(memories) {
                        memories.filter { it.localImagePath.endsWith(".mp4", ignoreCase = true) }
                    }
                    val customAlbumsList = remember(albums, memories) {
                        val existingNames = albums.map { it.name.lowercase() }.toSet()
                        val virtualAlbums = memories
                            .map { it.albumName.ifBlank { "Photos" } }
                            .distinct()
                            .filter { it.lowercase() !in existingNames }
                            .map { name ->
                                val firstPhoto = memories.firstOrNull {
                                    it.albumName.ifBlank { "Photos" } == name && !it.localImagePath.endsWith(".mp4", true)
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
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { showCreateAlbumDialog = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("create_album_button")
                                ) {
                                    Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.createAlbumBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                GridListSegmentedToggle(
                                    isGridView = isGridView,
                                    gridLabel = strings.gridViewLabel,
                                    listLabel = strings.listViewLabel,
                                    onToggle = { isGridView = it }
                                )
                            }

                            if (isGridView) {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(155.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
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
                                        Card(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(172.dp)
                                                .combinedClickable(
                                                    onClick = { selectedAlbumFilter = album.name },
                                                    onLongClick = { albumMenuTarget = album }
                                                )
                                                .testTag("album_card_${album.name}"),
                                            shape = RoundedCornerShape(20.dp)
                                        ) {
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
                                        }
                                    }
                                }
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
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
                                        Card(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .combinedClickable(
                                                    onClick = { selectedAlbumFilter = album.name },
                                                    onLongClick = { albumMenuTarget = album }
                                                )
                                                .testTag("album_list_row_${album.name}"),
                                            shape = RoundedCornerShape(18.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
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
                                                IconButton(onClick = { albumMenuTarget = album }) {
                                                    Icon(Icons.Default.Edit, contentDescription = strings.editAlbumTitle)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val activeCustomAlbum = customAlbumsList.firstOrNull { it.name == selectedAlbumFilter }
                        val albumTitle = when (selectedAlbumFilter) {
                            SMART_FOLDER_FAVORITES -> strings.smartFavoritesAlbum
                            SMART_FOLDER_VIDEOS -> strings.smartVideosAlbum
                            else -> selectedAlbumFilter ?: ""
                        }
                        val albumPhotos = when (selectedAlbumFilter) {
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
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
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
                                GridListSegmentedToggle(
                                    isGridView = isGridView,
                                    gridLabel = strings.gridViewLabel,
                                    listLabel = strings.listViewLabel,
                                    onToggle = { isGridView = it }
                                )
                                Spacer(Modifier.width(6.dp))
                                TextButton(onClick = { selectedAlbumFilter = null }) {
                                    Text(strings.closeBtn)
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
                                    items(albumPhotos, key = { it.id }) { item ->
                                        MemoryGridThumbTile(
                                            photo = item,
                                            onOpenMedia = {
                                                if (item.localImagePath.endsWith(".mp4", ignoreCase = true)) {
                                                    playingVideoPath = item.localImagePath
                                                } else {
                                                    zoomImagePath = item.localImagePath
                                                }
                                            },
                                            onLongPressEdit = { editingMemory = item }
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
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
                }
                2 -> {
                    // Shared Notes (Long-Press for Edit / Favorite / Delete — zero visible trash icon on cards)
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
                                        .combinedClickable(
                                            onClick = {
                                                if (canEdit) {
                                                    editingNote = note
                                                    showNoteEditor = true
                                                }
                                            },
                                            onLongClick = {
                                                longPressedNote = note
                                            }
                                        )
                                        .testTag("note_card_${note.id}"),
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
        val currentAlbumFilter = selectedAlbumFilter
        var albumName by remember {
            mutableStateOf(
                when {
                    pendingIsVideo -> "Videos"
                    currentAlbumFilter != null && !currentAlbumFilter.startsWith("__") -> currentAlbumFilter
                    isArabic -> "ذكرياتنا"
                    else -> "Our Story"
                }
            )
        }
        var caption by remember { mutableStateOf("") }
        var showUploadDatePicker by remember { mutableStateOf(false) }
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
        if (showUploadDatePicker) {
            val pickerState = rememberDatePickerState(
                initialSelectedDateMillis = EpochDayUtils.epochDayToUtcMillis(targetStoryEpochDay)
            )
            DatePickerDialog(
                onDismissRequest = { showUploadDatePicker = false },
                confirmButton = {
                    TextButton(onClick = {
                        pickerState.selectedDateMillis?.let {
                            targetStoryEpochDay = EpochDayUtils.datePickerMillisToEpochDay(it)
                        }
                        showUploadDatePicker = false
                    }) { Text(strings.saveBtn) }
                },
                dismissButton = {
                    TextButton(onClick = { showUploadDatePicker = false }) { Text(strings.cancelBtn) }
                }
            ) { DatePicker(state = pickerState) }
        }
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
                        Text("${strings.changeMemoryDateBtn}: ${EpochDayUtils.formatEpochDayUtc(epochDay)}")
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
            val pickerState = rememberDatePickerState(initialSelectedDateMillis = EpochDayUtils.epochDayToUtcMillis(epochDay))
            DatePickerDialog(
                onDismissRequest = { showDateDialog = false },
                confirmButton = {
                    TextButton(onClick = {
                        pickerState.selectedDateMillis?.let { epochDay = EpochDayUtils.datePickerMillisToEpochDay(it) }
                        showDateDialog = false
                    }) { Text(strings.saveBtn) }
                },
                dismissButton = {
                    TextButton(onClick = { showDateDialog = false }) { Text(strings.cancelBtn) }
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
                                onDeleteNote(note.id)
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
                TextButton(onClick = { longPressedNote = null }) { Text(strings.closeBtn) }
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
                            onDeleteAlbum(targetAlbum)
                            if (selectedAlbumFilter == targetAlbum.name) selectedAlbumFilter = null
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
                TextButton(onClick = { albumMenuTarget = null }) { Text(strings.closeBtn) }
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
            val state = rememberDatePickerState(initialSelectedDateMillis = EpochDayUtils.epochDayToUtcMillis(displayEpoch))
            DatePickerDialog(
                onDismissRequest = { showClockPicker = false },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { displayEpoch = EpochDayUtils.datePickerMillisToEpochDay(it) }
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
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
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
    onOpenMedia: () -> Unit,
    onLongPressEdit: () -> Unit
) {
    val isVideo = photo.localImagePath.endsWith(".mp4", ignoreCase = true)
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(
                onClick = onOpenMedia,
                onLongClick = onLongPressEdit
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
            Button(
                enabled = name.isNotBlank(),
                onClick = { onCreate(name.trim(), coverUri, selectedIds.toList()) }
            ) { Text(strings.saveBtn) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelBtn) }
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
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val addIds = (selectedExistingIds - initialInAlbumIds).toList()
                    val removeIds = (initialInAlbumIds - selectedExistingIds).toList()
                    onSave(name.trim(), newCoverUri, addIds, emptyList(), removeIds)
                }
            ) { Text(strings.saveBtn) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelBtn) }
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
            TextButton(onClick = onDismiss) { Text(cancelText) }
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
                    Text(
                        EpochDayUtils.formatDateTime12h(photo.createdAt, isArabic),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
