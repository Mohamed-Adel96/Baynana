package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.widget.Toast
import com.example.core.time.EpochDayUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.core.audio.AppSoundEffect
import com.example.core.audio.LocalSoundEffects
import com.example.core.audio.VoiceNoteRecorder
import com.example.core.chat.ChatMediaAttachment
import com.example.core.chat.ChatMediaBatchUtils
import com.example.core.p2p.P2pUiState
import com.example.core.weather.EgyptLocationsCatalog
import com.example.data.db.ChatMessageEntity
import com.example.data.prefs.AppSettings
import com.example.data.prefs.formatNameWithNickname
import com.example.ui.components.BaynanaTabRow
import com.example.ui.components.CircularCancelButton
import com.example.ui.components.CircularConfirmButton
import com.example.ui.components.EqualWidthDialogActionRow
import com.example.ui.components.ImmersiveDialogWindowEffect
import com.example.ui.components.PhotoEditorDialog
import com.example.ui.components.VideoPlayerDialog
import com.example.ui.components.ZoomableImageDialog
import com.example.ui.components.rememberSafeMultiMediaPicker
import com.example.ui.i18n.AppStrings
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.stickers.AnimatedRomanticStickerView
import com.example.ui.stickers.CustomStickerItem
import com.example.ui.stickers.CustomStickerPack
import com.example.ui.stickers.CustomStickerPackStore
import com.example.ui.stickers.RomanticSticker
import com.example.ui.stickers.RomanticStickerCatalog
import com.example.ui.theme.HeartGlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

