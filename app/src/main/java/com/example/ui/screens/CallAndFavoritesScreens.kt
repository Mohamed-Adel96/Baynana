package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.audio.AppSoundEffect
import com.example.core.audio.LocalSoundEffects
import com.example.core.chat.ChatMediaBatchUtils
import com.example.core.time.EpochDayUtils
import com.example.core.weather.EgyptLocationsCatalog
import com.example.data.db.ActivityNotificationEntity
import com.example.data.db.ChatMessageEntity
import com.example.data.prefs.AppSettings
import com.example.data.prefs.formatNameWithNickname
import com.example.ui.components.CircularCancelButton
import com.example.ui.components.CircularConfirmButton
import com.example.ui.components.VideoPlayerDialog
import com.example.ui.components.ZoomableImageDialog
import com.example.ui.i18n.AppStrings
import com.example.ui.stickers.AnimatedRomanticStickerView
import com.example.ui.stickers.RomanticSticker
import com.example.ui.stickers.RomanticStickerCatalog
import com.example.ui.theme.HeartGlow
import java.io.File
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CallLogScreen(
    strings: AppStrings,
    isArabic: Boolean,
    partnerName: String,
    callLogs: List<ChatMessageEntity>,
    onRedialCall: (isVideo: Boolean) -> Unit,
    onDeleteCallLogs: (List<String>) -> Unit,
    onBack: () -> Unit
) {
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    BackHandler {
        if (isSelectionMode) {
            isSelectionMode = false
            selectedIds = emptySet()
        } else {
            onBack()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("call_log_screen")
    ) {
        Surface(
            tonalElevation = 3.dp,
            color = if (isSelectionMode) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
            } else {
                MaterialTheme.colorScheme.surface
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (isSelectionMode) {
                            isSelectionMode = false
                            selectedIds = emptySet()
                        } else {
                            onBack()
                        }
                    },
                    modifier = Modifier.testTag("call_log_back_btn")
                ) {
                    Icon(
                        imageVector = if (isSelectionMode) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = strings.closeBtn
                    )
                }

                Text(
                    text = if (isSelectionMode) "${selectedIds.size}" else strings.callLogBtn,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (isSelectionMode) {
                    TextButton(
                        onClick = {
                            selectedIds = if (selectedIds.size == callLogs.size && callLogs.isNotEmpty()) {
                                emptySet()
                            } else {
                                callLogs.map { it.id }.toSet()
                            }
                        },
                        modifier = Modifier.testTag("call_log_select_all_btn")
                    ) {
                        Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.selectAllAction)
                    }
                    IconButton(
                        enabled = selectedIds.isNotEmpty(),
                        onClick = { showDeleteConfirmDialog = true },
                        modifier = Modifier.testTag("call_log_delete_selected_btn")
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = strings.deleteBtn,
                            tint = if (selectedIds.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (callLogs.isNotEmpty()) {
                    TextButton(
                        onClick = { isSelectionMode = true },
                        modifier = Modifier.testTag("call_log_enter_select_btn")
                    ) {
                        Text(strings.selectMessageAction)
                    }
                }
            }
        }

        if (callLogs.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.size(80.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Call,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = strings.noCallLogsMsg,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(callLogs, key = { it.id }) { item ->
                    val parts = item.text.split("|")
                    val outcome = parts.getOrElse(0) { "ANSWERED" }
                    val dur = parts.getOrElse(1) { "00:00" }
                    val isVideo = parts.getOrElse(2) { "VOICE" }.equals("VIDEO", ignoreCase = true)
                    val isOutgoing = item.senderId == "ME"
                    val isBadOutcome = outcome == "MISSED" || outcome == "NO_ANSWER"

                    val outcomeLabel = when (outcome) {
                        "ANSWERED" -> {
                            val base = if (isVideo) strings.callVideoAnsweredLabel else strings.callVoiceAnsweredLabel
                            "$base • $dur"
                        }
                        "CANCELED" -> strings.callCanceledLabel
                        "MISSED" -> strings.callMissedLabel
                        else -> strings.callNoAnswerLabel
                    }
                    val dateLabel = remember(item.createdAt, isArabic) {
                        EpochDayUtils.formatDateTime12h(item.createdAt, isArabic)
                    }
                    val isSelected = item.id in selectedIds

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    if (isSelectionMode) {
                                        selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                    } else {
                                        onRedialCall(isVideo)
                                    }
                                },
                                onLongClick = {
                                    isSelectionMode = true
                                    selectedIds = selectedIds + item.id
                                }
                            )
                            .testTag("call_log_item_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isSelectionMode) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = {
                                        selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                    }
                                )
                                Spacer(Modifier.width(6.dp))
                            }

                            Surface(
                                shape = CircleShape,
                                color = if (isBadOutcome) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                                        contentDescription = outcomeLabel,
                                        tint = if (isBadOutcome) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            Spacer(Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = partnerName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isOutgoing) {
                                            Icons.AutoMirrored.Filled.CallMade
                                        } else {
                                            Icons.AutoMirrored.Filled.CallReceived
                                        },
                                        contentDescription = null,
                                        tint = if (isBadOutcome) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = outcomeLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isBadOutcome) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = dateLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (!isSelectionMode) {
                                IconButton(
                                    onClick = { onRedialCall(isVideo) },
                                    modifier = Modifier.testTag("call_log_redial_${item.id}")
                                ) {
                                    Icon(
                                        imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                                        contentDescription = strings.freeVoiceCallBtn,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text(strings.deleteConfirmTitle) },
            text = { Text(strings.deleteCallLogsConfirmBody) },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.deleteBtn,
                    onClick = {
                        onDeleteCallLogs(selectedIds.toList())
                        showDeleteConfirmDialog = false
                        isSelectionMode = false
                        selectedIds = emptySet()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_call_logs_btn")
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = { showDeleteConfirmDialog = false }
                )
            }
        )
    }
}

