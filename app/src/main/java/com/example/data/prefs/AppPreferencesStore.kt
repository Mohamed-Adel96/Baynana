package com.example.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "baynana_settings")

enum class LanguageMode {
    AUTO,
    AR_EG,
    EN
}

@JsonClass(generateAdapter = true)
data class SocialLinkItem(
    val id: String = UUID.randomUUID().toString(),
    val platform: String,
    val handleOrUrl: String
)

@JsonClass(generateAdapter = true)
data class HomeCoverEntry(
    val id: String = UUID.randomUUID().toString(),
    val path: String,
    val addedBy: String = "ME"
)

@JsonClass(generateAdapter = true)
data class TrustedWebDevice(
    val id: String = UUID.randomUUID().toString(),
    val deviceName: String,
    val browserName: String,
    val clientIp: String,
    val tokenHash: String,
    val pairedAt: Long = System.currentTimeMillis(),
    val lastSeenAt: Long = System.currentTimeMillis()
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val languageMode: LanguageMode = LanguageMode.AUTO,
    val myDeviceId: String = "",
    val myDisplayName: String = "",
    val myNickname: String = "",
    val myAge: Int? = null,
    val myGovernorate: String = "القاهرة",
    val myCity: String = "وسط البلد",
    val myLat: Double? = null,
    val myLon: Double? = null,
    val myMood: String = "🥰",
    val myStatusMessage: String = "",
    val myStatusEmoji: String = "",
    val myGender: String = "",
    val myWeather: String = "☀️",
    val myWeatherTempC: Double? = null,
    val myWeatherMaxC: Double? = null,
    val myWeatherMinC: Double? = null,
    val myWeatherCondition: String = "",
    val myLocationLabel: String = "",
    val myBirthdayEpochDay: Long? = null,
    val mySocialLinks: List<SocialLinkItem> = emptyList(),
    val myAvatarPath: String? = null,
    val partnerName: String = "",
    val partnerNickname: String = "",
    val partnerCustomNickname: String = "",
    val partnerDeviceModel: String = "",
    val partnerMood: String = "🥰",
    val partnerStatusMessage: String = "",
    val partnerStatusEmoji: String = "",
    val partnerGender: String = "",
    val partnerWeather: String = "🌤️",
    val partnerWeatherTempC: Double? = null,
    val partnerWeatherMaxC: Double? = null,
    val partnerWeatherMinC: Double? = null,
    val partnerWeatherCondition: String = "",
    val partnerAge: Int? = null,
    val partnerBirthdayEpochDay: Long? = null,
    val partnerAvatarPath: String? = null,
    val partnerLocationLabel: String = "",
    val partnerSocialLinks: List<SocialLinkItem> = emptyList(),
    val lastPartnerHost: String = "",
    val lastPartnerZeroTierHost: String = "",
    val lastPartnerPort: Int = 0,
    val isPaired: Boolean = false,
    val lastPairedAt: Long = 0L,
    val homeCoverUri: String? = null,
    val homeCoverPreset: Int = 0,
    val homeCoverGallery: List<HomeCoverEntry> = emptyList(),
    val homeCoverMode: String = "AUTO_25S",
    val floatingHomeHeartsEnabled: Boolean = false,
    val walkieTalkieMode: Boolean = false,
    val stickerSuggestionsEnabled: Boolean = false,
    val pinLockEnabled: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val temperatureUnit: String = "C",
    val photoUploadQuality: String = "ORIGINAL",
    val previewDayCountInNotif: Boolean = true,
    val customRingtonePath: String? = null,
    val pendingHeartPulseForHome: Boolean = false,
    val webAccessEnabled: Boolean = false,
    val trustedWebDevices: List<TrustedWebDevice> = emptyList(),
    val holidayCountries: Set<String> = setOf("EG"),
    val notifyChat: Boolean = true,
    val notifyCalls: Boolean = true,
    val notifyCalendar: Boolean = true,
    val notifyHeartPulse: Boolean = true,
    val loginAlertEnabled: Boolean = true,
    val firstRegisteredAt: Long = 0L,
    val lastAccessAt: Long = 0L,
    val soundEffectsEnabled: Boolean = false,
    val appMusicEnabled: Boolean = false,
    val appMusicTrack: String = "DEFAULT",
    val enabledStickerPacks: Set<String> = DEFAULT_ENABLED_STICKER_PACKS,
    val privateRelayEnabled: Boolean = false,
    val privateRelayUrl: String = ""
)

val DEFAULT_ENABLED_STICKER_PACKS: Set<String> = setOf(
    "baynana_animated",
    "baynana_static",
    "hearts",
    "bears",
    "bunnies",
    "cats",
    "egyptian"
)

fun formatNameWithNickname(name: String, nickname: String, fallback: String): String {
    val cleanName = name.trim().ifBlank { fallback }
    val cleanNick = nickname.trim()
    return if (cleanNick.isNotBlank() && !cleanNick.equals(cleanName, ignoreCase = true)) {
        "$cleanName ($cleanNick)"
    } else {
        cleanName
    }
}

class AppPreferencesStore(private val context: Context) {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val socialListType = Types.newParameterizedType(List::class.java, SocialLinkItem::class.java)
    private val socialAdapter = moshi.adapter<List<SocialLinkItem>>(socialListType)
    private val coverGalleryType = Types.newParameterizedType(List::class.java, HomeCoverEntry::class.java)
    private val coverGalleryAdapter = moshi.adapter<List<HomeCoverEntry>>(coverGalleryType)
    private val trustedDeviceListType = Types.newParameterizedType(List::class.java, TrustedWebDevice::class.java)
    private val trustedDeviceAdapter = moshi.adapter<List<TrustedWebDevice>>(trustedDeviceListType)

