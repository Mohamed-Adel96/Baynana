package com.example.core.p2p

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class PairingQrPayload(
    val version: Int = 1,
    val deviceId: String,
    val displayName: String,
    val publicKeyBase64: String,
    val host: String? = null,
    val zeroTierHost: String? = null,
    val port: Int = 0
)

@JsonClass(generateAdapter = true)
data class RatchetHeaderPayload(
    val dhPublicKeyBase64: String,
    val msgNumber: Int,
    val prevChainLen: Int,
    val epoch: Long
)

@JsonClass(generateAdapter = true)
data class KemFinishPayload(
    val deviceId: String,
    val ecdhPublicKeyBase64: String,
    val x25519PublicKeyBase64: String,
    val mlKemPublicKeyBase64: String,
    val ed25519PublicKeyBase64: String,
    val ephemeralX25519PubBase64: String,
    val kemCiphertextBase64: String,
    val handshakeSignatureBase64: String,
    val sessionEpoch: Long = 1L
)

@JsonClass(generateAdapter = true)
data class SyncPacket(
    val packetId: String,
    val type: String,
    val senderDeviceId: String,
    val timestamp: Long = System.currentTimeMillis(),
    val encryptedPayload: String? = null,
    val handshake: HandshakePayload? = null,
    val unpairNotice: Boolean = false,
    val ratchetHeader: RatchetHeaderPayload? = null,
    val kemFinish: KemFinishPayload? = null
)

@JsonClass(generateAdapter = true)
data class HandshakePayload(
    val deviceId: String,
    val displayName: String,
    val partnerNickname: String,
    val myNickname: String = "",
    val publicKeyBase64: String,
    val deviceModel: String,
    val mood: String,
    val statusMessage: String = "",
    val statusEmoji: String = "",
    val gender: String = "",
    val weather: String,
    val locationLabel: String,
    val socialLinksJson: String,
    val age: Int? = null,
    val birthdayEpochDay: Long? = null,
    val weatherTempC: Double? = null,
    val weatherTempMaxC: Double? = null,
    val weatherTempMinC: Double? = null,
    val weatherCondition: String = "",
    val avatarBase64: String? = null,
    val listeningPort: Int = 0,
    val localIp: String? = null,
    val zeroTierIp: String? = null,
    val isPairedReconnect: Boolean = false,
    val isForeground: Boolean = true,
    val cryptoProtocolVersion: Int = 3,
    val x25519PublicKeyBase64: String? = null,
    val mlKemPublicKeyBase64: String? = null,
    val ed25519PublicKeyBase64: String? = null,
    val ephemeralX25519PubBase64: String? = null,
    val handshakeSignatureBase64: String? = null
)

@JsonClass(generateAdapter = true)
data class InnerAction(
    val action: String,
    val itemId: String = "",
    val jsonBody: String = ""
)

@JsonClass(generateAdapter = true)
data class ChatMediaSyncItem(
    val id: String,
    val mediaBase64: String,
    val mediaName: String,
    val isVideo: Boolean = false
)

@JsonClass(generateAdapter = true)
data class ChatSyncPayload(
    val id: String,
    val senderId: String,
    val msgType: String,
    val text: String,
    val stickerId: String? = null,
    val mediaBase64: String? = null,
    val mediaName: String? = null,
    val mediaItems: List<ChatMediaSyncItem> = emptyList(),
    val replyToId: String? = null,
    val createdAt: Long,
    val recalled: Boolean = false,
    val isEdited: Boolean = false,
    val editedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class AckSyncPayload(
    val messageId: String,
    val status: String
)

@JsonClass(generateAdapter = true)
data class LoveLetterSyncPayload(
    val id: String,
    val senderName: String,
    val title: String,
    val body: String,
    val stationeryId: String,
    val musicTrackId: String,
    val deliverAt: Long,
    val createdAt: Long
)

@JsonClass(generateAdapter = true)
data class MemorySyncPayload(
    val id: String,
    val storyDateEpochDay: Long,
    val albumName: String,
    val caption: String,
    val imageBase64: String,
    val createdAt: Long,
    val updatedAt: Long,
    val mediaName: String? = null,
    val isGifSelfie: Boolean = false,
    val isFavorite: Boolean = false
)

@JsonClass(generateAdapter = true)
data class MemoryMetaSyncPayload(
    val id: String,
    val caption: String,
    val albumName: String,
    val storyDateEpochDay: Long,
    val isFavorite: Boolean? = null,
    val updatedAt: Long
)

@JsonClass(generateAdapter = true)
data class AlbumSyncPayload(
    val id: String,
    val name: String,
    val oldName: String? = null,
    val coverBase64: String? = null,
    val assignedMemoryIds: List<String> = emptyList(),
    val removedMemoryIds: List<String> = emptyList(),
    val updatedAt: Long
)

@JsonClass(generateAdapter = true)
data class NoteSyncPayload(
    val id: String,
    val title: String,
    val content: String,
    val mode: String,
    val authorId: String,
    val displayEpochDay: Long,
    val isFavorite: Boolean = false,
    val updatedAt: Long
)

@JsonClass(generateAdapter = true)
data class CalendarSyncPayload(
    val id: String,
    val kind: String,
    val title: String,
    val notes: String,
    val epochDay: Long,
    val timeMinutes: Int,
    val countFromDayOne: Boolean,
    val repeatAnnually: Boolean,
    val showOnHome: Boolean,
    val colorTag: String,
    val alertMinutes: Int = -1,
    val createdAt: Long = 0L,
    val updatedAt: Long
)

@JsonClass(generateAdapter = true)
data class ProfileSyncPayload(
    val displayName: String,
    val partnerNickname: String,
    val myNickname: String = "",
    val deviceModel: String = "",
    val mood: String,
    val statusMessage: String = "",
    val statusEmoji: String = "",
    val gender: String = "",
    val weather: String,
    val locationLabel: String,
    val birthdayEpochDay: Long?,
    val age: Int? = null,
    val socialLinksJson: String,
    val weatherTempC: Double? = null,
    val weatherTempMaxC: Double? = null,
    val weatherTempMinC: Double? = null,
    val weatherCondition: String = "",
    val avatarBase64: String? = null
)

@JsonClass(generateAdapter = true)
data class HomeCoverSyncPayload(
    val actionType: String = "", // "ADD", "UPDATE", "DELETE", "MODE", "RESET", "PRESET", "FLOATING_HEARTS"
    val coverId: String = "",
    val coverBase64: String? = null,
    val preset: Int = 0,
    val displayMode: String? = null, // "AUTO_25S" or "SWIPE"
    val addedBy: String = "ME",
    val isReset: Boolean = false,
    val floatingHeartsEnabled: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class ChatEditSyncPayload(
    val id: String,
    val text: String,
    val editedAt: Long
)

@JsonClass(generateAdapter = true)
data class PresenceSyncPayload(
    val online: Boolean
)

@JsonClass(generateAdapter = true)
data class TypingSyncPayload(
    val typing: Boolean
)

@JsonClass(generateAdapter = true)
data class DeleteSyncPayload(
    val id: String
)

@JsonClass(generateAdapter = true)
data class VoiceSignalPayload(
    val command: String,
    val audioBase64: String? = null,
    val sequence: Long = 0L,
    val videoBase64: String? = null
)

@JsonClass(generateAdapter = true)
data class PairConfirmedPayload(
    val verifierCode15: String
)

@JsonClass(generateAdapter = true)
data class EndpointSyncPayload(
    val localIp: String? = null,
    val zeroTierIp: String? = null,
    val listeningPort: Int = 0
)