@Composable
fun ChatFavoritesScreen(
    strings: AppStrings,
    isArabic: Boolean,
    favoriteMessages: List<ChatMessageEntity>,
    settings: AppSettings = AppSettings(),
    isPartnerOnline: Boolean = false,
    onStartVoiceCall: () -> Unit = {},
    onStartVideoCall: () -> Unit = {},
    onToggleFavorite: (ChatMessageEntity) -> Unit,
    onSendSticker: (RomanticSticker) -> Unit,
    onDeleteBatchMediaItems: (String, Set<String>) -> Unit = { _, _ -> },
    onBack: () -> Unit
) {
    val playSound = LocalSoundEffects.current
    val myDisplayName = formatNameWithNickname(
        settings.myDisplayName,
        settings.myNickname,
        if (isArabic) "أنا" else "Me"
    )
    val partnerDisplayName = formatNameWithNickname(
        settings.partnerName,
        settings.partnerCustomNickname.ifBlank { settings.partnerNickname },
        if (isArabic) "شريك حياتي" else "Partner"
    )
    var zoomImagePath by remember { mutableStateOf<String?>(null) }
    var zoomImageIsPartner by remember { mutableStateOf(false) }
    var miniProfileIsPartner by remember { mutableStateOf<Boolean?>(null) }
    var showPartnerCallTypeDialog by remember { mutableStateOf(false) }
    var playingVideoPath by remember { mutableStateOf<String?>(null) }
    var playingVideoIsPartner by remember { mutableStateOf(false) }
    var activeBatchViewerMsgId by remember { mutableStateOf<String?>(null) }

    BackHandler { onBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("chat_favorites_screen")
    ) {
        Surface(
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("favorites_back_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.closeBtn)
                }
                Text(
                    text = strings.favoritesTab,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (favoriteMessages.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.Favorite,
                        contentDescription = null,
                        tint = HeartGlow.copy(alpha = 0.45f),
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = strings.noFavoritesChatMsg,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(favoriteMessages, key = { it.id }) { fav ->
                    val sticker = RomanticStickerCatalog.findById(fav.stickerId)
                    val dateLabel = remember(fav.createdAt, isArabic) {
                        EpochDayUtils.formatDateTime12h(fav.createdAt, isArabic)
                    }
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        onClick = {
                            when {
                                sticker != null -> {
                                    onSendSticker(sticker)
                                    onBack()
                                }
                                fav.msgType == "MEDIA_BATCH" -> {
                                    activeBatchViewerMsgId = fav.id
                                }
                                (fav.msgType == "IMAGE" || fav.msgType == "GIF_SELFIE") && !fav.localFilePath.isNullOrBlank() -> {
                                    zoomImageIsPartner = fav.senderId == "PARTNER"
                                    zoomImagePath = fav.localFilePath
                                }
                                fav.msgType == "VIDEO" && !fav.localFilePath.isNullOrBlank() -> {
                                    playingVideoIsPartner = fav.senderId == "PARTNER"
                                    playingVideoPath = fav.localFilePath
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("favorite_item_${fav.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when {
                                sticker != null -> {
                                    AnimatedRomanticStickerView(sticker = sticker, isArabic = isArabic, size = 64.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isArabic) sticker.labelAr else sticker.labelEn,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = dateLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                (fav.msgType == "IMAGE" || fav.msgType == "GIF_SELFIE") && !fav.localFilePath.isNullOrBlank() -> {
                                    AsyncImage(
                                        model = File(fav.localFilePath),
                                        contentDescription = fav.mediaName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = fav.text.ifBlank { fav.mediaName ?: strings.addPhotoBtn },
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = dateLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                fav.msgType == "MEDIA_BATCH" -> {
                                    val attachments = remember(fav.mediaItemsJson) {
                                        ChatMediaBatchUtils.parseAttachments(fav.mediaItemsJson)
                                    }
                                    val firstAttachment = attachments.firstOrNull()
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(64.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (firstAttachment != null && !firstAttachment.isVideo && File(firstAttachment.localPath).exists()) {
                                                AsyncImage(
                                                    model = File(firstAttachment.localPath),
                                                    contentDescription = firstAttachment.mediaName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(
                                                    if (firstAttachment?.isVideo == true) Icons.Default.PlayArrow else Icons.Default.PhotoLibrary,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = fav.text.ifBlank {
                                                if (isArabic) "${attachments.size} ملفات وسائط" else "${attachments.size} media items"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = dateLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                fav.msgType == "VIDEO" && !fav.localFilePath.isNullOrBlank() -> {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(64.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = fav.mediaName ?: (if (isArabic) "فيديو" else "Video"),
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = dateLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                else -> {
                                    Surface(
                                        shape = CircleShape,
                                        color = HeartGlow.copy(alpha = 0.14f),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Favorite, contentDescription = null, tint = HeartGlow)
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = fav.text.ifBlank { fav.mediaName ?: fav.msgType },
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = dateLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = { onToggleFavorite(fav) },
                                modifier = Modifier.testTag("remove_favorite_${fav.id}")
                            ) {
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

    val activeBatchMessage = remember(activeBatchViewerMsgId, favoriteMessages) {
        activeBatchViewerMsgId?.let { targetId ->
            favoriteMessages.firstOrNull { it.id == targetId && !it.recalled }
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
            val localizedLoc = remember(settings.partnerLocationLabel, isPartnerOnline, isArabic, strings) {
                if (settings.partnerLocationLabel.isBlank()) {
                    if (isPartnerOnline) strings.e2eeVerifiedBadge else strings.partnerOfflineNotice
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
                conditionText = EgyptLocationsCatalog.localizeWeatherCondition(
                    settings.partnerWeatherCondition,
                    isArabic
                ),
                statusMessage = settings.partnerStatusMessage,
                statusEmoji = settings.partnerStatusEmoji,
                gender = settings.partnerGender,
                isPartner = true,
                isPartnerOnline = isPartnerOnline,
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
                conditionText = EgyptLocationsCatalog.localizeWeatherCondition(
                    settings.myWeatherCondition,
                    isArabic
                ),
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
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            strings.callVoiceAnsweredLabel,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                    Button(
                        onClick = {
                            playSound(AppSoundEffect.TAP)
                            showPartnerCallTypeDialog = false
                            onStartVideoCall()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            strings.videoCallBtn,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotificationsScreen(
    strings: AppStrings,
    isArabic: Boolean,
    notifications: List<ActivityNotificationEntity>,
    showDayCountHero: Boolean = true,
    specialDayTitle: String = "",
    dayCounterText: String = "",
    onOpenNotification: (ActivityNotificationEntity) -> Unit,
    onDeleteNotifications: (Collection<String>) -> Unit = {},
    onClearAll: () -> Unit,
    onBack: () -> Unit
) {
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDeleteIds by remember { mutableStateOf<Set<String>?>(null) }
    var showClearAllConfirm by remember { mutableStateOf(false) }

    BackHandler {
        if (isSelectionMode) {
            isSelectionMode = false
            selectedIds = emptySet()
        } else {
            onBack()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("notifications_screen")
    ) {
        Surface(
            tonalElevation = 3.dp,
            color = if (isSelectionMode) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
            } else {
                MaterialTheme.colorScheme.surface
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (isSelectionMode) {
                            isSelectionMode = false
                            selectedIds = emptySet()
                        } else {
                            onBack()
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("notifications_back_btn")
                ) {
                    Icon(
                        imageVector = if (isSelectionMode) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = strings.closeBtn
                    )
                }
                Text(
                    text = if (isSelectionMode) "${strings.selectBtn} (${selectedIds.size})" else strings.recentActivityTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isSelectionMode) {
                    val allSelected = notifications.isNotEmpty() && selectedIds.size == notifications.size
                    TextButton(
                        onClick = {
                            selectedIds = if (allSelected) emptySet() else notifications.map { it.id }.toSet()
                        },
                        modifier = Modifier.testTag("notifications_select_all_btn")
                    ) {
                        Text(if (allSelected) strings.clearSelectionBtn else strings.selectAllBtn)
                    }
                    IconButton(
                        enabled = selectedIds.isNotEmpty(),
                        onClick = { pendingDeleteIds = selectedIds },
                        modifier = Modifier.testTag("notifications_delete_selected_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = strings.deleteSelectedBtn,
                            tint = if (selectedIds.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (notifications.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            isSelectionMode = true
                            selectedIds = emptySet()
                        },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .testTag("notifications_select_mode_btn")
                    ) {
                        Icon(Icons.Default.Checklist, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.selectBtn, style = MaterialTheme.typography.labelMedium)
                    }
                    TextButton(
                        onClick = { showClearAllConfirm = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("notifications_clear_btn")
                    ) {
                        Text(
                            text = strings.clearAll,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        if (showDayCountHero && dayCounterText.isNotBlank()) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("notifications_day_count_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = HeartGlow.copy(alpha = 0.16f),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Favorite,
                                contentDescription = null,
                                tint = HeartGlow,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = specialDayTitle.ifBlank { strings.homeGreetingDefault },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = dayCounterText,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (notifications.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.size(80.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = if (isArabic) "مفيش إشعارات دلوقتي" else "No notifications yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(notifications, key = { it.id }) { notif ->
                    val kind = notif.kind.lowercase(Locale.US)
                    val icon = when (kind) {
                        "chat" -> Icons.AutoMirrored.Filled.Chat
                        "letter" -> Icons.Default.MailOutline
                        "memory", "note" -> Icons.Default.PhotoLibrary
                        "calendar" -> Icons.Default.CalendarMonth
                        "call" -> Icons.Default.Call
                        "heart" -> Icons.Default.Favorite
                        else -> Icons.Default.Notifications
                    }
                    val iconTint = if (kind == "heart") HeartGlow else MaterialTheme.colorScheme.primary
                    val iconBg = if (kind == "heart") {
                        HeartGlow.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    }
                    val title = (if (isArabic) notif.titleAr else notif.titleEn).ifBlank {
                        if (isArabic) notif.titleEn else notif.titleAr
                    }
                    val body = (if (isArabic) notif.bodyAr else notif.bodyEn).ifBlank {
                        if (isArabic) notif.bodyEn else notif.bodyAr
                    }
                    val timeLabel = remember(notif.createdAt, isArabic) {
                        EpochDayUtils.formatDateTime12h(notif.createdAt, isArabic)
                    }
                    val isSelected = notif.id in selectedIds

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (!notif.isRead) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.30f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .then(
                                if (isSelected) {
                                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp))
                                } else {
                                    Modifier
                                }
                            )
                            .combinedClickable(
                                onClick = {
                                    if (isSelectionMode) {
                                        selectedIds = if (isSelected) selectedIds - notif.id else selectedIds + notif.id
                                    } else {
                                        onOpenNotification(notif)
                                    }
                                },
                                onLongClick = {
                                    isSelectionMode = true
                                    selectedIds = selectedIds + notif.id
                                }
                            )
                            .testTag("notification_item_${notif.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isSelectionMode) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) selectedIds + notif.id else selectedIds - notif.id
                                    }
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Surface(
                                shape = CircleShape,
                                color = iconBg,
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = iconTint,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                if (title.isNotBlank()) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = if (!notif.isRead) FontWeight.Bold else FontWeight.SemiBold
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (body.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = body,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = timeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                )
                            }
                            if (!notif.isRead) {
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(HeartGlow)
                                )
                            }
                            if (!isSelectionMode) {
                                IconButton(
                                    onClick = { pendingDeleteIds = setOf(notif.id) },
                                    modifier = Modifier.testTag("delete_notification_${notif.id}")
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

    pendingDeleteIds?.let { targets ->
        AlertDialog(
            onDismissRequest = { pendingDeleteIds = null },
            title = { Text(strings.deleteConfirmTitle) },
            text = { Text(strings.deleteNotificationsConfirmBody) },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.deleteBtn,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("notifications_confirm_delete_btn"),
                    onClick = {
                        onDeleteNotifications(targets)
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

    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            title = { Text(strings.deleteConfirmTitle) },
            text = { Text(strings.clearAllNotificationsConfirmBody) },
            confirmButton = {
                CircularConfirmButton(
                    text = strings.clearAll,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("notifications_confirm_clear_all_btn"),
                    onClick = {
                        onClearAll()
                        showClearAllConfirm = false
                        isSelectionMode = false
                        selectedIds = emptySet()
                    }
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = strings.cancelBtn,
                    onClick = { showClearAllConfirm = false }
                )
            }
        )
    }
}
