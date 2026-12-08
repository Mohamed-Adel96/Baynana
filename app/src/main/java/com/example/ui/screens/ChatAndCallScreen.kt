package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import com.example.core.time.EpochDayUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Reply
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.core.audio.VoiceNoteRecorder
import com.example.core.p2p.P2pUiState
import com.example.data.db.ChatMessageEntity
import com.example.data.prefs.AppSettings
import com.example.data.prefs.formatNameWithNickname
import com.example.ui.components.ZoomableImageDialog
import com.example.ui.i18n.AppStrings
import com.example.ui.stickers.AnimatedRomanticStickerView
import com.example.ui.stickers.RomanticSticker
import com.example.ui.stickers.RomanticStickerCatalog
import com.example.ui.theme.HeartGlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    strings: AppStrings,
    isArabic: Boolean,
    settings: AppSettings,
    p2pState: P2pUiState,
    messages: List<ChatMessageEntity>,
    favoriteMessages: List<ChatMessageEntity>,
    isRecordingAudio: Boolean,
    voiceNoteRecorder: VoiceNoteRecorder,
    onSendText: (String, String?) -> Unit,
    onSendLoveYouToChat: (String) -> Unit,
    onSendSticker: (RomanticSticker) -> Unit,
    onSendPhoto: (Uri) -> Unit,
    onSendVideo: (Uri) -> Unit,
    onSendFile: (Uri, String) -> Unit,
    onToggleVoiceRecord: () -> Unit,
    onStartVoiceCall: () -> Unit,
    onStartVideoCall: () -> Unit = {},
    onSaveGifSelfie: (List<ByteArray>, String) -> Unit,
    onRecallMessage: (String) -> Unit,
    onDeleteLocal: (String) -> Unit,
    onToggleFavorite: (ChatMessageEntity) -> Unit,
    onUpdateChatToggles: (Boolean, Boolean) -> Unit,
    onToggleStickerPack: (String) -> Unit
) {
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var filterEpochDay by remember { mutableStateOf<Long?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showFavoritesDialog by remember { mutableStateOf(false) }
    var showPlusActions by remember { mutableStateOf(false) }
    var showStickerTray by remember { mutableStateOf(false) }
    var trayTab by remember { mutableIntStateOf(0) }
    var selectedPackFilter by remember { mutableStateOf<String?>(null) }
    var showGifSelfieModal by remember { mutableStateOf(false) }
    var replyingTo by remember { mutableStateOf<ChatMessageEntity?>(null) }
    var selectedMessageForMenu by remember { mutableStateOf<ChatMessageEntity?>(null) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedMsgIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }
    var dismissedSuggestionForText by remember { mutableStateOf<String?>(null) }
    var revealedDateMsgIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var playingMsgId by remember { mutableStateOf<String?>(null) }
    var zoomImagePath by remember { mutableStateOf<String?>(null) }
    var playingVideoPath by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()

    val copyToClipboard: (String) -> Unit = { txt ->
        if (txt.isNotBlank()) {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("baynana_chat", txt))
            Toast.makeText(
                context,
                if (isArabic) "تم النسخ ✓" else "Copied ✓",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { onSendPhoto(it) } }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            val name = queryFileName(context, it) ?: "document"
            onSendFile(it, name)
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) onToggleVoiceRecord() }

    val callMicPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) onStartVoiceCall() }

    val videoCallPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micOk) onStartVideoCall()
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) showGifSelfieModal = true }

    val filteredMessages = remember(messages, searchQuery, filterEpochDay) {
        messages.filter { msg ->
            val matchText = searchQuery.isBlank() ||
                msg.text.contains(searchQuery, ignoreCase = true)
            val matchDate = filterEpochDay == null || msg.epochDay == filterEpochDay
            matchText && matchDate
        }
    }

    val suggestedStickers = remember(inputText, settings.stickerSuggestionsEnabled, settings.enabledStickerPacks, dismissedSuggestionForText) {
        if (settings.stickerSuggestionsEnabled && dismissedSuggestionForText != inputText) {
            RomanticStickerCatalog.suggestForInput(inputText, settings.enabledStickerPacks)
        } else {
            emptyList()
        }
    }

    val imeVisible = WindowInsets.isImeVisible

    LaunchedEffect(filteredMessages.size, imeVisible) {
        if (filteredMessages.isNotEmpty() && searchQuery.isBlank() && filterEpochDay == null) {
            listState.animateScrollToItem(filteredMessages.lastIndex)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Chat Top Bar (or Multi-Select Action Bar)
        val partnerDisplayName = formatNameWithNickname(
            settings.partnerName,
            settings.partnerCustomNickname.ifBlank { settings.partnerNickname },
            if (isArabic) "شريكك" else "Partner"
        )
        val partnerAvatarFile = settings.partnerAvatarPath?.let { File(it) }?.takeIf { it.exists() }
        if (isSelectionMode) {
            Surface(
                tonalElevation = 4.dp,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("chat_selection_top_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            isSelectionMode = false
                            selectedMsgIds = emptySet()
                        },
                        modifier = Modifier.testTag("chat_selection_close_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = strings.closeBtn)
                    }
                    Text(
                        text = "${selectedMsgIds.size}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            selectedMsgIds = if (selectedMsgIds.size == filteredMessages.size && filteredMessages.isNotEmpty()) {
                                emptySet()
                            } else {
                                filteredMessages.map { it.id }.toSet()
                            }
                        },
                        modifier = Modifier.testTag("chat_select_all_btn")
                    ) {
                        Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.selectAllAction)
                    }
                    IconButton(
                        enabled = selectedMsgIds.isNotEmpty(),
                        onClick = {
                            val combined = filteredMessages
                                .filter { it.id in selectedMsgIds && !it.recalled }
                                .joinToString("\n") { it.text.ifBlank { it.mediaName ?: it.msgType } }
                            copyToClipboard(combined)
                            isSelectionMode = false
                            selectedMsgIds = emptySet()
                        },
                        modifier = Modifier.testTag("chat_copy_selected_btn")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = strings.copySelectedAction)
                    }
                    if (selectedMsgIds.size == 1) {
                        IconButton(
                            onClick = {
                                val target = filteredMessages.firstOrNull { it.id == selectedMsgIds.first() }
                                if (target != null && !target.recalled) replyingTo = target
                                isSelectionMode = false
                                selectedMsgIds = emptySet()
                            },
                            modifier = Modifier.testTag("chat_reply_selected_btn")
                        ) {
                            Icon(Icons.Default.Reply, contentDescription = strings.replyAction)
                        }
                    }
                    IconButton(
                        enabled = selectedMsgIds.isNotEmpty(),
                        onClick = { showBulkDeleteDialog = true },
                        modifier = Modifier.testTag("chat_delete_selected_btn")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = strings.deleteForMe)
                    }
                }
            }
        } else {
            Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(46.dp)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .align(Alignment.Center)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (partnerAvatarFile != null) {
                            AsyncImage(
                                model = partnerAvatarFile,
                                contentDescription = partnerDisplayName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = partnerDisplayName.trim().take(1).uppercase(Locale.getDefault()).ifEmpty { "♡" },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(13.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(if (p2pState.isConnected) Color(0xFF22C55E) else Color(0xFF9CA3AF))
                            .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                            .testTag("chat_partner_online_dot")
                    )
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = partnerDisplayName,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (p2pState.isConnected) strings.e2eeVerifiedBadge else strings.offlineQueueMode,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = { showFavoritesDialog = true },
                    modifier = Modifier.testTag("chat_favorites_button")
                ) {
                    Icon(
                        Icons.Default.Bookmarks,
                        contentDescription = strings.favoritesTab,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(
                    onClick = {
                        val micOk = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        val camOk = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (micOk && camOk) {
                            onStartVideoCall()
                        } else {
                            videoCallPermLauncher.launch(
                                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                            )
                        }
                    },
                    modifier = Modifier.testTag("chat_video_call_button")
                ) {
                    Icon(Icons.Default.Videocam, contentDescription = strings.videoCallBtn)
                }

                IconButton(
                    onClick = {
                        val ok = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (ok) onStartVoiceCall() else callMicPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier.testTag("chat_voice_call_button")
                ) {
                    Icon(Icons.Default.Call, contentDescription = strings.freeVoiceCallBtn)
                }

                IconButton(
                    onClick = { searchVisible = !searchVisible },
                    modifier = Modifier.testTag("chat_search_toggle")
                ) {
                    Icon(Icons.Default.Search, contentDescription = strings.searchChatHint)
                }

                Box {
                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Menu")
                    }
                    DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(strings.selectMessageAction) },
                            leadingIcon = { Icon(Icons.Default.CheckCircle, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                isSelectionMode = true
                            },
                            modifier = Modifier.testTag("chat_menu_select_messages_item")
                        )
                        DropdownMenuItem(
                            text = { Text(strings.searchByDate) },
                            leadingIcon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                showDatePicker = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.stickerSuggestionsLabel) },
                            leadingIcon = { Icon(Icons.Default.EmojiEmotions, contentDescription = null) },
                            trailingIcon = {
                                Switch(
                                    checked = settings.stickerSuggestionsEnabled,
                                    onCheckedChange = null,
                                    modifier = Modifier.testTag("chat_menu_sticker_suggest_switch")
                                )
                            },
                            onClick = {
                                onUpdateChatToggles(
                                    settings.walkieTalkieMode,
                                    !settings.stickerSuggestionsEnabled
                                )
                            },
                            modifier = Modifier.testTag("chat_menu_sticker_suggest_item")
                        )
                    }
                }
            }
        }
        }

        // Search & Date Filter Bar
        AnimatedVisibility(visible = searchVisible || filterEpochDay != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(strings.searchChatHint) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { showDatePicker = true }) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = strings.searchByDate)
                }
                TextButton(onClick = {
                    searchQuery = ""
                    filterEpochDay = null
                    searchVisible = false
                }) {
                    Text(strings.clearSearch)
                }
            }
        }

        // Messages List
        if (filteredMessages.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.Favorite,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(strings.emptyChatTitle, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        strings.emptyChatBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(filteredMessages, key = { _, m -> m.id }) { index, msg ->
                    val prevMsg = filteredMessages.getOrNull(index - 1)
                    val showSeparatorPill = prevMsg == null ||
                        msg.epochDay != prevMsg.epochDay ||
                        (msg.createdAt - prevMsg.createdAt) >= 5 * 60_000L
                    if (showSeparatorPill) {
                        val sepLabel = remember(msg.createdAt) {
                            SimpleDateFormat("dd/MM/yyyy • HH:mm", Locale.getDefault()).format(Date(msg.createdAt))
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .testTag("chat_time_separator_${msg.id}")
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                            ) {
                                Text(
                                    text = sepLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    val replyTarget = remember(msg.replyToId, messages) {
                        msg.replyToId?.let { rid -> messages.firstOrNull { it.id == rid } }
                    }

                    ChatBubbleRow(
                        msg = msg,
                        replyTarget = replyTarget,
                        partnerName = partnerDisplayName,
                        isArabic = isArabic,
                        strings = strings,
                        isPlayingAudio = playingMsgId == msg.id,
                        showDate = msg.id in revealedDateMsgIds,
                        isSelectionMode = isSelectionMode,
                        isSelected = msg.id in selectedMsgIds,
                        onToggleSelect = {
                            selectedMsgIds = if (msg.id in selectedMsgIds) {
                                selectedMsgIds - msg.id
                            } else {
                                selectedMsgIds + msg.id
                            }
                        },
                        onSwipeReply = {
                            if (!msg.recalled) replyingTo = msg
                        },
                        onToggleDate = {
                            if (isSelectionMode) {
                                selectedMsgIds = if (msg.id in selectedMsgIds) {
                                    selectedMsgIds - msg.id
                                } else {
                                    selectedMsgIds + msg.id
                                }
                            } else {
                                revealedDateMsgIds = if (msg.id in revealedDateMsgIds) {
                                    revealedDateMsgIds - msg.id
                                } else {
                                    revealedDateMsgIds + msg.id
                                }
                            }
                        },
                        onPlayAudio = { path ->
                            if (playingMsgId == msg.id) {
                                voiceNoteRecorder.stopPlayback()
                                playingMsgId = null
                            } else {
                                playingMsgId = msg.id
                                voiceNoteRecorder.playFile(File(path)) { playingMsgId = null }
                            }
                        },
                        onZoomImage = { path -> zoomImagePath = path },
                        onPlayVideo = { path -> playingVideoPath = path },
                        onRedialCall = { isVideo ->
                            if (isVideo) onStartVideoCall() else onStartVoiceCall()
                        },
                        onOpenMenu = { selectedMessageForMenu = msg }
                    )
                }
            }
        }

        // Sticker Suggestion Bar
        AnimatedVisibility(visible = suggestedStickers.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f))
                    .padding(top = 4.dp, bottom = 6.dp)
                    .testTag("sticker_suggestion_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.EmojiEmotions,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.stickerSuggestionsLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { dismissedSuggestionForText = inputText },
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("dismiss_sticker_suggestions_btn")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = strings.closeBtn,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(suggestedStickers, key = { it.id }) { sticker ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    onSendSticker(sticker)
                                    inputText = ""
                                    dismissedSuggestionForText = null
                                }
                                .testTag("suggested_sticker_${sticker.id}")
                        ) {
                            AnimatedRomanticStickerView(sticker = sticker, isArabic = isArabic, size = 64.dp)
                        }
                    }
                }
            }
        }

        // Replying Banner
        replyingTo?.let { reply ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Reply, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    reply.text.ifBlank { reply.msgType },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { replyingTo = null }) {
                    Icon(Icons.Default.Close, contentDescription = strings.cancelBtn)
                }
            }
        }

        // Expandable '+' Quick Actions Tray (Stickers, GIF Selfie, Photo, File, Heart "بحبك موت")
        AnimatedVisibility(visible = showPlusActions) {
            Surface(
                tonalElevation = 2.dp,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            showPlusActions = false
                            showStickerTray = !showStickerTray
                        },
                        modifier = Modifier.testTag("chat_stickers_button")
                    ) {
                        Icon(
                            Icons.Default.EmojiEmotions,
                            contentDescription = strings.stickersAndEmojis,
                            tint = if (showStickerTray) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = {
                            showPlusActions = false
                            val ok = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (ok) showGifSelfieModal = true
                            else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                        },
                        modifier = Modifier.testTag("chat_gif_selfie_button")
                    ) {
                        Icon(Icons.Default.Face, contentDescription = strings.gifSelfieBtn)
                    }

                    IconButton(
                        onClick = {
                            showPlusActions = false
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    ) {
                        Icon(Icons.Default.Image, contentDescription = strings.addPhotoBtn)
                    }

                    IconButton(
                        onClick = {
                            showPlusActions = false
                            filePicker.launch(arrayOf("*/*"))
                        }
                    ) {
                        Icon(Icons.Default.AttachFile, contentDescription = strings.sendFileBtn)
                    }

                    IconButton(
                        onClick = {
                            showPlusActions = false
                            onSendLoveYouToChat(strings.loveYouLotsBtn)
                        },
                        modifier = Modifier.testTag("chat_love_you_button")
                    ) {
                        Icon(
                            Icons.Default.Favorite,
                            contentDescription = strings.sendLoveToChatBtn,
                            tint = HeartGlow
                        )
                    }
                }
            }
        }

        // Bottom Input Bar
        Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { showPlusActions = !showPlusActions },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (showPlusActions) MaterialTheme.colorScheme.primaryContainer
                            else Color.Transparent
                        )
                        .testTag("chat_plus_menu_button")
                ) {
                    Icon(
                        if (showPlusActions) Icons.Default.Close else Icons.Default.Add,
                        contentDescription = strings.stickersAndEmojis,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(Modifier.width(4.dp))

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text(strings.typeMessageHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = false,
                    maxLines = 3,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input")
                )

                Spacer(Modifier.width(6.dp))

                if (inputText.isNotBlank()) {
                    IconButton(
                        onClick = {
                            onSendText(inputText.trim(), replyingTo?.id)
                            inputText = ""
                            replyingTo = null
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .testTag("chat_send_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                } else {
                    IconButton(
                        onClick = {
                            val ok = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (ok) onToggleVoiceRecord()
                            else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (isRecordingAudio) HeartGlow
                                else MaterialTheme.colorScheme.primaryContainer
                            )
                            .testTag("chat_voice_record_button")
                    ) {
                        Icon(
                            if (isRecordingAudio) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = strings.recordVoiceHint,
                            tint = if (isRecordingAudio) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Expandable Stickers, Free Sticker Packs Browser & Favorites Drawer
        AnimatedVisibility(visible = showStickerTray) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(270.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                PrimaryTabRow(selectedTabIndex = trayTab) {
                    Tab(
                        selected = trayTab == 0,
                        onClick = { trayTab = 0 },
                        text = { Text(strings.stickersAndEmojis, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                    Tab(
                        selected = trayTab == 1,
                        onClick = { trayTab = 1 },
                        text = { Text(strings.favoritesTab, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                    Tab(
                        selected = trayTab == 2,
                        onClick = { trayTab = 2 },
                        icon = { Icon(Icons.Default.Storefront, contentDescription = null) },
                        text = { Text(if (isArabic) "الحزم المجانية" else "Free Packs", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }

                when (trayTab) {
                    0 -> {
                        val enabledStickers = remember(settings.enabledStickerPacks, selectedPackFilter) {
                            RomanticStickerCatalog.stickersForEnabledPacks(settings.enabledStickerPacks)
                                .filter { selectedPackFilter == null || it.packId == selectedPackFilter }
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                item {
                                    FilterChip(
                                        selected = selectedPackFilter == null,
                                        onClick = { selectedPackFilter = null },
                                        label = { Text(if (isArabic) "الكل" else "All") }
                                    )
                                }
                                items(RomanticStickerCatalog.stickerPacks.filter { it.id in settings.enabledStickerPacks }) { pack ->
                                    FilterChip(
                                        selected = selectedPackFilter == pack.id,
                                        onClick = { selectedPackFilter = pack.id },
                                        label = { Text("${pack.badgeEmoji} ${if (isArabic) pack.titleAr else pack.titleEn}") }
                                    )
                                }
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                items(enabledStickers, key = { it.id }) { sticker ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(20.dp))
                                            .clickable {
                                                onSendSticker(sticker)
                                                showStickerTray = false
                                            }
                                    ) {
                                        AnimatedRomanticStickerView(
                                            sticker = sticker,
                                            isArabic = isArabic,
                                            size = 90.dp
                                        )
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        if (favoriteMessages.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    if (isArabic) "دوس مطولاً على أي ملصق أو سيلفي عشان تضيفه للمفضلة"
                                    else "Long-press any sticker or selfie to save to Favorites",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(favoriteMessages, key = { it.id }) { fav ->
                                    val sticker = RomanticStickerCatalog.findById(fav.stickerId)
                                    if (sticker != null) {
                                        Box(
                                            modifier = Modifier.clickable {
                                                onSendSticker(sticker)
                                                showStickerTray = false
                                            }
                                        ) {
                                            AnimatedRomanticStickerView(sticker, isArabic, size = 84.dp)
                                        }
                                    } else if (!fav.localFilePath.isNullOrBlank()) {
                                        AsyncImage(
                                            model = File(fav.localFilePath),
                                            contentDescription = fav.mediaName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(92.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable {
                                                    onSendPhoto(Uri.fromFile(File(fav.localFilePath)))
                                                    showStickerTray = false
                                                }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(RomanticStickerCatalog.stickerPacks, key = { it.id }) { pack ->
                                val enabled = pack.id in settings.enabledStickerPacks
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(pack.badgeEmoji, style = MaterialTheme.typography.headlineSmall)
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(if (isArabic) pack.titleAr else pack.titleEn, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                if (isArabic) "مجاني بالكامل" else "100% Free Pack",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Switch(
                                            checked = enabled,
                                            onCheckedChange = { onToggleStickerPack(pack.id) }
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

    if (showFavoritesDialog) {
        AlertDialog(
            onDismissRequest = { showFavoritesDialog = false },
            title = { Text(strings.favoritesTab) },
            text = {
                if (favoriteMessages.isEmpty()) {
                    Text(
                        text = strings.noFavoritesChatMsg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                    ) {
                        items(favoriteMessages, key = { it.id }) { fav ->
                            val sticker = RomanticStickerCatalog.findById(fav.stickerId)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        when {
                                            sticker != null -> {
                                                onSendSticker(sticker)
                                                showFavoritesDialog = false
                                            }
                                            (fav.msgType == "IMAGE" || fav.msgType == "GIF_SELFIE") && !fav.localFilePath.isNullOrBlank() -> {
                                                zoomImagePath = fav.localFilePath
                                                showFavoritesDialog = false
                                            }
                                            else -> {
                                                replyingTo = fav
                                                showFavoritesDialog = false
                                            }
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (sticker != null) {
                                        AnimatedRomanticStickerView(sticker = sticker, isArabic = isArabic, size = 56.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = if (isArabic) sticker.labelAr else sticker.labelEn,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                    } else if ((fav.msgType == "IMAGE" || fav.msgType == "GIF_SELFIE") && !fav.localFilePath.isNullOrBlank()) {
                                        AsyncImage(
                                            model = File(fav.localFilePath),
                                            contentDescription = fav.mediaName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = fav.text.ifBlank { fav.mediaName ?: strings.addPhotoBtn },
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    } else {
                                        Icon(
                                            Icons.Default.Favorite,
                                            contentDescription = null,
                                            tint = HeartGlow,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = fav.text.ifBlank { fav.mediaName ?: fav.msgType },
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    IconButton(onClick = { onToggleFavorite(fav) }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = strings.removeFavorite,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFavoritesDialog = false }) { Text(strings.closeBtn) }
            }
        )
    }

    if (showDatePicker) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        filterEpochDay = EpochDayUtils.datePickerMillisToEpochDay(millis)
                    }
                    showDatePicker = false
                }) { Text(strings.saveBtn) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(strings.cancelBtn) }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (showBulkDeleteDialog) {
        val selectedList = filteredMessages.filter { it.id in selectedMsgIds }
        val hasRecallableMine = selectedList.any { it.senderId == "ME" && !it.recalled }
        AlertDialog(
            onDismissRequest = { showBulkDeleteDialog = false },
            title = { Text("${strings.deleteBtn} (${selectedList.size})") },
            text = {
                Column {
                    if (hasRecallableMine) {
                        TextButton(
                            onClick = {
                                selectedList.filter { it.senderId == "ME" && !it.recalled }
                                    .forEach { onRecallMessage(it.id) }
                                showBulkDeleteDialog = false
                                isSelectionMode = false
                                selectedMsgIds = emptySet()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Undo, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.recallForBoth)
                        }
                    }
                    TextButton(
                        onClick = {
                            selectedList.forEach { onDeleteLocal(it.id) }
                            showBulkDeleteDialog = false
                            isSelectionMode = false
                            selectedMsgIds = emptySet()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.deleteForMe)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBulkDeleteDialog = false }) { Text(strings.cancelBtn) }
            }
        )
    }

    selectedMessageForMenu?.let { msg ->
        AlertDialog(
            onDismissRequest = { selectedMessageForMenu = null },
            title = { Text(msg.text.ifBlank { msg.msgType }) },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            isSelectionMode = true
                            selectedMsgIds = selectedMsgIds + msg.id
                            selectedMessageForMenu = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.selectMessageAction)
                    }
                    if (!msg.recalled) {
                        TextButton(
                            onClick = {
                                copyToClipboard(msg.text.ifBlank { msg.mediaName ?: msg.msgType })
                                selectedMessageForMenu = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.copyAction)
                        }
                        TextButton(
                            onClick = {
                                replyingTo = msg
                                selectedMessageForMenu = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Reply, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.replyAction)
                        }
                    }
                    TextButton(
                        onClick = {
                            onToggleFavorite(msg)
                            selectedMessageForMenu = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            if (msg.isFavorite) Icons.Default.FavoriteBorder else Icons.Default.Favorite,
                            contentDescription = null,
                            tint = if (msg.isFavorite) MaterialTheme.colorScheme.onSurfaceVariant else HeartGlow
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (msg.isFavorite) strings.removeFavorite else strings.saveFavorite)
                    }
                    if (msg.senderId == "ME" && !msg.recalled) {
                        TextButton(
                            onClick = {
                                onRecallMessage(msg.id)
                                selectedMessageForMenu = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Undo, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.recallForBoth)
                        }
                    }
                    TextButton(
                        onClick = {
                            onDeleteLocal(msg.id)
                            selectedMessageForMenu = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.deleteForMe)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedMessageForMenu = null }) { Text(strings.closeBtn) }
            }
        )
    }

    if (showGifSelfieModal) {
        GifSelfieCaptureDialog(
            strings = strings,
            onCapturedBurst = onSaveGifSelfie,
            onDismiss = { showGifSelfieModal = false }
        )
    }

    zoomImagePath?.let { path ->
        val file = File(path)
        if (file.exists()) {
            ZoomableImageDialog(
                imageModel = file,
                contentDescription = strings.addPhotoBtn,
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
fun VideoPlayerDialog(
    videoPath: String,
    closeText: String,
    onDismiss: () -> Unit
) {
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            setAudioFocusRequest(AudioManager.AUDIOFOCUS_NONE)
                        }
                        val mc = MediaController(ctx)
                        mc.setAnchorView(this)
                        setMediaController(mc)
                        setVideoPath(videoPath)
                        setOnPreparedListener { mp ->
                            mp.isLooping = false
                            start()
                        }
                        setOnErrorListener { _, _, _ ->
                            onDismiss()
                            true
                        }
                        videoViewRef = this
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(20.dp)
                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
            ) {
                Icon(Icons.Default.Close, contentDescription = closeText, tint = Color.White)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatBubbleRow(
    msg: ChatMessageEntity,
    replyTarget: ChatMessageEntity?,
    partnerName: String,
    isArabic: Boolean,
    strings: AppStrings,
    isPlayingAudio: Boolean,
    showDate: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onSwipeReply: () -> Unit,
    onToggleDate: () -> Unit,
    onPlayAudio: (String) -> Unit,
    onZoomImage: (String) -> Unit,
    onPlayVideo: (String) -> Unit,
    onRedialCall: (Boolean) -> Unit,
    onOpenMenu: () -> Unit
) {
    val isMe = msg.senderId == "ME"
    val timeText = remember(msg.createdAt) {
        SimpleDateFormat("dd/MM/yyyy • HH:mm", Locale.getDefault()).format(Date(msg.createdAt))
    }
    var swipeOffsetX by remember(msg.id) { mutableFloatStateOf(0f) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .offset { IntOffset(swipeOffsetX.roundToInt(), 0) }
            .pointerInput(msg.id, msg.recalled, isSelectionMode) {
                if (!msg.recalled && !isSelectionMode) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (swipeOffsetX > 70f) onSwipeReply()
                            swipeOffsetX = 0f
                        },
                        onDragCancel = { swipeOffsetX = 0f }
                    ) { _, dragAmount ->
                        if (dragAmount > 0f || swipeOffsetX > 0f) {
                            swipeOffsetX = (swipeOffsetX + dragAmount).coerceIn(0f, 110f)
                        }
                    }
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
    ) {
        if (isSelectionMode && !isMe) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleSelect() },
                modifier = Modifier.padding(end = 4.dp)
            )
        }
        Column(horizontalAlignment = if (isMe) Alignment.End else Alignment.Start) {
            val sticker = RomanticStickerCatalog.findById(msg.stickerId)
            if (!msg.recalled && (msg.msgType == "STICKER" || msg.msgType == "ANIMATED_EMOJI" || msg.msgType == "HEART_BURST") && sticker != null) {
                Box(
                    modifier = Modifier.combinedClickable(
                        onClick = onToggleDate,
                        onLongClick = onOpenMenu
                    )
                ) {
                    AnimatedRomanticStickerView(sticker = sticker, isArabic = isArabic, size = 94.dp)
                }
            } else {
                Card(
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .combinedClickable(
                            onClick = onToggleDate,
                            onLongClick = onOpenMenu
                        ),
                    shape = RoundedCornerShape(
                        topStart = 20.dp,
                        topEnd = 20.dp,
                        bottomStart = if (isMe) 20.dp else 6.dp,
                        bottomEnd = if (isMe) 6.dp else 20.dp
                    ),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                        else if (isMe) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        if (!msg.recalled && replyTarget != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                    Text(
                                        text = if (replyTarget.senderId == "ME") {
                                            if (isArabic) "أنت" else "You"
                                        } else {
                                            partnerName
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = if (replyTarget.recalled) strings.recalledPlaceholder
                                        else replyTarget.text.ifBlank { replyTarget.mediaName ?: replyTarget.msgType },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (msg.recalled) {
                            Text(
                                text = strings.recalledPlaceholder,
                                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if ((msg.msgType == "IMAGE" || msg.msgType == "GIF_SELFIE") && !msg.localFilePath.isNullOrBlank()) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                AsyncImage(
                                    model = File(msg.localFilePath),
                                    contentDescription = msg.mediaName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .combinedClickable(
                                            onClick = onToggleDate,
                                            onLongClick = onOpenMenu
                                        )
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .clickable { onZoomImage(msg.localFilePath) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.ZoomIn,
                                        contentDescription = strings.savePhotoBtn,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (msg.msgType == "GIF_SELFIE") {
                                Spacer(Modifier.height(4.dp))
                                Text("GIF • ${msg.text}", style = MaterialTheme.typography.labelSmall)
                            }
                        } else if (msg.msgType == "VIDEO" && !msg.localFilePath.isNullOrBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f))
                                    .combinedClickable(
                                        onClick = { onPlayVideo(msg.localFilePath) },
                                        onLongClick = onOpenMenu
                                    )
                                    .padding(10.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = strings.sendVideoBtn, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.Default.Videocam, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isArabic) "تشغيل الفيديو" else "Play Video",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        } else if (msg.msgType == "AUDIO" && !msg.localFilePath.isNullOrBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.combinedClickable(
                                    onClick = { onPlayAudio(msg.localFilePath) },
                                    onLongClick = onOpenMenu
                                )
                            ) {
                                Icon(
                                    if (isPlayingAudio) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = "Play voice note",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.Default.GraphicEq, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (isArabic) "رسالة صوتية" else "Voice Note",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        } else if (msg.msgType == "CALL") {
                            val parts = msg.text.split("|")
                            val outcome = parts.getOrElse(0) { "ANSWERED" }
                            val dur = parts.getOrElse(1) { "00:00" }
                            val isVid = parts.getOrElse(2) { "VOICE" }.equals("VIDEO", ignoreCase = true)
                            val labelText = when (outcome) {
                                "ANSWERED" -> {
                                    val base = if (isVid) strings.callVideoAnsweredLabel else strings.callVoiceAnsweredLabel
                                    "$base • $dur"
                                }
                                "CANCELED" -> strings.callCanceledLabel
                                "MISSED" -> strings.callMissedLabel
                                else -> strings.callNoAnswerLabel
                            }
                            val isBadOutcome = outcome == "MISSED" || outcome == "NO_ANSWER"
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .combinedClickable(
                                        onClick = { onRedialCall(isVid) },
                                        onLongClick = onOpenMenu
                                    )
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                    .testTag("chat_call_history_${msg.id}")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isBadOutcome) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isVid) Icons.Default.Videocam else Icons.Default.Call,
                                            contentDescription = labelText,
                                            tint = if (isBadOutcome) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = labelText,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isBadOutcome) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        } else if (msg.msgType == "FILE") {
                            Text("📎 ${msg.mediaName ?: msg.text}", style = MaterialTheme.typography.bodyMedium)
                        } else {
                            Text(msg.text, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showDate) {
                Text(
                    timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
            if (isMe && !msg.recalled) {
                MessageStatusHearts(status = msg.status)
            }
        }
        if (isSelectionMode && isMe) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleSelect() },
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}

@Composable
private fun MessageStatusHearts(status: String) {
    val grayTint = Color(0xFF9CA3AF)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag("message_status_hearts")
    ) {
        when (status) {
            "READ" -> {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = "READ",
                    tint = HeartGlow,
                    modifier = Modifier.size(13.dp)
                )
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    tint = HeartGlow,
                    modifier = Modifier.size(13.dp)
                )
            }
            "DELIVERED" -> {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = "DELIVERED",
                    tint = grayTint,
                    modifier = Modifier.size(13.dp)
                )
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    tint = grayTint,
                    modifier = Modifier.size(13.dp)
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = "SENT",
                    tint = grayTint,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

private fun queryFileName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
    }.getOrNull()
}