    val settingsFlow: Flow<AppSettings> = context.dataStore.data
        .catch { ex ->
            if (ex is IOException) emit(emptyPreferences()) else throw ex
        }
        .map { prefs ->
        val devId = prefs[KEY_DEVICE_ID] ?: UUID.randomUUID().toString().take(12)
        val packsRaw = prefs[KEY_STICKER_PACKS]
        val parsedPacks = if (packsRaw == null) {
            DEFAULT_ENABLED_STICKER_PACKS.toMutableSet()
        } else {
            packsRaw.split(",").filter { it.isNotBlank() }.toMutableSet()
        }
        if (prefs[KEY_STICKER_PACKS_V2_MIGRATED] != true) {
            parsedPacks.add("baynana_animated")
            parsedPacks.add("baynana_static")
        }
        val legacyCover = prefs[KEY_HOME_COVER_URI]
        val parsedGallery = parseHomeCoverGallery(prefs[KEY_HOME_COVER_GALLERY]).ifEmpty {
            if (!legacyCover.isNullOrBlank()) listOf(HomeCoverEntry(id = "legacy_cover", path = legacyCover))
            else emptyList()
        }
        AppSettings(
            themeMode = runCatching { ThemeMode.valueOf(prefs[KEY_THEME_MODE] ?: ThemeMode.AUTO.name) }
                .getOrDefault(ThemeMode.AUTO),
            languageMode = runCatching { LanguageMode.valueOf(prefs[KEY_LANG_MODE] ?: LanguageMode.AUTO.name) }
                .getOrDefault(LanguageMode.AUTO),
            myDeviceId = devId,
            myDisplayName = prefs[KEY_MY_NAME] ?: "",
            myNickname = prefs[KEY_MY_NICKNAME] ?: "",
            myAge = prefs[KEY_MY_AGE],
            myGovernorate = prefs[KEY_MY_GOV] ?: "القاهرة",
            myCity = prefs[KEY_MY_CITY] ?: "وسط البلد",
            myLat = prefs[KEY_MY_LAT],
            myLon = prefs[KEY_MY_LON],
            myMood = prefs[KEY_MY_MOOD] ?: "🥰",
            myStatusMessage = prefs[KEY_MY_STATUS_MSG] ?: "",
            myStatusEmoji = prefs[KEY_MY_STATUS_EMOJI] ?: "",
            myGender = prefs[KEY_MY_GENDER] ?: "",
            myWeather = prefs[KEY_MY_WEATHER] ?: "☀️",
            myWeatherTempC = prefs[KEY_MY_WEATHER_TEMP],
            myWeatherMaxC = prefs[KEY_MY_WEATHER_MAX],
            myWeatherMinC = prefs[KEY_MY_WEATHER_MIN],
            myWeatherCondition = prefs[KEY_MY_WEATHER_COND] ?: "",
            myLocationLabel = prefs[KEY_MY_LOC] ?: "",
            myBirthdayEpochDay = prefs[KEY_MY_BDAY],
            mySocialLinks = parseSocialLinks(prefs[KEY_MY_SOCIAL]),
            myAvatarPath = prefs[KEY_MY_AVATAR],
            partnerName = prefs[KEY_PARTNER_NAME] ?: "",
            partnerNickname = prefs[KEY_PARTNER_NICKNAME] ?: "",
            partnerCustomNickname = prefs[KEY_PARTNER_CUSTOM_NICKNAME] ?: "",
            partnerDeviceModel = prefs[KEY_PARTNER_DEVICE] ?: "",
            partnerMood = prefs[KEY_PARTNER_MOOD] ?: "🥰",
            partnerStatusMessage = prefs[KEY_PARTNER_STATUS_MSG] ?: "",
            partnerStatusEmoji = prefs[KEY_PARTNER_STATUS_EMOJI] ?: "",
            partnerGender = prefs[KEY_PARTNER_GENDER] ?: "",
            partnerWeather = prefs[KEY_PARTNER_WEATHER] ?: "🌤️",
            partnerWeatherTempC = prefs[KEY_PARTNER_WEATHER_TEMP],
            partnerWeatherMaxC = prefs[KEY_PARTNER_WEATHER_MAX],
            partnerWeatherMinC = prefs[KEY_PARTNER_WEATHER_MIN],
            partnerWeatherCondition = prefs[KEY_PARTNER_WEATHER_COND] ?: "",
            partnerAge = prefs[KEY_PARTNER_AGE],
            partnerBirthdayEpochDay = prefs[KEY_PARTNER_BDAY],
            partnerAvatarPath = prefs[KEY_PARTNER_AVATAR],
            partnerLocationLabel = prefs[KEY_PARTNER_LOC] ?: "",
            partnerSocialLinks = parseSocialLinks(prefs[KEY_PARTNER_SOCIAL]),
            lastPartnerHost = prefs[KEY_LAST_PARTNER_HOST] ?: "",
            lastPartnerZeroTierHost = prefs[KEY_LAST_PARTNER_ZT_HOST] ?: "",
            lastPartnerPort = prefs[KEY_LAST_PARTNER_PORT] ?: 0,
            isPaired = prefs[KEY_IS_PAIRED] ?: false,
            lastPairedAt = prefs[KEY_LAST_PAIRED_AT] ?: 0L,
            homeCoverUri = legacyCover ?: parsedGallery.lastOrNull()?.path,
            homeCoverPreset = (prefs[KEY_HOME_PRESET] ?: 0L).toInt(),
            homeCoverGallery = parsedGallery,
            homeCoverMode = prefs[KEY_HOME_COVER_MODE] ?: "AUTO_25S",
            floatingHomeHeartsEnabled = prefs[KEY_FLOATING_HOME_HEARTS] ?: false,
            walkieTalkieMode = prefs[KEY_WALKIE_TALKIE] ?: false,
            stickerSuggestionsEnabled = prefs[KEY_STICKER_SUGGEST] ?: false,
            pinLockEnabled = prefs[KEY_PIN_LOCK] ?: false,
            biometricLockEnabled = prefs[KEY_BIOMETRIC_LOCK] ?: false,
            onboardingCompleted = prefs[KEY_ONBOARDED] ?: false,
            temperatureUnit = prefs[KEY_TEMP_UNIT] ?: "C",
            photoUploadQuality = "ORIGINAL",
            previewDayCountInNotif = prefs[KEY_PREVIEW_DAY_NOTIF] ?: true,
            customRingtonePath = prefs[KEY_CUSTOM_RINGTONE_PATH],
            pendingHeartPulseForHome = prefs[KEY_PENDING_HEART_PULSE_HOME] ?: false,
            webAccessEnabled = prefs[KEY_WEB_ACCESS_ENABLED] ?: false,
            trustedWebDevices = parseTrustedWebDevices(prefs[KEY_TRUSTED_WEB_DEVICES]),
            holidayCountries = parseHolidayCountries(prefs[KEY_HOLIDAY_COUNTRIES]),
            notifyChat = prefs[KEY_NOTIFY_CHAT] ?: true,
            notifyCalls = prefs[KEY_NOTIFY_CALLS] ?: true,
            notifyCalendar = prefs[KEY_NOTIFY_CALENDAR] ?: true,
            notifyHeartPulse = prefs[KEY_NOTIFY_HEART] ?: true,
            loginAlertEnabled = prefs[KEY_LOGIN_ALERT] ?: true,
            firstRegisteredAt = prefs[KEY_FIRST_REGISTERED_AT] ?: 0L,
            lastAccessAt = prefs[KEY_LAST_ACCESS_AT] ?: 0L,
            soundEffectsEnabled = prefs[KEY_SOUND_EFFECTS_ENABLED] ?: false,
            appMusicEnabled = prefs[KEY_APP_MUSIC_ENABLED] ?: false,
            appMusicTrack = prefs[KEY_APP_MUSIC_TRACK] ?: "DEFAULT",
            enabledStickerPacks = parsedPacks,
            privateRelayEnabled = prefs[KEY_PRIVATE_RELAY_ENABLED] ?: false,
            privateRelayUrl = prefs[KEY_PRIVATE_RELAY_URL] ?: ""
        )
    }