data class DraftChatMediaItem(
    val id: String,
    val localPath: String,
    val isVideo: Boolean
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    strings: AppStrings,
    isArabic: Boolean,
    settings: AppSettings,
    p2pState: P2pUiState,
    messages: List<ChatMessageEntity>,
    favoriteMessages: List<ChatMessageEntity>,
    partnerTyping: Boolean = false,
    isRecordingAudio: Boolean,
    voiceNoteRecorder: VoiceNoteRecorder,
    onSendText: (String, String?) -> Unit,
    onSendLoveYouToChat: (String) -> Unit,
    onSendSticker: (RomanticSticker) -> Unit,
    onSendPhoto: (Uri) -> Unit,
    onSendVideo: (Uri) -> Unit,
    onSendFile: (Uri, String) -> Unit,
    onCopyChatDraftMedia: suspend (Uri, Boolean) -> String? = { _, _ -> null },
    onSendMediaBatch: (List<Pair<String, Boolean>>, String, String?) -> Unit = { _, _, _ -> },
    onDeleteBatchMediaItems: (String, Set<String>) -> Unit = { _, _ -> },
    onToggleVoiceRecord: () -> Unit,
    onCancelVoiceRecord: () -> Unit = {},
    onStartVoiceCall: () -> Unit,
    onStartVideoCall: () -> Unit = {},
    onSaveGifSelfie: (List<ByteArray>, String) -> Unit,
    onEditMessage: (String, String) -> Unit = { _, _ -> },
    onRecallMessage: (String) -> Unit,
    onDeleteLocal: (String) -> Unit,
    onToggleFavorite: (ChatMessageEntity) -> Unit,
    onSetMessagesFavorite: (Collection<String>, Boolean) -> Unit = { _, _ -> },
    onUpdateChatToggles: (Boolean, Boolean) -> Unit,
    onToggleStickerPack: (String) -> Unit,
    onTypingChanged: (Boolean) -> Unit = {},
    onOpenFavoritesScreen: () -> Unit = {}
) {
    val context = LocalContext.current
    val playSound = LocalSoundEffects.current
    val myDisplayName = formatNameWithNickname(
        settings.myDisplayName,
        settings.myNickname,
        if (isArabic) "أنا" else "Me"
    )
    val partnerDisplayName = formatNameWithNickname(
        settings.partnerName,
        settings.partnerCustomNickname.ifBlank { settings.partnerNickname },
        if (isArabic) "شريكك" else "Partner"
    )
    var inputText by remember { mutableStateOf("") }
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var filterEpochDay by remember { mutableStateOf<Long?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showPlusActions by remember { mutableStateOf(false) }
    var showStickerTray by remember { mutableStateOf(false) }
    var trayTab by remember { mutableIntStateOf(0) }
    var selectedPackFilter by remember { mutableStateOf<String?>(null) }
    var showAddStickerPackDialog by remember { mutableStateOf(false) }
    var newPackName by remember { mutableStateOf("") }
    var newPackEmoji by remember { mutableStateOf("💖") }
    var pendingDeleteCustomPack by remember { mutableStateOf<CustomStickerPack?>(null) }
    var isImportingCustomPack by remember { mutableStateOf(false) }
    val customStickerPacks by CustomStickerPackStore.packsState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val chatInputInteraction = remember { MutableInteractionSource() }
    LaunchedEffect(chatInputInteraction) {
        chatInputInteraction.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release || interaction is PressInteraction.Press) {
                showStickerTray = false
                showPlusActions = false
            }
        }
    }
    var showGifSelfieModal by remember { mutableStateOf(false) }
    var replyingTo by remember { mutableStateOf<ChatMessageEntity?>(null) }
    var editingMessage by remember { mutableStateOf<ChatMessageEntity?>(null) }
    var highlightedMsgId by remember { mutableStateOf<String?>(null) }
    var selectedMessageForMenu by remember { mutableStateOf<ChatMessageEntity?>(null) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedMsgIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }
    var dismissedSuggestionForText by remember { mutableStateOf<String?>(null) }
    var revealedDateMsgIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var playingMsgId by remember { mutableStateOf<String?>(null) }
    var zoomImagePath by remember { mutableStateOf<String?>(null) }
    var zoomImageIsPartner by remember { mutableStateOf(false) }
    var miniProfileIsPartner by remember { mutableStateOf<Boolean?>(null) }
    var showPartnerCallTypeDialog by remember { mutableStateOf(false) }
    var playingVideoPath by remember { mutableStateOf<String?>(null) }
    var playingVideoIsPartner by remember { mutableStateOf(false) }
    var pendingBulkDeleteIsRecall by remember { mutableStateOf<Boolean?>(null) }
    var pendingSingleDeleteAction by remember { mutableStateOf<Pair<ChatMessageEntity, Boolean>?>(null) }
    var draftBatchItems by remember { mutableStateOf<List<DraftChatMediaItem>>(emptyList()) }
    var showBatchComposer by remember { mutableStateOf(false) }
    var activeBatchViewerMsgId by remember { mutableStateOf<String?>(null) }
    var pendingExternalUrl by remember { mutableStateOf<String?>(null) }
    var voiceDragY by remember { mutableFloatStateOf(0f) }
    var cancelZoneActive by remember { mutableStateOf(false) }
    var recordElapsedSec by remember { mutableIntStateOf(0) }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val customPackImagesPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(30)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val packName = newPackName.trim().ifBlank { if (isArabic) "حزمتي" else "My Pack" }
            val packEmoji = newPackEmoji
            isImportingCustomPack = true
            coroutineScope.launch {
                val created = withContext(Dispatchers.IO) {
                    CustomStickerPackStore.createPackFromUris(context, packName, packEmoji, uris)
                }
                isImportingCustomPack = false
                if (created != null) {
                    if (created.id !in settings.enabledStickerPacks) {
                        onToggleStickerPack(created.id)
                    }
                    newPackName = ""
                    showAddStickerPackDialog = false
                    Toast.makeText(
                        context,
                        if (isArabic) "اتضافت حزمة \"${created.name}\" (${created.stickers.size} ملصق) ✓"
                        else "Added pack \"${created.name}\" (${created.stickers.size} stickers) ✓",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(
                        context,
                        if (isArabic) "ملقيناش صور صالحة لإضافة الحزمة" else "No valid sticker images selected",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    val customPackZipPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val packNameOpt = newPackName.trim().takeIf { it.isNotBlank() }
            val packEmoji = newPackEmoji
            isImportingCustomPack = true
            coroutineScope.launch {
                val created = withContext(Dispatchers.IO) {
                    CustomStickerPackStore.importPackFromZipUri(context, uri, packNameOpt, packEmoji)
                }
                isImportingCustomPack = false
                if (created != null) {
                    if (created.id !in settings.enabledStickerPacks) {
                        onToggleStickerPack(created.id)
                    }
                    newPackName = ""
                    showAddStickerPackDialog = false
                    Toast.makeText(
                        context,
                        if (isArabic) "تم استيراد حزمة \"${created.name}\" (${created.stickers.size} ملصق) ✓"
                        else "Imported pack \"${created.name}\" (${created.stickers.size} stickers) ✓",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(
                        context,
                        if (isArabic) "الملف مش حزمة ملصقات صالحة (.zip / .wastickers)" else "Invalid sticker pack file (.zip / .wastickers)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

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

    val openMediaBatchPicker = rememberSafeMultiMediaPicker(
        allowVideo = true,
        maxItems = 12,
        noPickerAppMessage = if (isArabic) "لا يوجد تطبيق معرض لاختيار الصور أو الفيديوهات" else "No gallery app available"
    ) { uris ->
        coroutineScope.launch {
            val copied = uris.mapNotNull { uri ->
                val isVid = ChatMediaBatchUtils.isVideoUri(context, uri)
                val path = onCopyChatDraftMedia(uri, isVid) ?: return@mapNotNull null
                DraftChatMediaItem(
                    id = UUID.randomUUID().toString(),
                    localPath = path,
                    isVideo = isVid
                )
            }
            if (copied.isNotEmpty()) {
                draftBatchItems = draftBatchItems + copied
                showBatchComposer = true
            }
        }
    }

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
    ) { granted ->
        if (granted) {
            Toast.makeText(
                context,
                strings.recordVoiceHint,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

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

    // Continuous typing indicator emitter while text remains in the box
    val isTypingHeartbeatActive = inputText.isNotBlank() && editingMessage == null && p2pState.isVerifiedSession
    LaunchedEffect(isTypingHeartbeatActive) {
        if (isTypingHeartbeatActive) {
            while (isActive) {
                onTypingChanged(true)
                delay(4_000L)
            }
        } else {
            onTypingChanged(false)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onTypingChanged(false)
        }
    }

    LaunchedEffect(isRecordingAudio) {
        if (!isRecordingAudio) {
            recordElapsedSec = 0
            voiceDragY = 0f
            cancelZoneActive = false
            return@LaunchedEffect
        }
        recordElapsedSec = 0
        while (true) {
            delay(1000L)
            recordElapsedSec++
        }
    }

    LaunchedEffect(filteredMessages.size, partnerTyping, imeVisible) {
        if (filteredMessages.isNotEmpty() && searchQuery.isBlank() && filterEpochDay == null) {
            val targetIdx = if (partnerTyping) filteredMessages.size else filteredMessages.lastIndex
            listState.animateScrollToItem(targetIdx)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Chat Top Bar (or Multi-Select Action Bar)
        val partnerAvatarFile = remember(settings.partnerAvatarPath) {
            settings.partnerAvatarPath?.let { File(it) }?.takeIf { it.exists() }
        }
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
                        .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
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
                    val allSelectedFav = selectedMsgIds.isNotEmpty() &&
                        filteredMessages.filter { it.id in selectedMsgIds }.all { it.isFavorite }
                    IconButton(
                        enabled = selectedMsgIds.isNotEmpty(),
                        onClick = {
                            onSetMessagesFavorite(selectedMsgIds, !allSelectedFav)
                            isSelectionMode = false
                            selectedMsgIds = emptySet()
                        },
                        modifier = Modifier.testTag("chat_favorite_selected_btn")
                    ) {
                        Icon(
                            imageVector = if (allSelectedFav) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = if (allSelectedFav) strings.removeFavorite else strings.saveFavorite,
                            tint = if (allSelectedFav) HeartGlow else MaterialTheme.colorScheme.onSurface
                        )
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
                            Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = strings.replyAction)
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
                    .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(
                            width = 2.5.dp,
                            color = if (p2pState.isPartnerOnline) Color(0xFF22C55E) else HeartGlow,
                            shape = CircleShape
                        )
                        .clickable(role = Role.Button) {
                            playSound(AppSoundEffect.TAP)
                            miniProfileIsPartner = true
                        }
                        .testTag("chat_partner_header_avatar"),
                    contentAlignment = Alignment.Center
                ) {
                    if (partnerAvatarFile != null) {
                        AsyncImage(
                            model = partnerAvatarFile,
                            contentDescription = partnerDisplayName,
                            contentScale = ContentScale.Crop,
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

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = partnerDisplayName,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitleText = when {
                        partnerTyping -> strings.typingNowLabel
                        p2pState.isPartnerOnline -> strings.onlineLabel
                        else -> strings.offlineLabel
                    }
                    val subtitleColor = when {
                        partnerTyping -> HeartGlow
                        p2pState.isPartnerOnline -> Color(0xFF16A34A)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (partnerTyping || p2pState.isPartnerOnline) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onOpenFavoritesScreen,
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
                    .pointerInput(Unit) {
                        detectTapGestures {
                            if (showStickerTray || showPlusActions) {
                                showStickerTray = false
                                showPlusActions = false
                            }
                            focusManager.clearFocus()
                        }
                    }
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
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectTapGestures {
                            if (showStickerTray || showPlusActions) {
                                showStickerTray = false
                                showPlusActions = false
                            }
                            focusManager.clearFocus()
                        }
                    },
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(filteredMessages, key = { _, m -> m.id }) { index, msg ->
                    val prevMsg = filteredMessages.getOrNull(index - 1)
                    val isNewDay = prevMsg == null || msg.epochDay != prevMsg.epochDay
                    val showTimeGap = prevMsg != null && msg.epochDay == prevMsg.epochDay && (msg.createdAt - prevMsg.createdAt) >= 5 * 60_000L
                    if (isNewDay) {
                        val dayLabel = remember(msg.epochDay, isArabic) {
                            EpochDayUtils.formatDayHeaderWithWeekday(msg.epochDay, isArabic)
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .testTag("chat_day_separator_${msg.id}")
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                            ) {
                                Text(
                                    text = dayLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                )
                            }
                        }
                    } else if (showTimeGap) {
                        val timeSepLabel = remember(msg.createdAt, isArabic) {
                            EpochDayUtils.formatTime12h(msg.createdAt, isArabic)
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
                                    text = timeSepLabel,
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
                        voiceNoteRecorder = voiceNoteRecorder,
                        isHighlighted = highlightedMsgId == msg.id,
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
                            if (!msg.recalled) {
                                playSound(AppSoundEffect.SWIPE_REPLY)
                                editingMessage = null
                                replyingTo = msg
                            }
                        },
                        onClickReplyQuote = { targetId ->
                            val idx = filteredMessages.indexOfFirst { it.id == targetId }
                            if (idx >= 0) {
                                coroutineScope.launch {
                                    listState.animateScrollToItem(idx)
                                    highlightedMsgId = targetId
                                    delay(1800L)
                                    if (highlightedMsgId == targetId) highlightedMsgId = null
                                }
                            }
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
                        onZoomImage = { path ->
                            playSound(AppSoundEffect.TAP)
                            zoomImageIsPartner = msg.senderId == "PARTNER"
                            zoomImagePath = path
                        },
                        onPlayVideo = { path ->
                            playingVideoIsPartner = msg.senderId == "PARTNER"
                            playingVideoPath = path
                        },
                        onOpenBatchViewer = { batchMsg ->
                            playSound(AppSoundEffect.TAP)
                            activeBatchViewerMsgId = batchMsg.id
                        },
                        onRedialCall = { isVideo ->
                            if (isVideo) onStartVideoCall() else onStartVoiceCall()
                        },
                        onOpenMenu = { selectedMessageForMenu = msg },
                        onLinkClick = { url -> pendingExternalUrl = url }
                    )
                }
                if (partnerTyping) {
                    item(key = "partner_typing_hearts") {
                        TypingHeartsBubble(modifier = Modifier.testTag("partner_typing_hearts_bubble"))
                    }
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

        // Editing Banner
        editingMessage?.let { editing ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .testTag("chat_editing_banner"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        strings.editingMessageHint,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        editing.text,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = {
                    editingMessage = null
                    inputText = ""
                }) {
                    Icon(Icons.Default.Close, contentDescription = strings.cancelBtn)
                }
            }
        }

        // Replying Banner
        if (editingMessage == null) {
            replyingTo?.let { reply ->
                val replySticker = remember(reply.id, reply.stickerId) {
                    reply.stickerId?.takeIf { it.isNotBlank() }?.let { RomanticStickerCatalog.findById(it) }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    if (replySticker != null && !reply.recalled) {
                        AnimatedRomanticStickerView(
                            sticker = replySticker,
                            isArabic = isArabic,
                            size = 38.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isArabic) replySticker.labelAr else replySticker.labelEn,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Text(
                            reply.text.ifBlank { reply.msgType },
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    IconButton(onClick = { replyingTo = null }) {
                        Icon(Icons.Default.Close, contentDescription = strings.cancelBtn)
                    }
                }
            }
        }

        // Slide-up-to-cancel Live Voice Recording Banner & Red Trash Drop Zone
        AnimatedVisibility(visible = isRecordingAudio) {
            Surface(
                color = if (cancelZoneActive) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("voice_recording_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(HeartGlow)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = String.format(Locale.US, "%02d:%02d", recordElapsedSec / 60, recordElapsedSec % 60),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = HeartGlow
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = strings.voiceSlideUpCancelHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (cancelZoneActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (cancelZoneActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                        modifier = Modifier.size(if (cancelZoneActive) 44.dp else 36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = strings.cancelBtn,
                                tint = if (cancelZoneActive) Color.White else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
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
                            draftBatchItems = emptyList()
                            openMediaBatchPicker()
                        },
                        modifier = Modifier.testTag("chat_media_picker_button")
                    ) {
                        Icon(
                            Icons.Default.PhotoLibrary,
                            contentDescription = strings.sendPhotosAndVideosBtn
                        )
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
                    onClick = {
                        playSound(AppSoundEffect.TAP)
                        showPlusActions = !showPlusActions
                    },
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
                    interactionSource = chatInputInteraction,
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused) {
                                showStickerTray = false
                                showPlusActions = false
                            }
                        }
                        .testTag("chat_message_input")
                )

                Spacer(Modifier.width(6.dp))

                if (inputText.isNotBlank()) {
                    IconButton(
                        onClick = {
                            val activeEdit = editingMessage
                            if (activeEdit != null) {
                                onEditMessage(activeEdit.id, inputText.trim())
                                editingMessage = null
                            } else {
                                onSendText(inputText.trim(), replyingTo?.id)
                                replyingTo = null
                            }
                            inputText = ""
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
                    val micGranted = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .offset { IntOffset(0, (voiceDragY * 0.3f).roundToInt()) }
                            .clip(CircleShape)
                            .background(
                                when {
                                    cancelZoneActive -> MaterialTheme.colorScheme.error
                                    isRecordingAudio -> HeartGlow
                                    else -> MaterialTheme.colorScheme.primaryContainer
                                }
                            )
                            .then(
                                if (micGranted) {
                                    Modifier.pointerInput(Unit) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            onToggleVoiceRecord()
                                            voiceDragY = 0f
                                            cancelZoneActive = false
                                            var canceledByGesture = false
                                            val finishedNormally = drag(down.id) { change ->
                                                val dy = change.position.y - change.previousPosition.y
                                                voiceDragY = (voiceDragY + dy).coerceIn(-200f, 10f)
                                                cancelZoneActive = voiceDragY < -85f
                                                change.consume()
                                            }
                                            if (!finishedNormally) {
                                                canceledByGesture = true
                                            }
                                            if (canceledByGesture || cancelZoneActive) {
                                                onCancelVoiceRecord()
                                                Toast.makeText(
                                                    context,
                                                    strings.voiceRecordingCanceledMsg,
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            } else {
                                                onToggleVoiceRecord()
                                            }
                                            voiceDragY = 0f
                                            cancelZoneActive = false
                                        }
                                    }
                                } else {
                                    Modifier.clickable {
                                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            )
                            .testTag("chat_voice_record_button")
                    ) {
                        Icon(
                            if (cancelZoneActive) Icons.Default.Delete
                            else if (isRecordingAudio) Icons.Default.Stop
                            else Icons.Default.Mic,
                            contentDescription = strings.recordVoiceHint,
                            tint = if (isRecordingAudio || cancelZoneActive) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Expandable Stickers, Packs Browser & Favorites Drawer
        LaunchedEffect(Unit) {
            withContext(Dispatchers.IO) {
                RomanticStickerCatalog.ensureLoaded(context)
                CustomStickerPackStore.ensureLoaded(context)
            }
        }
        AnimatedVisibility(visible = showStickerTray) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(312.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                BaynanaTabRow(
                    selectedTabIndex = trayTab,
                    titles = listOf(
                        strings.stickersAndEmojis,
                        strings.favoritesTab,
                        if (isArabic) "الحزم" else "Packs"
                    ),
                    icons = listOf(null, null, Icons.Default.Storefront),
                    onSelectTab = { trayTab = it },
                    applyTopStatusBarInset = false
                )

                when (trayTab) {
                    0 -> {
                        val allLoadedStickers by RomanticStickerCatalog.stickersState.collectAsStateWithLifecycle()
                        var stickerMotionTab by remember { mutableIntStateOf(0) } // 0 = Static, 1 = Animated
                        val enabledAllStickers = remember(
                            settings.enabledStickerPacks,
                            allLoadedStickers
                        ) {
                            RomanticStickerCatalog.stickersForEnabledPacks(settings.enabledStickerPacks)
                        }
                        val enabledCustomPacks = remember(customStickerPacks, settings.enabledStickerPacks) {
                            customStickerPacks.filter { pack -> pack.id in settings.enabledStickerPacks }
                        }
                        val enabledCustomFlat = remember(enabledCustomPacks) {
                            enabledCustomPacks.flatMap { pack ->
                                pack.stickers.map { item -> pack.id to item }
                            }
                        }
                        val staticCustomCount = remember(enabledCustomFlat) {
                            enabledCustomFlat.count { !it.second.isAnimated }
                        }
                        val animatedCustomCount = remember(enabledCustomFlat) {
                            enabledCustomFlat.count { it.second.isAnimated }
                        }
                        val staticStickersCount = remember(enabledAllStickers, staticCustomCount) {
                            enabledAllStickers.count { !it.isAnimatedCategory } + staticCustomCount
                        }
                        val animatedStickersCount = remember(enabledAllStickers, animatedCustomCount) {
                            enabledAllStickers.count { it.isAnimatedCategory } + animatedCustomCount
                        }
                        val enabledStickers = remember(
                            enabledAllStickers,
                            stickerMotionTab,
                            selectedPackFilter
                        ) {
                            enabledAllStickers
                                .filter { it.isAnimatedCategory == (stickerMotionTab == 1) }
                                .filter { selectedPackFilter == null || it.packId == selectedPackFilter }
                        }
                        val filteredCustomStickers = remember(
                            enabledCustomFlat,
                            stickerMotionTab,
                            selectedPackFilter
                        ) {
                            enabledCustomFlat
                                .filter { it.second.isAnimated == (stickerMotionTab == 1) }
                                .filter { selectedPackFilter == null || it.first == selectedPackFilter }
                        }
                        val totalVisibleCount = enabledStickers.size + filteredCustomStickers.size
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = stickerMotionTab == 0,
                                    onClick = {
                                        stickerMotionTab = 0
                                        selectedPackFilter = null
                                    },
                                    label = {
                                        Text("${strings.staticStickersTab} ($staticStickersCount)")
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("chat_sticker_static_tab")
                                )
                                FilterChip(
                                    selected = stickerMotionTab == 1,
                                    onClick = {
                                        stickerMotionTab = 1
                                        selectedPackFilter = null
                                    },
                                    label = {
                                        Text("${strings.animatedStickersTab} ($animatedStickersCount)")
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("chat_sticker_animated_tab")
                                )
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                item {
                                    FilterChip(
                                        selected = selectedPackFilter == null,
                                        onClick = { selectedPackFilter = null },
                                        label = {
                                            Text(
                                                if (isArabic) "الكل ($totalVisibleCount)"
                                                else "All ($totalVisibleCount)"
                                            )
                                        }
                                    )
                                }
                                items(
                                    RomanticStickerCatalog.stickerPacks.filter { pack ->
                                        pack.id in settings.enabledStickerPacks &&
                                            enabledAllStickers.any { it.packId == pack.id && it.isAnimatedCategory == (stickerMotionTab == 1) }
                                    },
                                    key = { "builtin_${it.id}" }
                                ) { pack ->
                                    FilterChip(
                                        selected = selectedPackFilter == pack.id,
                                        onClick = { selectedPackFilter = pack.id },
                                        label = { Text("${pack.badgeEmoji} ${if (isArabic) pack.titleAr else pack.titleEn}") }
                                    )
                                }
                                items(
                                    enabledCustomPacks.filter { pack ->
                                        pack.stickers.any { it.isAnimated == (stickerMotionTab == 1) }
                                    },
                                    key = { "custom_${it.id}" }
                                ) { pack ->
                                    FilterChip(
                                        selected = selectedPackFilter == pack.id,
                                        onClick = { selectedPackFilter = pack.id },
                                        label = { Text("${pack.badgeEmoji} ${pack.name}") }
                                    )
                                }
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 86.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_sticker_grid")
                            ) {
                                items(enabledStickers, key = { it.id }) { sticker ->
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                                            .clickable {
                                                onSendSticker(sticker)
                                                showStickerTray = false
                                            }
                                            .padding(4.dp)
                                            .testTag("sticker_item_${sticker.id}")
                                    ) {
                                        AnimatedRomanticStickerView(
                                            sticker = sticker,
                                            isArabic = isArabic,
                                            size = 78.dp
                                        )
                                    }
                                }
                                items(filteredCustomStickers, key = { "cs_${it.first}_${it.second.id}" }) { (_, item: CustomStickerItem) ->
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                                            .clickable {
                                                val f = File(item.filePath)
                                                if (f.exists()) {
                                                    onSendPhoto(Uri.fromFile(f))
                                                }
                                                showStickerTray = false
                                            }
                                            .padding(4.dp)
                                            .testTag("custom_sticker_item_${item.id}")
                                    ) {
                                        AsyncImage(
                                            model = File(item.filePath),
                                            contentDescription = item.label,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .size(78.dp)
                                                .clip(RoundedCornerShape(12.dp))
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
                            item(key = "add_custom_sticker_pack_card") {
                                Button(
                                    onClick = {
                                        playSound(AppSoundEffect.TAP)
                                        showAddStickerPackDialog = true
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_add_custom_sticker_pack_btn")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (isArabic) "إضافة حزمة ملصقات" else "Add Sticker Pack")
                                }
                            }
                            items(customStickerPacks, key = { "custom_pack_${it.id}" }) { pack ->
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
                                            Text(pack.name, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                if (isArabic) "${pack.stickers.size} ملصق مخصص"
                                                else "${pack.stickers.size} custom stickers",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = { pendingDeleteCustomPack = pack },
                                            modifier = Modifier.testTag("delete_custom_pack_${pack.id}")
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = strings.deleteBtn,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                        Switch(
                                            checked = enabled,
                                            onCheckedChange = { onToggleStickerPack(pack.id) }
                                        )
                                    }
                                }
                            }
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
                                        Text(
                                            text = if (isArabic) pack.titleAr else pack.titleEn,
                                            style = MaterialTheme.typography.titleSmall,
                                            modifier = Modifier.weight(1f)
                                        )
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

    if (showAddStickerPackDialog) {
        val badgeOptions = listOf("💖", "🧸", "🐰", "🐱", "😂", "✨", "🔥", "📦")
        AlertDialog(
            onDismissRequest = { if (!isImportingCustomPack) showAddStickerPackDialog = false },
            title = { Text(if (isArabic) "إضافة حزمة ملصقات" else "Add Sticker Pack") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = newPackName,
                        onValueChange = { newPackName = it.take(40) },
                        label = { Text(if (isArabic) "اسم الحزمة" else "Pack Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_pack_name_input")
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(badgeOptions) { em ->
                            FilterChip(
                                selected = newPackEmoji == em,
                                onClick = { newPackEmoji = em },
                                label = { Text(em) }
                            )
                        }
                    }
                    Button(
                        enabled = !isImportingCustomPack,
                        onClick = {
                            customPackImagesPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("custom_pack_pick_images_btn")
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (isArabic) "اختيار صور / GIF / WebP"
                            else "Pick Images / GIF / WebP"
                        )
                    }
                    TextButton(
                        enabled = !isImportingCustomPack,
                        onClick = {
                            customPackZipPicker.launch(
                                arrayOf("application/zip", "application/octet-stream", "*/*")
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("custom_pack_import_zip_btn")
                    ) {
                        Icon(Icons.Default.AttachFile, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (isArabic) "استيراد حزمة (.zip / .wastickers)"
                            else "Import Pack (.zip / .wastickers)"
                        )
                    }
                    if (isImportingCustomPack) {
                        Text(
                            if (isArabic) "جاري تجهيز الحزمة..." else "Preparing sticker pack...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = { if (!isImportingCustomPack) showAddStickerPackDialog = false }
                )
            }
        )
    }

    pendingDeleteCustomPack?.let { packToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteCustomPack = null },
            title = { Text(if (isArabic) "حذف الحزمة؟" else "Delete Pack?") },
            text = {
                Text(
                    if (isArabic) "عايز تحذف حزمة \"${packToDelete.name}\" بالكامل؟"
                    else "Delete custom pack \"${packToDelete.name}\"?"
                )
            },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.deleteBtn,
                    onClick = {
                        coroutineScope.launch {
                            withContext(Dispatchers.IO) {
                                CustomStickerPackStore.deletePack(context, packToDelete.id)
                            }
                            if (selectedPackFilter == packToDelete.id) {
                                selectedPackFilter = null
                            }
                            pendingDeleteCustomPack = null
                        }
                    }
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = { pendingDeleteCustomPack = null }
                )
            }
        )
    }


    if (showDatePicker) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.saveBtn,
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            filterEpochDay = EpochDayUtils.datePickerMillisToEpochDay(millis)
                        }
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
                                showBulkDeleteDialog = false
                                pendingBulkDeleteIsRecall = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.recallForBoth)
                        }
                    }
                    TextButton(
                        onClick = {
                            showBulkDeleteDialog = false
                            pendingBulkDeleteIsRecall = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.deleteForMe, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = { showBulkDeleteDialog = false }
                )
            }
        )
    }

    pendingBulkDeleteIsRecall?.let { isRecall ->
        val selectedList = filteredMessages.filter { it.id in selectedMsgIds }
        AlertDialog(
            onDismissRequest = { pendingBulkDeleteIsRecall = null },
            title = { Text(strings.deleteConfirmTitle) },
            text = { Text(strings.deleteBatchConfirmBody) },
            confirmButton = {
                EqualWidthDialogActionRow(
                    cancelText = strings.cancelBtn,
                    confirmText = strings.deleteBtn,
                    confirmColors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    onCancel = { pendingBulkDeleteIsRecall = null },
                    onConfirm = {
                        if (isRecall) {
                            selectedList.filter { it.senderId == "ME" && !it.recalled }
                                .forEach { onRecallMessage(it.id) }
                        } else {
                            selectedList.forEach { onDeleteLocal(it.id) }
                        }
                        pendingBulkDeleteIsRecall = null
                        isSelectionMode = false
                        selectedMsgIds = emptySet()
                    }
                )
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
                                editingMessage = null
                                replyingTo = msg
                                selectedMessageForMenu = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.replyAction)
                        }
                        if (msg.senderId == "ME" && msg.msgType == "TEXT") {
                            TextButton(
                                onClick = {
                                    replyingTo = null
                                    editingMessage = msg
                                    inputText = msg.text
                                    selectedMessageForMenu = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("chat_menu_edit_message_btn")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(strings.editAction)
                            }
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
                                selectedMessageForMenu = null
                                pendingSingleDeleteAction = msg to true
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.recallForBoth)
                        }
                    }
                    TextButton(
                        onClick = {
                            selectedMessageForMenu = null
                            pendingSingleDeleteAction = msg to false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.deleteForMe, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                CircularCancelButton(
                    text = strings.closeBtn,
                    onClick = { selectedMessageForMenu = null }
                )
            }
        )
    }

    pendingSingleDeleteAction?.let { (targetMsg, isRecall) ->
        AlertDialog(
            onDismissRequest = { pendingSingleDeleteAction = null },
            title = { Text(strings.deleteConfirmTitle) },
            text = { Text(strings.deleteMessageConfirmBody) },
            confirmButton = {
                EqualWidthDialogActionRow(
                    cancelText = strings.cancelBtn,
                    confirmText = strings.deleteBtn,
                    confirmColors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    onCancel = { pendingSingleDeleteAction = null },
                    onConfirm = {
                        if (isRecall) onRecallMessage(targetMsg.id)
                        else onDeleteLocal(targetMsg.id)
                        pendingSingleDeleteAction = null
                    }
                )
            }
        )
    }

    pendingExternalUrl?.let { targetUrl ->
        AlertDialog(
            onDismissRequest = { pendingExternalUrl = null },
            title = { Text(strings.openExternalLinkTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.openExternalLinkWarning, style = MaterialTheme.typography.bodyMedium)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = targetUrl,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                EqualWidthDialogActionRow(
                    cancelText = strings.cancelBtn,
                    confirmText = strings.openInBrowserBtn,
                    onCancel = { pendingExternalUrl = null },
                    onConfirm = {
                        val normalized = normalizeExternalChatUrl(targetUrl)
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        }
                        pendingExternalUrl = null
                    },
                    confirmTag = "chat_confirm_open_link_btn"
                )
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
                ownerName = if (zoomImageIsPartner) partnerDisplayName else myDisplayName,
                onOwnerClick = { miniProfileIsPartner = zoomImageIsPartner },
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
        val file = File(path)
        if (file.exists()) {
            VideoPlayerDialog(
                videoModel = file,
                ownerName = if (playingVideoIsPartner) partnerDisplayName else myDisplayName,
                onOwnerClick = { miniProfileIsPartner = playingVideoIsPartner },
                closeText = strings.closeBtn,
                onDismiss = { playingVideoPath = null }
            )
        }
    }

    if (showBatchComposer && draftBatchItems.isNotEmpty()) {
        BatchMediaComposerDialog(
            strings = strings,
            isArabic = isArabic,
            items = draftBatchItems,
            onUpdatePhotoPath = { itemId, newPath ->
                draftBatchItems = draftBatchItems.map { item ->
                    if (item.id == itemId) item.copy(localPath = newPath) else item
                }
            },
            onRemoveItem = { itemId ->
                val remaining = draftBatchItems.filterNot { it.id == itemId }
                draftBatchItems = remaining
                if (remaining.isEmpty()) showBatchComposer = false
            },
            onAddMore = {
                openMediaBatchPicker()
            },
            onPreviewVideo = { path ->
                playingVideoIsPartner = false
                playingVideoPath = path
            },
            onSend = { caption ->
                onSendMediaBatch(
                    draftBatchItems.map { it.localPath to it.isVideo },
                    caption,
                    replyingTo?.id
                )
                replyingTo = null
                draftBatchItems = emptyList()
                showBatchComposer = false
            },
            onDismiss = {
                draftBatchItems = emptyList()
                showBatchComposer = false
            }
        )
    }

    val activeBatchMessage = remember(activeBatchViewerMsgId, messages) {
        activeBatchViewerMsgId?.let { targetId ->
            messages.firstOrNull { it.id == targetId && !it.recalled }
        }
    }
    LaunchedEffect(activeBatchViewerMsgId, activeBatchMessage) {
        if (activeBatchViewerMsgId != null && activeBatchMessage == null) {
            activeBatchViewerMsgId = null
        }
    }
    if (activeBatchMessage != null) {
        BatchMediaViewerDialog(
            strings = strings,
            isArabic = isArabic,
            msg = activeBatchMessage,
            onOpenPhoto = { path ->
                playSound(AppSoundEffect.TAP)
                zoomImageIsPartner = activeBatchMessage.senderId == "PARTNER"
                zoomImagePath = path
            },
            onOpenVideo = { path ->
                playingVideoIsPartner = activeBatchMessage.senderId == "PARTNER"
                playingVideoPath = path
            },
            onDeleteSelectedItems = { ids ->
                onDeleteBatchMediaItems(activeBatchMessage.id, ids)
            },
            onDismiss = { activeBatchViewerMsgId = null }
        )
    }

    miniProfileIsPartner?.let { isPartnerTarget ->
        val isDay = EpochDayUtils.isDaytimeLocalHour()
        if (isPartnerTarget) {
            val localizedLoc = remember(settings.partnerLocationLabel, p2pState.isPartnerOnline, isArabic, strings) {
                if (settings.partnerLocationLabel.isBlank()) {
                    if (p2pState.isPartnerOnline) strings.e2eeVerifiedBadge else strings.partnerOfflineNotice
                } else {
                    EgyptLocationsCatalog.localizeLocationLabel(settings.partnerLocationLabel, isArabic = isArabic)
                }
            }
            MiniProfilePopupDialog(
                name = partnerDisplayName,
                avatarPath = settings.partnerAvatarPath,
                age = settings.partnerAge,
                birthdayEpochDay = settings.partnerBirthdayEpochDay,
                birthdayText = settings.partnerBirthdayEpochDay?.let { EpochDayUtils.formatEpochDayUtc(it) },
                locationText = localizedLoc,
                weatherEmoji = weatherToEmoji(settings.partnerWeather),
                tempText = formatDetailedWeatherTemp(
                    settings.partnerWeatherTempC,
                    settings.partnerWeatherMaxC,
                    settings.partnerWeatherMinC,
                    settings.temperatureUnit,
                    isDay,
                    isArabic
                ),
                conditionText = EgyptLocationsCatalog.localizeWeatherCondition(settings.partnerWeatherCondition, isArabic),
                statusMessage = settings.partnerStatusMessage,
                statusEmoji = settings.partnerStatusEmoji,
                gender = settings.partnerGender,
                isPartner = true,
                isPartnerOnline = p2pState.isPartnerOnline,
                isArabic = isArabic,
                strings = strings,
                onTapPhotoZoom = {
                    settings.partnerAvatarPath?.let { path ->
                        if (File(path).exists()) {
                            miniProfileIsPartner = null
                            zoomImageIsPartner = true
                            zoomImagePath = path
                        }
                    }
                },
                onPrimaryAction = {
                    miniProfileIsPartner = null
                    showPartnerCallTypeDialog = true
                },
                onDismiss = { miniProfileIsPartner = null }
            )
        } else {
            val localizedLoc = remember(settings.myLocationLabel, settings.myCity, settings.myGovernorate, isArabic) {
                val raw = settings.myLocationLabel.ifBlank {
                    listOf(settings.myCity, settings.myGovernorate).filter { it.isNotBlank() }.joinToString(", ")
                }
                EgyptLocationsCatalog.localizeLocationLabel(raw, settings.myGovernorate, settings.myCity, isArabic)
            }
            MiniProfilePopupDialog(
                name = myDisplayName,
                avatarPath = settings.myAvatarPath,
                age = settings.myAge,
                birthdayEpochDay = settings.myBirthdayEpochDay,
                birthdayText = settings.myBirthdayEpochDay?.let { EpochDayUtils.formatEpochDayUtc(it) },
                locationText = localizedLoc,
                weatherEmoji = weatherToEmoji(settings.myWeather),
                tempText = formatDetailedWeatherTemp(
                    settings.myWeatherTempC,
                    settings.myWeatherMaxC,
                    settings.myWeatherMinC,
                    settings.temperatureUnit,
                    isDay,
                    isArabic
                ),
                conditionText = EgyptLocationsCatalog.localizeWeatherCondition(settings.myWeatherCondition, isArabic),
                statusMessage = settings.myStatusMessage,
                statusEmoji = settings.myStatusEmoji,
                gender = settings.myGender,
                isPartner = false,
                isPartnerOnline = true,
                isArabic = isArabic,
                strings = strings,
                onTapPhotoZoom = {
                    settings.myAvatarPath?.let { path ->
                        if (File(path).exists()) {
                            miniProfileIsPartner = null
                            zoomImageIsPartner = false
                            zoomImagePath = path
                        }
                    }
                },
                onPrimaryAction = {
                    playSound(AppSoundEffect.TAP)
                    miniProfileIsPartner = null
                },
                onDismiss = { miniProfileIsPartner = null }
            )
        }
    }

    if (showPartnerCallTypeDialog) {
        AlertDialog(
            onDismissRequest = { showPartnerCallTypeDialog = false },
            title = { Text(strings.chooseCallTypeTitle) },
            text = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            playSound(AppSoundEffect.TAP)
                            showPartnerCallTypeDialog = false
                            onStartVoiceCall()
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            strings.callVoiceAnsweredLabel,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = {
                            playSound(AppSoundEffect.TAP)
                            showPartnerCallTypeDialog = false
                            onStartVideoCall()
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            strings.videoCallBtn,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = { showPartnerCallTypeDialog = false }
                )
            }
        )
    }
}

@Composable
private fun TypingHeartsBubble(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "typing_hearts")
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 6.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.padding(vertical = 2.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(3) { idx ->
                    val scale by transition.animateFloat(
                        initialValue = 0.72f,
                        targetValue = 1.18f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(520, delayMillis = idx * 160),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "heart_pulse_$idx"
                    )
                    Canvas(
                        modifier = Modifier
                            .size(15.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                    ) {
                        val path = buildBaynanaLogoHeartPath(size.width, size.height)
                        drawPath(path = path, color = HeartGlow)
                    }
                }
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
    voiceNoteRecorder: VoiceNoteRecorder,
    isHighlighted: Boolean,
    showDate: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onSwipeReply: () -> Unit,
    onClickReplyQuote: (String) -> Unit,
    onToggleDate: () -> Unit,
    onPlayAudio: (String) -> Unit,
    onZoomImage: (String) -> Unit,
    onPlayVideo: (String) -> Unit,
    onOpenBatchViewer: (ChatMessageEntity) -> Unit,
    onRedialCall: (Boolean) -> Unit,
    onOpenMenu: () -> Unit,
    onLinkClick: (String) -> Unit = {}
) {
    val isMe = msg.senderId == "ME"
    val timeText = remember(msg.createdAt, isArabic) {
        EpochDayUtils.formatDateTime12h(msg.createdAt, isArabic)
    }
    var swipeOffsetX by remember(msg.id) { mutableFloatStateOf(0f) }

    val targetContainerColor = when {
        isHighlighted -> HeartGlow.copy(alpha = 0.26f)
        isSelected -> MaterialTheme.colorScheme.secondaryContainer
        isMe -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val bubbleContainerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = tween(250),
        label = "bubble_bg_anim"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .absoluteOffset { IntOffset(swipeOffsetX.roundToInt(), 0) }
            .pointerInput(msg.id, msg.recalled, isSelectionMode) {
                if (!msg.recalled && !isSelectionMode) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (swipeOffsetX > 60f) onSwipeReply()
                            swipeOffsetX = 0f
                        },
                        onDragCancel = { swipeOffsetX = 0f }
                    ) { _, dragAmount ->
                        swipeOffsetX = (swipeOffsetX + dragAmount).coerceIn(0f, 110f)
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
        if (isMe && !isSelectionMode && !msg.recalled) {
            IconButton(
                onClick = onOpenMenu,
                modifier = Modifier.testTag("chat_bubble_menu_btn_${msg.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Menu",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
            }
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
                    AnimatedRomanticStickerView(
                        sticker = sticker,
                        isArabic = isArabic,
                        size = if (sticker.assetPathAr != null || sticker.assetPathEn != null) 136.dp else 94.dp
                    )
                }
            } else {
                Card(
                    modifier = Modifier
                        .widthIn(max = 288.dp)
                        .then(
                            if (isHighlighted) {
                                Modifier.border(2.dp, HeartGlow, RoundedCornerShape(20.dp))
                            } else Modifier
                        )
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
                    colors = CardDefaults.cardColors(containerColor = bubbleContainerColor)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        if (!msg.recalled && replyTarget != null) {
                            val quotedSticker = remember(replyTarget.id, replyTarget.stickerId) {
                                replyTarget.stickerId?.takeIf { it.isNotBlank() }?.let { RomanticStickerCatalog.findById(it) }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onClickReplyQuote(replyTarget.id) }
                                    .testTag("chat_reply_quote_${msg.id}")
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
                                    if (!replyTarget.recalled && quotedSticker != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.padding(top = 2.dp)
                                        ) {
                                            AnimatedRomanticStickerView(
                                                sticker = quotedSticker,
                                                isArabic = isArabic,
                                                size = 44.dp
                                            )
                                            Text(
                                                text = if (isArabic) quotedSticker.labelAr else quotedSticker.labelEn,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    } else {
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
                        }
                        if (msg.recalled) {
                            Text(
                                text = strings.recalledPlaceholder,
                                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (msg.msgType == "MEDIA_BATCH") {
                            val batchItems = remember(msg.mediaItemsJson) {
                                ChatMediaBatchUtils.parseAttachments(msg.mediaItemsJson)
                            }
                            if (batchItems.isNotEmpty()) {
                                val visibleCount = minOf(batchItems.size, 4)
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .combinedClickable(
                                            onClick = {
                                                onToggleDate()
                                                if (!isSelectionMode) onOpenBatchViewer(msg)
                                            },
                                            onLongClick = onOpenMenu
                                        )
                                        .testTag("chat_media_batch_${msg.id}")
                                ) {
                                    val rows = (visibleCount + 1) / 2
                                    for (r in 0 until rows) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            for (c in 0 until 2) {
                                                val idx = r * 2 + c
                                                if (idx < visibleCount) {
                                                    val att = batchItems[idx]
                                                    val overflow = idx == 3 && batchItems.size > 4
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(if (visibleCount <= 2) 136.dp else 102.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(Color.Black.copy(alpha = 0.08f))
                                                    ) {
                                                        AsyncImage(
                                                            model = File(att.localPath),
                                                            contentDescription = att.mediaName,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                        if (att.isVideo) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .align(Alignment.Center)
                                                                    .size(34.dp)
                                                                    .clip(CircleShape)
                                                                    .background(Color.Black.copy(alpha = 0.58f)),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Icon(
                                                                    Icons.Default.PlayArrow,
                                                                    contentDescription = null,
                                                                    tint = Color.White,
                                                                    modifier = Modifier.size(20.dp)
                                                                )
                                                            }
                                                        }
                                                        if (overflow) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .background(Color.Black.copy(alpha = 0.55f)),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Text(
                                                                    text = "+${batchItems.size - 4}",
                                                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                                                    color = Color.White
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (msg.text.isNotBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    ClickableChatText(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyLarge,
                                        onLinkClick = onLinkClick
                                    )
                                }
                            } else if (msg.text.isNotBlank()) {
                                ClickableChatText(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyLarge,
                                    onLinkClick = onLinkClick
                                )
                            }
                        } else if ((msg.msgType == "IMAGE" || msg.msgType == "GIF_SELFIE") && !msg.localFilePath.isNullOrBlank()) {
                            AsyncImage(
                                model = File(msg.localFilePath),
                                contentDescription = msg.mediaName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(175.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .combinedClickable(
                                        onClick = {
                                            onToggleDate()
                                            if (!isSelectionMode) onZoomImage(msg.localFilePath)
                                        },
                                        onLongClick = onOpenMenu
                                    )
                            )
                            if (msg.msgType == "GIF_SELFIE") {
                                Spacer(Modifier.height(4.dp))
                                Text("GIF • ${msg.text}", style = MaterialTheme.typography.labelSmall)
                            } else if (msg.text.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                ClickableChatText(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyLarge,
                                    onLinkClick = onLinkClick
                                )
                            }
                        } else if (msg.msgType == "VIDEO" && !msg.localFilePath.isNullOrBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f))
                                    .combinedClickable(
                                        onClick = {
                                            onToggleDate()
                                            if (!isSelectionMode) onPlayVideo(msg.localFilePath)
                                        },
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
                            if (msg.text.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                ClickableChatText(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyLarge,
                                    onLinkClick = onLinkClick
                                )
                            }
                        } else if (msg.msgType == "AUDIO" && !msg.localFilePath.isNullOrBlank()) {
                            VoiceAudioBubble(
                                filePath = msg.localFilePath,
                                isPlaying = isPlayingAudio,
                                voiceNoteRecorder = voiceNoteRecorder,
                                onTogglePlay = { onPlayAudio(msg.localFilePath) }
                            )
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
                            ClickableChatText(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyLarge,
                                onLinkClick = onLinkClick
                            )
                            if (msg.isEdited) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = strings.editedLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("chat_edited_badge_${msg.id}")
                                )
                            }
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
        if (!isMe && !isSelectionMode && !msg.recalled) {
            IconButton(
                onClick = onOpenMenu,
                modifier = Modifier.testTag("chat_bubble_menu_btn_${msg.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Menu",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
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
private fun VoiceAudioBubble(
    filePath: String,
    isPlaying: Boolean,
    voiceNoteRecorder: VoiceNoteRecorder,
    onTogglePlay: () -> Unit
) {
    val metaDurationMs by produceState(initialValue = 0L, key1 = filePath) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(filePath)
                val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                retriever.release()
                durStr?.toLongOrNull() ?: 0L
            }.getOrDefault(0L)
        }
    }

    var currentMs by remember(filePath) { mutableLongStateOf(0L) }
    var totalMs by remember(filePath, metaDurationMs) { mutableLongStateOf(metaDurationMs) }
    var isFastSpeed by remember(filePath) { mutableStateOf(false) }

    LaunchedEffect(isPlaying, metaDurationMs) {
        if (!isPlaying) {
            currentMs = 0L
            isFastSpeed = false
            totalMs = metaDurationMs
            return@LaunchedEffect
        }
        while (true) {
            val dur = voiceNoteRecorder.getDurationMs().toLong()
            if (dur > 0L) totalMs = dur
            currentMs = voiceNoteRecorder.getCurrentPositionMs().toLong().coerceAtLeast(0L)
            delay(100L)
        }
    }

    val progress = if (totalMs > 0L) (currentMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f
    val displaySec = ((if (isPlaying) currentMs else totalMs) / 1000L).coerceAtLeast(0L)
    val timeLabel = remember(displaySec) {
        String.format(Locale.US, "%02d:%02d", displaySec / 60L, displaySec % 60L)
    }

    Column(modifier = Modifier.widthIn(min = 210.dp, max = 268.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            ) {
                Icon(
                    if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = "Play voice note",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
            Slider(
                value = progress,
                onValueChange = { frac ->
                    if (isPlaying && totalMs > 0L) {
                        val target = (frac * totalMs).toInt()
                        voiceNoteRecorder.seekTo(target)
                        currentMs = target.toLong()
                    }
                },
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 2.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                modifier = Modifier.clickable(enabled = isPlaying && totalMs > 0L) {
                    val target = (currentMs - 5000L).coerceAtLeast(0L).toInt()
                    voiceNoteRecorder.seekTo(target)
                    currentMs = target.toLong()
                }
            ) {
                Text(
                    text = "-5s",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                modifier = Modifier.clickable(enabled = isPlaying && totalMs > 0L) {
                    val target = (currentMs + 5000L).coerceAtMost(totalMs).toInt()
                    voiceNoteRecorder.seekTo(target)
                    currentMs = target.toLong()
                }
            ) {
                Text(
                    text = "+5s",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isFastSpeed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                modifier = Modifier.pointerInput(isPlaying) {
                    detectTapGestures(
                        onPress = {
                            if (isPlaying) {
                                isFastSpeed = true
                                voiceNoteRecorder.setPlaybackSpeed(2f)
                                tryAwaitRelease()
                                isFastSpeed = false
                                voiceNoteRecorder.setPlaybackSpeed(1f)
                            }
                        }
                    )
                }
            ) {
                Text(
                    text = "2x",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isFastSpeed) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun MessageStatusHearts(status: String) {
    val grayTint = Color(0xFF9CA3AF)
    val tint = if (status == "READ") HeartGlow else grayTint
    val isDouble = status == "READ" || status == "DELIVERED"
    val desc = when (status) {
        "READ" -> "READ"
        "DELIVERED" -> "DELIVERED"
        else -> "SENT"
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .semantics { contentDescription = desc }
            .testTag("message_status_hearts")
    ) {
        if (isDouble) {
            Canvas(modifier = Modifier.size(width = 21.dp, height = 13.dp)) {
                val heartW = 13.dp.toPx()
                val heartH = size.height
                val leftPath = buildBaynanaLogoHeartPath(heartW, heartH)
                drawPath(path = leftPath, color = tint)
                val rightPath = buildBaynanaLogoHeartPath(heartW, heartH)
                rightPath.translate(Offset(size.width - heartW, 0f))
                drawPath(path = rightPath, color = tint)
            }
        } else {
            Canvas(modifier = Modifier.size(width = 13.dp, height = 13.dp)) {
                val path = buildBaynanaLogoHeartPath(size.width, size.height)
                drawPath(path = path, color = tint)
            }
        }
    }
}

@Composable
private fun BatchMediaComposerDialog(
    strings: AppStrings,
    isArabic: Boolean,
    items: List<DraftChatMediaItem>,
    onUpdatePhotoPath: (String, String) -> Unit,
    onRemoveItem: (String) -> Unit,
    onAddMore: () -> Unit,
    onPreviewVideo: (String) -> Unit,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var caption by remember { mutableStateOf("") }
    var editingItem by remember { mutableStateOf<DraftChatMediaItem?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ImmersiveDialogWindowEffect()
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
            ) {
                Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("batch_composer_close_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = strings.closeBtn)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.batchMediaComposerTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${items.size} • ${if (isArabic) "اضغط على أي صورة للتعديل" else "Tap any photo to edit"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = onAddMore,
                            modifier = Modifier.testTag("batch_composer_add_more_btn")
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.addMoreMediaBtn)
                        }
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    items(items, key = { it.id }) { item ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable {
                                    if (item.isVideo) onPreviewVideo(item.localPath)
                                    else editingItem = item
                                }
                                .testTag("batch_draft_item_${item.id}")
                        ) {
                            AsyncImage(
                                model = File(item.localPath),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (item.isVideo) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.6f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.Black.copy(alpha = 0.58f),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = strings.editPhotoBtn,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = strings.editPhotoBtn,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { onRemoveItem(item.id) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.6f))
                                    .testTag("batch_draft_remove_${item.id}")
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = strings.deleteBtn,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = caption,
                            onValueChange = { caption = it },
                            placeholder = { Text(strings.batchCaptionHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            maxLines = 3,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("batch_composer_caption_input")
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(
                            onClick = { onSend(caption) },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .testTag("batch_composer_send_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = strings.sendBtn,
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
        }
    }

    editingItem?.let { target ->
        PhotoEditorDialog(
            imageUri = Uri.fromFile(File(target.localPath)),
            isArabic = isArabic,
            saveText = strings.saveBtn,
            cancelText = strings.cancelBtn,
            onSavedEditedPath = { editedPath ->
                onUpdatePhotoPath(target.id, editedPath)
                editingItem = null
            },
            onDismiss = { editingItem = null }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BatchMediaViewerDialog(
    strings: AppStrings,
    isArabic: Boolean,
    msg: ChatMessageEntity,
    onOpenPhoto: (String) -> Unit,
    onOpenVideo: (String) -> Unit,
    onDeleteSelectedItems: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val attachments = remember(msg.mediaItemsJson) {
        ChatMediaBatchUtils.parseAttachments(msg.mediaItemsJson)
    }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(selectedIds, selectionMode) {
        if (selectionMode && selectedIds.isEmpty()) {
            selectionMode = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ImmersiveDialogWindowEffect()
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
            ) {
                Surface(
                    tonalElevation = 4.dp,
                    color = if (selectionMode) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (selectionMode) {
                                    selectionMode = false
                                    selectedIds = emptySet()
                                } else {
                                    onDismiss()
                                }
                            },
                            modifier = Modifier.testTag("batch_viewer_close_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = strings.closeBtn)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (selectionMode) {
                                    "${selectedIds.size}"
                                } else {
                                    "${strings.batchMediaViewerTitle} (${attachments.size})"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!selectionMode) {
                                Text(
                                    text = strings.longPressToSelectHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (selectionMode) {
                            TextButton(
                                onClick = {
                                    selectedIds = if (selectedIds.size == attachments.size && attachments.isNotEmpty()) {
                                        emptySet()
                                    } else {
                                        attachments.map { it.id }.toSet()
                                    }
                                },
                                modifier = Modifier.testTag("batch_viewer_select_all_btn")
                            ) {
                                Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.selectAllAction)
                            }
                            IconButton(
                                enabled = selectedIds.isNotEmpty(),
                                onClick = { showDeleteConfirm = true },
                                modifier = Modifier.testTag("batch_viewer_delete_btn")
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = strings.deleteSelectedBtn,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                LazyColumn(
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    items(attachments, key = { it.id }) { att ->
                        val isSelected = att.id in selectedIds
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .then(
                                    if (isSelected) {
                                        Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp))
                                    } else Modifier
                                )
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .combinedClickable(
                                    onClick = {
                                        if (selectionMode) {
                                            selectedIds = if (isSelected) selectedIds - att.id else selectedIds + att.id
                                        } else if (att.isVideo) {
                                            onOpenVideo(att.localPath)
                                        } else {
                                            onOpenPhoto(att.localPath)
                                        }
                                    },
                                    onLongClick = {
                                        selectionMode = true
                                        selectedIds = if (isSelected) selectedIds - att.id else selectedIds + att.id
                                    }
                                )
                                .testTag("batch_viewer_item_${att.id}")
                        ) {
                            AsyncImage(
                                model = File(att.localPath),
                                contentDescription = att.mediaName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 240.dp, max = 380.dp)
                            )
                            if (att.isVideo) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.62f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = strings.sendVideoBtn,
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            if (selectionMode) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                                            else Color.Black.copy(alpha = 0.14f)
                                        )
                                )
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = {
                                        selectedIds = if (isSelected) selectedIds - att.id else selectedIds + att.id
                                    },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                )
                            }
                        }
                    }
                    if (msg.text.isNotBlank()) {
                        item(key = "batch_viewer_caption") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = EpochDayUtils.formatDateTime12h(msg.createdAt, isArabic),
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

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(strings.deleteConfirmTitle) },
            text = { Text(strings.deleteBatchConfirmBody) },
            confirmButton = {
                EqualWidthDialogActionRow(
                    cancelText = strings.cancelBtn,
                    confirmText = strings.deleteBtn,
                    confirmColors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    onCancel = { showDeleteConfirm = false },
                    onConfirm = {
                        val toDelete = selectedIds
                        showDeleteConfirm = false
                        selectionMode = false
                        selectedIds = emptySet()
                        onDeleteSelectedItems(toDelete)
                    },
                    confirmTag = "confirm_delete_batch_items_btn"
                )
            }
        )
    }
}

internal val CHAT_URL_REGEX = Regex("""(https?://[^\s<>"']+|www\.[^\s<>"']+)""", RegexOption.IGNORE_CASE)

internal fun extractChatUrlRanges(text: String): List<Triple<IntRange, String, String>> {
    return CHAT_URL_REGEX.findAll(text).mapNotNull { m ->
        val trimmed = m.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}')
        if (trimmed.isBlank()) return@mapNotNull null
        val start = m.range.first
        val end = start + trimmed.length - 1
        Triple(start..end, trimmed, normalizeExternalChatUrl(trimmed))
    }.toList()
}

internal fun normalizeExternalChatUrl(rawUrl: String): String {
    val clean = rawUrl.trim()
    return if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
        clean
    } else {
        "https://$clean"
    }
}

@Composable
private fun ClickableChatText(
    text: String,
    style: TextStyle,
    onLinkClick: (String) -> Unit
) {
    val ranges = remember(text) { extractChatUrlRanges(text) }
    if (ranges.isEmpty()) {
        Text(text = text, style = style)
        return
    }
    val linkColor = MaterialTheme.colorScheme.primary
    val annotated = remember(text, linkColor, onLinkClick) {
        buildAnnotatedString {
            var cursor = 0
            ranges.forEach { (range, displayUrl, normalizedUrl) ->
                if (range.first > cursor) {
                    append(text.substring(cursor, range.first))
                }
                withLink(
                    LinkAnnotation.Clickable(
                        tag = "chat_url",
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                fontWeight = FontWeight.Medium,
                                textDecoration = TextDecoration.Underline
                            )
                        ),
                        linkInteractionListener = { onLinkClick(normalizedUrl) }
                    )
                ) {
                    append(displayUrl)
                }
                cursor = range.last + 1
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }
        }
    }
    Text(text = annotated, style = style)
}

private fun queryFileName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
    }.getOrNull()
}