    suspend fun ensureDeviceId(): String {
        var result = ""
        val now = System.currentTimeMillis()
        context.dataStore.edit { prefs ->
            val existing = prefs[KEY_DEVICE_ID]
            if (existing != null) {
                result = existing
            } else {
                result = UUID.randomUUID().toString().replace("-", "").take(12)
                prefs[KEY_DEVICE_ID] = result
            }
            if ((prefs[KEY_FIRST_REGISTERED_AT] ?: 0L) == 0L) {
                prefs[KEY_FIRST_REGISTERED_AT] = now
            }
            prefs[KEY_LAST_ACCESS_AT] = now
        }
        return result
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setLanguageMode(mode: LanguageMode) {
        context.dataStore.edit { it[KEY_LANG_MODE] = mode.name }
    }

    suspend fun completeOnboardingProfile(
        myName: String,
        gender: String = "",
        age: Int?,
        birthdayEpochDay: Long?,
        governorate: String,
        city: String,
        avatarPath: String?
    ) {
        context.dataStore.edit {
            it[KEY_MY_NAME] = myName.trim()
            if (gender.isNotBlank()) it[KEY_MY_GENDER] = gender.trim()
            if (age != null) it[KEY_MY_AGE] = age else it.remove(KEY_MY_AGE)
            if (birthdayEpochDay != null) it[KEY_MY_BDAY] = birthdayEpochDay else it.remove(KEY_MY_BDAY)
            it[KEY_MY_GOV] = governorate
            it[KEY_MY_CITY] = city
            it[KEY_MY_LOC] = "$city, $governorate"
            if (avatarPath != null) it[KEY_MY_AVATAR] = avatarPath
            it[KEY_ONBOARDED] = true
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[KEY_ONBOARDED] = completed }
    }

    suspend fun setPrivateRelayConfig(enabled: Boolean, url: String) {
        context.dataStore.edit {
            it[KEY_PRIVATE_RELAY_ENABLED] = enabled
            it[KEY_PRIVATE_RELAY_URL] = url.trim().trimEnd('/')
        }
    }

    suspend fun updateLiveWeather(
        emoji: String,
        tempC: Double,
        tempMaxC: Double? = null,
        tempMinC: Double? = null,
        condition: String
    ) {
        context.dataStore.edit {
            it[KEY_MY_WEATHER] = emoji
            it[KEY_MY_WEATHER_TEMP] = tempC
            if (tempMaxC != null) it[KEY_MY_WEATHER_MAX] = tempMaxC else it.remove(KEY_MY_WEATHER_MAX)
            if (tempMinC != null) it[KEY_MY_WEATHER_MIN] = tempMinC else it.remove(KEY_MY_WEATHER_MIN)
            it[KEY_MY_WEATHER_COND] = condition
        }
    }

    suspend fun updateMyLocationManual(governorate: String, city: String) {
        context.dataStore.edit {
            it[KEY_MY_GOV] = governorate
            it[KEY_MY_CITY] = city
            it[KEY_MY_LOC] = "$city, $governorate"
            it.remove(KEY_MY_LAT)
            it.remove(KEY_MY_LON)
        }
    }

    suspend fun updateMyLocationGps(lat: Double, lon: Double, locationLabel: String) {
        context.dataStore.edit {
            it[KEY_MY_LAT] = lat
            it[KEY_MY_LON] = lon
            it[KEY_MY_LOC] = locationLabel.trim()
        }
    }

    suspend fun updateMyProfile(
        displayName: String,
        myNickname: String,
        age: Int? = null,
        governorate: String? = null,
        city: String? = null,
        mood: String,
        statusMessage: String = "",
        statusEmoji: String? = null,
        gender: String = "",
        partnerCustomNickname: String? = null,
        weather: String,
        locationLabel: String,
        birthdayEpochDay: Long?,
        socialLinks: List<SocialLinkItem>,
        avatarPath: String? = null
    ) {
        context.dataStore.edit {
            it[KEY_MY_NAME] = displayName.trim()
            it[KEY_MY_NICKNAME] = myNickname.trim()
            if (age != null) it[KEY_MY_AGE] = age
            if (!governorate.isNullOrBlank()) {
                it[KEY_MY_GOV] = governorate
                it.remove(KEY_MY_LAT)
                it.remove(KEY_MY_LON)
            }
            if (!city.isNullOrBlank()) it[KEY_MY_CITY] = city
            it[KEY_MY_MOOD] = mood
            it[KEY_MY_STATUS_MSG] = statusMessage.trim()
            if (statusEmoji != null) it[KEY_MY_STATUS_EMOJI] = statusEmoji.trim()
            it[KEY_MY_GENDER] = gender.trim()
            if (partnerCustomNickname != null) {
                it[KEY_PARTNER_CUSTOM_NICKNAME] = partnerCustomNickname.trim()
            }
            it[KEY_MY_WEATHER] = weather
            it[KEY_MY_LOC] = locationLabel.trim()
            if (birthdayEpochDay != null) it[KEY_MY_BDAY] = birthdayEpochDay else it.remove(KEY_MY_BDAY)
            it[KEY_MY_SOCIAL] = serializeSocialLinks(socialLinks)
            if (avatarPath != null) it[KEY_MY_AVATAR] = avatarPath
        }
    }

    suspend fun updatePartnerFromSync(
        name: String,
        partnerNickname: String = "",
        deviceModel: String,
        mood: String,
        statusMessage: String = "",
        statusEmoji: String = "",
        gender: String = "",
        weather: String,
        locationLabel: String,
        socialLinksJson: String,
        age: Int? = null,
        birthdayEpochDay: Long? = null,
        weatherTempC: Double? = null,
        weatherTempMaxC: Double? = null,
        weatherTempMinC: Double? = null,
        weatherCondition: String = "",
        avatarPath: String? = null
    ) {
        context.dataStore.edit {
            if (name.isNotBlank()) it[KEY_PARTNER_NAME] = name
            it[KEY_PARTNER_NICKNAME] = partnerNickname.trim()
            if (deviceModel.isNotBlank()) it[KEY_PARTNER_DEVICE] = deviceModel
            it[KEY_PARTNER_MOOD] = mood
            it[KEY_PARTNER_STATUS_MSG] = statusMessage.trim()
            it[KEY_PARTNER_STATUS_EMOJI] = statusEmoji.trim()
            it[KEY_PARTNER_GENDER] = gender.trim()
            it[KEY_PARTNER_WEATHER] = weather
            if (weatherTempC != null) it[KEY_PARTNER_WEATHER_TEMP] = weatherTempC
            if (weatherTempMaxC != null) it[KEY_PARTNER_WEATHER_MAX] = weatherTempMaxC
            if (weatherTempMinC != null) it[KEY_PARTNER_WEATHER_MIN] = weatherTempMinC
            if (weatherCondition.isNotBlank()) it[KEY_PARTNER_WEATHER_COND] = weatherCondition
            if (age != null) it[KEY_PARTNER_AGE] = age
            if (birthdayEpochDay != null) it[KEY_PARTNER_BDAY] = birthdayEpochDay
            if (!avatarPath.isNullOrBlank()) it[KEY_PARTNER_AVATAR] = avatarPath
            it[KEY_PARTNER_LOC] = locationLabel
            it[KEY_PARTNER_SOCIAL] = socialLinksJson
            it[KEY_IS_PAIRED] = true
            if ((it[KEY_LAST_PAIRED_AT] ?: 0L) <= 0L) {
                it[KEY_LAST_PAIRED_AT] = System.currentTimeMillis()
            }
        }
    }

    suspend fun saveLastPartnerEndpoint(host: String?, port: Int, zeroTierHost: String? = null) {
        context.dataStore.edit {
            if (!host.isNullOrBlank()) {
                it[KEY_LAST_PARTNER_HOST] = host.trim()
            } else if (host != null && host.isEmpty()) {
                it[KEY_LAST_PARTNER_HOST] = ""
            }
            if (!zeroTierHost.isNullOrBlank()) {
                it[KEY_LAST_PARTNER_ZT_HOST] = zeroTierHost.trim()
            } else if (zeroTierHost != null && zeroTierHost.isEmpty()) {
                it[KEY_LAST_PARTNER_ZT_HOST] = ""
            }
            if (port in 1..65535) it[KEY_LAST_PARTNER_PORT] = port else if (port == 0) it[KEY_LAST_PARTNER_PORT] = 0
        }
    }

    suspend fun setDisconnected() {
        context.dataStore.edit {
            it[KEY_IS_PAIRED] = false
        }
    }

    suspend fun resetSettingsOnDisconnect(wipeAllData: Boolean) {
        context.dataStore.edit { prefs ->
            if (wipeAllData) {
                prefs.clear()
            } else {
                prefs[KEY_IS_PAIRED] = false
                prefs.remove(KEY_PARTNER_NAME)
                prefs.remove(KEY_PARTNER_NICKNAME)
                prefs.remove(KEY_PARTNER_CUSTOM_NICKNAME)
                prefs.remove(KEY_PARTNER_DEVICE)
                prefs.remove(KEY_PARTNER_MOOD)
                prefs.remove(KEY_PARTNER_STATUS_MSG)
                prefs.remove(KEY_PARTNER_STATUS_EMOJI)
                prefs.remove(KEY_PARTNER_GENDER)
                prefs.remove(KEY_PARTNER_WEATHER)
                prefs.remove(KEY_PARTNER_WEATHER_TEMP)
                prefs.remove(KEY_PARTNER_WEATHER_MAX)
                prefs.remove(KEY_PARTNER_WEATHER_MIN)
                prefs.remove(KEY_PARTNER_WEATHER_COND)
                prefs.remove(KEY_PARTNER_AGE)
                prefs.remove(KEY_PARTNER_BDAY)
                prefs.remove(KEY_PARTNER_AVATAR)
                prefs.remove(KEY_PARTNER_LOC)
                prefs.remove(KEY_PARTNER_SOCIAL)
                prefs.remove(KEY_LAST_PARTNER_HOST)
                prefs.remove(KEY_LAST_PARTNER_ZT_HOST)
                prefs.remove(KEY_LAST_PARTNER_PORT)
                prefs.remove(KEY_LAST_PAIRED_AT)
                prefs[KEY_THEME_MODE] = ThemeMode.AUTO.name
                prefs[KEY_LANG_MODE] = LanguageMode.AUTO.name
                prefs[KEY_TEMP_UNIT] = "C"
                prefs[KEY_PHOTO_QUALITY] = "ORIGINAL"
                prefs[KEY_PREVIEW_DAY_NOTIF] = true
                prefs[KEY_STICKER_SUGGEST] = false
                prefs[KEY_WALKIE_TALKIE] = false
                prefs[KEY_FLOATING_HOME_HEARTS] = false
                prefs[KEY_HOME_COVER_MODE] = "AUTO_25S"
                prefs[KEY_WEB_ACCESS_ENABLED] = false
                prefs.remove(KEY_TRUSTED_WEB_DEVICES)
                prefs[KEY_HOLIDAY_COUNTRIES] = "EG"
                prefs[KEY_NOTIFY_CHAT] = true
                prefs[KEY_NOTIFY_CALLS] = true
                prefs[KEY_NOTIFY_CALENDAR] = true
                prefs[KEY_NOTIFY_HEART] = true
                prefs[KEY_LOGIN_ALERT] = true
                prefs[KEY_PIN_LOCK] = false
                prefs[KEY_BIOMETRIC_LOCK] = false
                prefs[KEY_SOUND_EFFECTS_ENABLED] = false
                prefs[KEY_APP_MUSIC_ENABLED] = false
                prefs[KEY_APP_MUSIC_TRACK] = "DEFAULT"
                prefs.remove(KEY_CUSTOM_RINGTONE_PATH)
                prefs.remove(KEY_PENDING_HEART_PULSE_HOME)
            }
        }
    }

    suspend fun clearAllData() {
        context.dataStore.edit { it.clear() }
    }

    suspend fun setHomeDecoration(coverUri: String?, preset: Int) {
        context.dataStore.edit {
            if (coverUri == null) {
                it.remove(KEY_HOME_COVER_URI)
            } else {
                it[KEY_HOME_COVER_URI] = coverUri
                val existing = parseHomeCoverGallery(it[KEY_HOME_COVER_GALLERY]).toMutableList()
                if (existing.none { e -> e.path == coverUri }) {
                    existing.add(HomeCoverEntry(id = UUID.randomUUID().toString(), path = coverUri))
                    it[KEY_HOME_COVER_GALLERY] = coverGalleryAdapter.toJson(existing)
                }
            }
            it[KEY_HOME_PRESET] = preset.toLong()
        }
    }

    suspend fun addHomeCoverEntry(entry: HomeCoverEntry) {
        context.dataStore.edit {
            val current = parseHomeCoverGallery(it[KEY_HOME_COVER_GALLERY]).toMutableList()
            val idx = current.indexOfFirst { e -> e.id == entry.id }
            if (idx >= 0) {
                current[idx] = entry
            } else {
                current.add(entry)
            }
            it[KEY_HOME_COVER_GALLERY] = coverGalleryAdapter.toJson(current)
            it[KEY_HOME_COVER_URI] = entry.path
            it[KEY_HOME_PRESET] = 0L
        }
    }

    suspend fun updateHomeCoverEntry(coverId: String, newPath: String) {
        context.dataStore.edit {
            val current = parseHomeCoverGallery(it[KEY_HOME_COVER_GALLERY]).toMutableList()
            val idx = current.indexOfFirst { e -> e.id == coverId }
            if (idx >= 0) {
                current[idx] = current[idx].copy(path = newPath)
            } else {
                current.add(HomeCoverEntry(id = coverId, path = newPath))
            }
            it[KEY_HOME_COVER_GALLERY] = coverGalleryAdapter.toJson(current)
            it[KEY_HOME_COVER_URI] = newPath
            it[KEY_HOME_PRESET] = 0L
        }
    }

    suspend fun removeHomeCoverEntry(coverId: String) {
        removeHomeCoverEntries(listOf(coverId))
    }

    suspend fun removeHomeCoverEntries(coverIds: Collection<String>) {
        val idSet = coverIds.toSet()
        if (idSet.isEmpty()) return
        context.dataStore.edit {
            val current = parseHomeCoverGallery(it[KEY_HOME_COVER_GALLERY]).filterNot { e -> e.id in idSet }
            it[KEY_HOME_COVER_GALLERY] = coverGalleryAdapter.toJson(current)
            val fallback = current.lastOrNull()?.path
            if (fallback != null) {
                it[KEY_HOME_COVER_URI] = fallback
            } else {
                it.remove(KEY_HOME_COVER_URI)
            }
        }
    }

    suspend fun setHomeCoverMode(mode: String) {
        context.dataStore.edit {
            it[KEY_HOME_COVER_MODE] = if (mode == "SWIPE") "SWIPE" else "AUTO_25S"
        }
    }

    suspend fun setFloatingHomeHearts(enabled: Boolean) {
        context.dataStore.edit {
            it[KEY_FLOATING_HOME_HEARTS] = enabled
        }
    }

    suspend fun setCustomRingtonePath(path: String?) {
        context.dataStore.edit {
            if (path.isNullOrBlank()) {
                it.remove(KEY_CUSTOM_RINGTONE_PATH)
            } else {
                it[KEY_CUSTOM_RINGTONE_PATH] = path
            }
        }
    }

    suspend fun setPendingHeartPulseForHome(pending: Boolean) {
        context.dataStore.edit {
            it[KEY_PENDING_HEART_PULSE_HOME] = pending
        }
    }

    suspend fun resetHomeDecoration() {
        context.dataStore.edit {
            it.remove(KEY_HOME_COVER_URI)
            it.remove(KEY_HOME_COVER_GALLERY)
            it[KEY_HOME_PRESET] = 0L
        }
    }

    suspend fun setChatToggles(walkieTalkie: Boolean, stickerSuggestions: Boolean) {
        context.dataStore.edit {
            it[KEY_WALKIE_TALKIE] = walkieTalkie
            it[KEY_STICKER_SUGGEST] = stickerSuggestions
        }
    }

    suspend fun setSecurityLock(pinEnabled: Boolean, biometricEnabled: Boolean) {
        context.dataStore.edit {
            it[KEY_PIN_LOCK] = pinEnabled
            it[KEY_BIOMETRIC_LOCK] = biometricEnabled
        }
    }

    suspend fun setExtraSettings(tempUnit: String, photoQuality: String, previewDayCount: Boolean) {
        context.dataStore.edit {
            it[KEY_TEMP_UNIT] = tempUnit
            it[KEY_PHOTO_QUALITY] = photoQuality
            it[KEY_PREVIEW_DAY_NOTIF] = previewDayCount
        }
    }

    suspend fun setWebAccessEnabled(enabled: Boolean) {
        context.dataStore.edit {
            it[KEY_WEB_ACCESS_ENABLED] = enabled
        }
    }

    suspend fun setSoundEffectsEnabled(enabled: Boolean) {
        context.dataStore.edit {
            it[KEY_SOUND_EFFECTS_ENABLED] = enabled
        }
    }

    suspend fun setAppMusic(enabled: Boolean, trackId: String? = null) {
        context.dataStore.edit { prefs ->
            prefs[KEY_APP_MUSIC_ENABLED] = enabled
            if (!trackId.isNullOrBlank()) {
                prefs[KEY_APP_MUSIC_TRACK] = trackId
            } else if (enabled && prefs[KEY_APP_MUSIC_TRACK].isNullOrBlank()) {
                prefs[KEY_APP_MUSIC_TRACK] = "DEFAULT"
            }
        }
    }

    suspend fun setAppMusicTrack(trackId: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_APP_MUSIC_TRACK] = trackId.ifBlank { "DEFAULT" }
        }
    }

    suspend fun addOrUpdateTrustedWebDevice(device: TrustedWebDevice) {
        context.dataStore.edit { prefs ->
            val current = parseTrustedWebDevices(prefs[KEY_TRUSTED_WEB_DEVICES]).toMutableList()
            val idx = current.indexOfFirst { it.id == device.id || it.tokenHash == device.tokenHash }
            if (idx >= 0) {
                current[idx] = device
            } else {
                current.add(0, device)
            }
            prefs[KEY_TRUSTED_WEB_DEVICES] = trustedDeviceAdapter.toJson(current.take(20))
        }
    }

    suspend fun touchTrustedWebDevice(tokenHash: String, nowMs: Long = System.currentTimeMillis()) {
        context.dataStore.edit { prefs ->
            val current = parseTrustedWebDevices(prefs[KEY_TRUSTED_WEB_DEVICES]).toMutableList()
            val idx = current.indexOfFirst { it.tokenHash == tokenHash }
            if (idx >= 0) {
                val cur = current[idx]
                if (nowMs - cur.lastSeenAt > 30_000L) {
                    current[idx] = cur.copy(lastSeenAt = nowMs)
                    prefs[KEY_TRUSTED_WEB_DEVICES] = trustedDeviceAdapter.toJson(current)
                }
            }
        }
    }

    suspend fun removeTrustedWebDevice(deviceId: String) {
        context.dataStore.edit { prefs ->
            val filtered = parseTrustedWebDevices(prefs[KEY_TRUSTED_WEB_DEVICES])
                .filterNot { it.id == deviceId }
            prefs[KEY_TRUSTED_WEB_DEVICES] = trustedDeviceAdapter.toJson(filtered)
        }
    }

    suspend fun clearTrustedWebDevices() {
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_TRUSTED_WEB_DEVICES)
        }
    }

    suspend fun toggleHolidayCountry(countryCode: String) {
        if (countryCode != "EG") return
        context.dataStore.edit { prefs ->
            val current = parseHolidayCountries(prefs[KEY_HOLIDAY_COUNTRIES])
            prefs[KEY_HOLIDAY_COUNTRIES] = if ("EG" in current) "NONE" else "EG"
        }
    }

    private fun parseHolidayCountries(raw: String?): Set<String> {
        if (raw == "NONE") return emptySet()
        if (raw.isNullOrBlank()) return setOf("EG")
        val tokens = raw.split(",").map { it.trim().uppercase() }.filter { it.isNotBlank() }
        if (tokens.isEmpty() || "NONE" in tokens) return emptySet()
        return if ("EG" in tokens) setOf("EG") else setOf("EG")
    }

    suspend fun setAlertSettings(
        notifyChat: Boolean,
        notifyCalls: Boolean,
        notifyCalendar: Boolean,
        notifyHeartPulse: Boolean,
        loginAlertEnabled: Boolean
    ) {
        context.dataStore.edit { prefs ->
            prefs[KEY_NOTIFY_CHAT] = notifyChat
            prefs[KEY_NOTIFY_CALLS] = notifyCalls
            prefs[KEY_NOTIFY_CALENDAR] = notifyCalendar
            prefs[KEY_NOTIFY_HEART] = notifyHeartPulse
            prefs[KEY_LOGIN_ALERT] = loginAlertEnabled
        }
    }

    suspend fun recordLastAccess(nowMs: Long = System.currentTimeMillis()) {
        context.dataStore.edit { prefs ->
            if ((prefs[KEY_FIRST_REGISTERED_AT] ?: 0L) == 0L) {
                prefs[KEY_FIRST_REGISTERED_AT] = nowMs
            }
            prefs[KEY_LAST_ACCESS_AT] = nowMs
        }
    }

    suspend fun toggleStickerPack(packId: String) {
        context.dataStore.edit { prefs ->
            val raw = prefs[KEY_STICKER_PACKS]
            val current = if (raw == null) {
                DEFAULT_ENABLED_STICKER_PACKS.toMutableSet()
            } else {
                raw.split(",").filter { it.isNotBlank() }.toMutableSet()
            }
            if (prefs[KEY_STICKER_PACKS_V2_MIGRATED] != true) {
                current.add("baynana_animated")
                current.add("baynana_static")
            }
            if (current.contains(packId)) {
                if (current.size > 1) current.remove(packId)
            } else {
                current.add(packId)
            }
            prefs[KEY_STICKER_PACKS] = current.joinToString(",")
            prefs[KEY_STICKER_PACKS_V2_MIGRATED] = true
        }
    }

    fun serializeSocialLinks(links: List<SocialLinkItem>): String =
        socialAdapter.toJson(links)

    fun parseSocialLinks(json: String?): List<SocialLinkItem> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { socialAdapter.fromJson(json) ?: emptyList() }.getOrDefault(emptyList())
    }

    private fun parseHomeCoverGallery(json: String?): List<HomeCoverEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { coverGalleryAdapter.fromJson(json) ?: emptyList() }.getOrDefault(emptyList())
    }

    private fun parseTrustedWebDevices(json: String?): List<TrustedWebDevice> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { trustedDeviceAdapter.fromJson(json) ?: emptyList() }.getOrDefault(emptyList())
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_LANG_MODE = stringPreferencesKey("lang_mode")
        private val KEY_DEVICE_ID = stringPreferencesKey("device_id")
        private val KEY_MY_NAME = stringPreferencesKey("my_name")
        private val KEY_MY_NICKNAME = stringPreferencesKey("my_nickname")
        private val KEY_MY_AGE = intPreferencesKey("my_age")
        private val KEY_MY_GOV = stringPreferencesKey("my_gov")
        private val KEY_MY_CITY = stringPreferencesKey("my_city")
        private val KEY_MY_LAT = doublePreferencesKey("my_lat")
        private val KEY_MY_LON = doublePreferencesKey("my_lon")
        private val KEY_MY_MOOD = stringPreferencesKey("my_mood")
        private val KEY_MY_STATUS_MSG = stringPreferencesKey("my_status_msg")
        private val KEY_MY_STATUS_EMOJI = stringPreferencesKey("my_status_emoji")
        private val KEY_MY_GENDER = stringPreferencesKey("my_gender")
        private val KEY_MY_WEATHER = stringPreferencesKey("my_weather")
        private val KEY_MY_WEATHER_TEMP = doublePreferencesKey("my_weather_temp")
        private val KEY_MY_WEATHER_MAX = doublePreferencesKey("my_weather_max")
        private val KEY_MY_WEATHER_MIN = doublePreferencesKey("my_weather_min")
        private val KEY_MY_WEATHER_COND = stringPreferencesKey("my_weather_cond")
        private val KEY_MY_LOC = stringPreferencesKey("my_loc")
        private val KEY_MY_BDAY = longPreferencesKey("my_bday")
        private val KEY_MY_SOCIAL = stringPreferencesKey("my_social")
        private val KEY_MY_AVATAR = stringPreferencesKey("my_avatar")
        private val KEY_PARTNER_NAME = stringPreferencesKey("partner_name")
        private val KEY_PARTNER_NICKNAME = stringPreferencesKey("partner_nickname")
        private val KEY_PARTNER_CUSTOM_NICKNAME = stringPreferencesKey("partner_custom_nickname")
        private val KEY_PARTNER_DEVICE = stringPreferencesKey("partner_device")
        private val KEY_PARTNER_MOOD = stringPreferencesKey("partner_mood")
        private val KEY_PARTNER_STATUS_MSG = stringPreferencesKey("partner_status_msg")
        private val KEY_PARTNER_STATUS_EMOJI = stringPreferencesKey("partner_status_emoji")
        private val KEY_PARTNER_GENDER = stringPreferencesKey("partner_gender")
        private val KEY_PARTNER_WEATHER = stringPreferencesKey("partner_weather")
        private val KEY_PARTNER_WEATHER_TEMP = doublePreferencesKey("partner_weather_temp")
        private val KEY_PARTNER_WEATHER_MAX = doublePreferencesKey("partner_weather_max")
        private val KEY_PARTNER_WEATHER_MIN = doublePreferencesKey("partner_weather_min")
        private val KEY_PARTNER_WEATHER_COND = stringPreferencesKey("partner_weather_cond")
        private val KEY_PARTNER_AGE = intPreferencesKey("partner_age")
        private val KEY_PARTNER_BDAY = longPreferencesKey("partner_bday")
        private val KEY_PARTNER_AVATAR = stringPreferencesKey("partner_avatar")
        private val KEY_PARTNER_LOC = stringPreferencesKey("partner_loc")
        private val KEY_PARTNER_SOCIAL = stringPreferencesKey("partner_social")
        private val KEY_LAST_PARTNER_HOST = stringPreferencesKey("last_partner_host")
        private val KEY_LAST_PARTNER_ZT_HOST = stringPreferencesKey("last_partner_zt_host")
        private val KEY_LAST_PARTNER_PORT = intPreferencesKey("last_partner_port")
        private val KEY_IS_PAIRED = booleanPreferencesKey("is_paired")
        private val KEY_LAST_PAIRED_AT = longPreferencesKey("last_paired_at")
        private val KEY_HOME_COVER_URI = stringPreferencesKey("home_cover_uri")
        private val KEY_HOME_PRESET = longPreferencesKey("home_preset")
        private val KEY_HOME_COVER_GALLERY = stringPreferencesKey("home_cover_gallery")
        private val KEY_HOME_COVER_MODE = stringPreferencesKey("home_cover_mode")
        private val KEY_FLOATING_HOME_HEARTS = booleanPreferencesKey("floating_home_hearts")
        private val KEY_WALKIE_TALKIE = booleanPreferencesKey("walkie_talkie")
        private val KEY_STICKER_SUGGEST = booleanPreferencesKey("sticker_suggest")
        private val KEY_PIN_LOCK = booleanPreferencesKey("pin_lock")
        private val KEY_BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        private val KEY_ONBOARDED = booleanPreferencesKey("onboarded")
        private val KEY_TEMP_UNIT = stringPreferencesKey("temp_unit")
        private val KEY_PHOTO_QUALITY = stringPreferencesKey("photo_quality")
        private val KEY_PREVIEW_DAY_NOTIF = booleanPreferencesKey("preview_day_notif")
        private val KEY_CUSTOM_RINGTONE_PATH = stringPreferencesKey("custom_ringtone_path")
        private val KEY_PENDING_HEART_PULSE_HOME = booleanPreferencesKey("pending_heart_pulse_home")
        private val KEY_WEB_ACCESS_ENABLED = booleanPreferencesKey("web_access_enabled")
        private val KEY_TRUSTED_WEB_DEVICES = stringPreferencesKey("trusted_web_devices")
        private val KEY_HOLIDAY_COUNTRIES = stringPreferencesKey("holiday_countries")
        private val KEY_NOTIFY_CHAT = booleanPreferencesKey("notify_chat")
        private val KEY_NOTIFY_CALLS = booleanPreferencesKey("notify_calls")
        private val KEY_NOTIFY_CALENDAR = booleanPreferencesKey("notify_calendar")
        private val KEY_NOTIFY_HEART = booleanPreferencesKey("notify_heart")
        private val KEY_LOGIN_ALERT = booleanPreferencesKey("login_alert")
        private val KEY_FIRST_REGISTERED_AT = longPreferencesKey("first_registered_at")
        private val KEY_LAST_ACCESS_AT = longPreferencesKey("last_access_at")
        private val KEY_STICKER_PACKS = stringPreferencesKey("sticker_packs")
        private val KEY_STICKER_PACKS_V2_MIGRATED = booleanPreferencesKey("sticker_packs_v2_migrated")
        private val KEY_SOUND_EFFECTS_ENABLED = booleanPreferencesKey("sound_effects_enabled")
        private val KEY_APP_MUSIC_ENABLED = booleanPreferencesKey("app_music_enabled")
        private val KEY_APP_MUSIC_TRACK = stringPreferencesKey("app_music_track")
        private val KEY_PRIVATE_RELAY_ENABLED = booleanPreferencesKey("private_relay_enabled")
        private val KEY_PRIVATE_RELAY_URL = stringPreferencesKey("private_relay_url")
    }
}
