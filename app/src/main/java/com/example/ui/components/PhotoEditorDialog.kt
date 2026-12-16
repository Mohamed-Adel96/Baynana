package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.toColorInt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Title
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.audio.AppSoundEffect
import com.example.core.audio.LocalSoundEffects
import com.example.core.weather.EgyptLocationsCatalog
import com.example.ui.stickers.RomanticStickerCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.roundToInt

enum class EditorFontStyle(val labelAr: String, val labelEn: String) {
    CLASSIC("عادي", "Classic"),
    BOLD("عريض", "Bold"),
    SERIF("أنيق", "Serif"),
    MONO("كاتبة", "Typewriter"),
    CURSIVE("يدوي", "Hand"),
    HIGHLIGHT("خلفية", "Neon Pill")
}

internal data class EmojiCategory(
    val id: String,
    val icon: String,
    val nameAr: String,
    val nameEn: String,
    val emojis: List<String>
)

internal object SafeEmojiCatalog {
    val FORBIDDEN_EMOJIS: Set<String> = setOf(
        "🇮🇱",
        "\uD83C\uDDEE\uD83C\uDDF1",
        "🏳️‍🌈",
        "\uD83C\uDFF3\uFE0F\u200D\uD83C\uDF08",
        "\uD83C\uDFF3\u200D\uD83C\uDF08",
        "🏳️‍⚧️",
        "\uD83C\uDFF3\uFE0F\u200D\u26A7\uFE0F",
        "\uD83C\uDFF3\u200D\u26A7"
    )

    private fun isForbidden(emoji: String): Boolean {
        if (emoji.isBlank() || emoji in FORBIDDEN_EMOJIS) return true
        // Israel regional indicator sequence U+1F1EE U+1F1F1
        if (emoji.contains("\uD83C\uDDEE\uD83C\uDDF1")) return true
        // Rainbow / Transgender / Pride flag sequences
        if (emoji.contains("\uD83C\uDFF3") && (emoji.contains("\uD83C\uDF08") || emoji.contains("\u26A7"))) return true
        return false
    }

    private fun sanitize(raw: List<String>): List<String> =
        raw.filter { !isForbidden(it) }.distinct()

    val categories: List<EmojiCategory> = listOf(
        EmojiCategory(
            id = "smileys",
            icon = "😍",
            nameAr = "وجوه",
            nameEn = "Smileys",
            emojis = sanitize(
                listOf(
                    "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂", "🙂", "🙃",
                    "🫠", "😉", "😊", "😇", "🥰", "😍", "🤩", "😘", "😗", "☺️",
                    "😚", "😙", "🥲", "😋", "😛", "😜", "🤪", "😝", "🤑", "🤗",
                    "🤭", "🫢", "🫣", "🤫", "🤔", "🫡", "🤐", "🤨", "😐", "😑",
                    "😶", "🫥", "😶‍🌫️", "😏", "😒", "🙄", "😬", "😮‍💨", "🤥", "🫨",
                    "😌", "😔", "😪", "🤤", "😴", "😷", "🤒", "🤕", "🤢", "🤮",
                    "🤧", "🥵", "🥶", "🥴", "😵", "😵‍💫", "🤯", "🤠", "🥳", "🥸",
                    "😎", "🤓", "🧐", "😕", "🫤", "😟", "🙁", "☹️", "😮", "😯",
                    "😲", "😳", "🥺", "🥹", "😦", "😧", "😨", "😰", "😥", "😢",
                    "😭", "😱", "😖", "😣", "😞", "😓", "😩", "😫", "🥱", "😤",
                    "😡", "😠", "🤬", "😈", "👿", "💀", "☠️", "💩", "🤡", "👹",
                    "👺", "👻", "👽", "👾", "🤖", "😺", "😸", "😹", "😻", "😼",
                    "😽", "🙀", "😿", "😾", "🙈", "🙉", "🙊"
                )
            )
        ),
        EmojiCategory(
            id = "people",
            icon = "🫶",
            nameAr = "أشخاص وإشارات",
            nameEn = "People",
            emojis = sanitize(
                listOf(
                    "👋", "🤚", "🖐️", "✋", "🖖", "🫱", "🫲", "🫳", "🫴", "👌",
                    "🤌", "🤏", "✌️", "🤞", "🫰", "🤟", "🤘", "🤙", "👈", "👉",
                    "👆", "🖕", "👇", "☝️", "🫵", "👍", "👎", "✊", "👊", "🤛",
                    "🤜", "👏", "🙌", "🫶", "👐", "🤲", "🤝", "🙏", "✍️", "💅",
                    "🤳", "💪", "🦾", "🦿", "🦵", "🦶", "👂", "🦻", "👃", "🧠",
                    "🫀", "🫁", "🦷", "🦴", "👀", "👁️", "👅", "👄", "🫦", "👶",
                    "🧒", "👦", "👧", "🧑", "👱", "👨", "🧔", "👩", "🧓", "👴",
                    "👵", "🙍", "🙎", "🙅", "🙆", "💁", "🙋", "🧏", "🙇", "🤦",
                    "🤷", "👮", "🕵️", "💂", "🥷", "👷", "🫅", "🤴", "👸", "👳",
                    "👲", "🧕", "🤵", "👰", "🤰", "🫄", "🤱", "👼", "🎅", "🤶",
                    "🦸", "🦹", "🧙", "🧚", "🧛", "🧜", "🧝", "🧞", "🧟", "💆",
                    "💇", "🚶", "🏃", "💃", "🕺", "👯", "🧘", "🛀", "🛌", "🫂",
                    "💏", "👩‍❤️‍👨", "💑", "👩‍❤️‍💋‍👨", "👪", "👣"
                )
            )
        ),
        EmojiCategory(
            id = "nature",
            icon = "🌸",
            nameAr = "حيوانات وطبيعة",
            nameEn = "Nature",
            emojis = sanitize(
                listOf(
                    "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼", "🐻‍❄️", "🐨",
                    "🐯", "🦁", "🐮", "🐷", "🐽", "🐸", "🐵", "🙈", "🙉", "🙊",
                    "🐒", "🐔", "🐧", "🐦", "🐤", "🐣", "🐥", "🦆", "🦅", "🦉",
                    "🦇", "🐺", "🐗", "🐴", "🦄", "🐝", "🪱", "🐛", "🦋", "🐌",
                    "🐞", "🐜", "🪰", "🪲", "🪳", "🦟", "🦗", "🕷️", "🕸️", "🦂",
                    "🐢", "🐍", "🦎", "🦖", "🦕", "🐙", "🦑", "🦐", "🦞", "🦀",
                    "🐡", "🐠", "🐟", "🐬", "🐳", "🐋", "🦈", "🦭", "🐊", "🐅",
                    "🐆", "🦓", "🦍", "🦧", "🐘", "🦛", "🦏", "🐪", "🐫", "🦒",
                    "🦘", "🦬", "🐃", "🐂", "🐄", "🐎", "🐖", "🐏", "🐑", "🦙",
                    "🐐", "🦌", "🐕", "🐩", "🦮", "🐈", "🐈‍⬛", "🪶", "🐓", "🦃",
                    "🦚", "🦜", "🦢", "🦩", "🕊️", "🐇", "🦝", "🦨", "🦡", "🦦",
                    "🦥", "🐁", "🐀", "🐿️", "🦔", "🐾", "🐉", "🐲", "🌵", "🎄",
                    "🌲", "🌳", "🌴", "🪵", "🌱", "🌿", "☘️", "🍀", "🎍", "🪴",
                    "🎋", "🍃", "🍂", "🍁", "🍄", "🐚", "🪨", "🌾", "💐", "🌷",
                    "🌹", "🥀", "🪷", "🌺", "🌸", "🌼", "🌻", "🌞", "🌝", "🌛",
                    "🌜", "🌚", "🌕", "🌖", "🌗", "🌘", "🌑", "🌒", "🌓", "🌔",
                    "🌙", "🌎", "🌍", "🌏", "🪐", "💫", "⭐", "🌟", "✨", "⚡",
                    "☄️", "💥", "🔥", "🌪️", "🌈", "☀️", "🌤️", "⛅", "🌥️", "☁️",
                    "🌦️", "🌧️", "⛈️", "🌩️", "🌨️", "❄️", "☃️", "⛄", "🌬️", "💨",
                    "💧", "💦", "🫧", "☔", "☂️", "🌊", "🌫️"
                )
            )
        ),
        EmojiCategory(
            id = "food",
            icon = "🍓",
            nameAr = "طعام وشراب",
            nameEn = "Food",
            emojis = sanitize(
                listOf(
                    "🍇", "🍈", "🍉", "🍊", "🍋", "🍌", "🍍", "🥭", "🍎", "🍏",
                    "🍐", "🍑", "🍒", "🍓", "🫐", "🥝", "🍅", "🫒", "🥥", "🥑",
                    "🍆", "🥔", "🥕", "🌽", "🌶️", "🫑", "🥒", "🥬", "🥦", "🧄",
                    "🧅", "🍄", "🥜", "🫘", "🌰", "🍞", "🥐", "🥖", "🫓", "🥨",
                    "🥯", "🥞", "🧇", "🧀", "🍖", "🍗", "🥩", "🍔", "🍟", "🍕",
                    "🌭", "🥪", "🌮", "🌯", "🫔", "🥙", "🧆", "🥚", "🍳", "🥘",
                    "🍲", "🫕", "🥣", "🥗", "🍿", "🧈", "🧂", "🥫", "🍱", "🍘",
                    "🍙", "🍚", "🍛", "🍜", "🍝", "🍠", "🍢", "🍣", "🍤", "🍥",
                    "🥮", "🍡", "🥟", "🥠", "🥡", "🦪", "🍦", "🍧", "🍨", "🍩",
                    "🍪", "🎂", "🍰", "🧁", "🥧", "🍫", "🍬", "🍭", "🍮", "🍯",
                    "🍼", "🥛", "☕", "🫖", "🍵", "🍶", "🍾", "🍷", "🍸", "🍹",
                    "🍺", "🍻", "🥂", "🥃", "🫗", "🥤", "🧋", "🧃", "🧉", "🧊"
                )
            )
        ),
        EmojiCategory(
            id = "activities",
            icon = "🎉",
            nameAr = "أنشطة",
            nameEn = "Activities",
            emojis = sanitize(
                listOf(
                    "🎃", "🎄", "🎆", "🎇", "🧨", "✨", "🎈", "🎉", "🎊", "🎋",
                    "🎍", "🎎", "🎏", "🎐", "🎑", "🧧", "🎀", "🎁", "🎗️", "🎟️",
                    "🎫", "🎖️", "🏆", "🏅", "🥇", "🥈", "🥉", "⚽", "⚾", "🥎",
                    "🏀", "🏐", "🏈", "🏉", "🎾", "🥏", "🎳", "🏏", "🏑", "🏒",
                    "🥍", "🏓", "🏸", "🥊", "🥋", "🥅", "⛳", "⛸️", "🎣", "🤿",
                    "🎽", "🎿", "🛷", "🥌", "🎯", "🪀", "🪁", "🎱", "🔮", "🪄",
                    "🎮", "🕹️", "🎰", "🎲", "🧩", "🧸", "🪅", "🪩", "🪆", "♠️",
                    "♥️", "♦️", "♣️", "♟️", "🃏", "🀄", "🎴", "🎭", "🖼️", "🎨",
                    "🧵", "🪡", "🧶", "🪢", "🎼", "🎵", "🎶", "🎙️", "🎚️", "🎛️",
                    "🎤", "🎧", "📻", "🎷", "🪗", "🎸", "🎹", "🎺", "🎻", "🪕",
                    "🥁", "🪘", "🎬"
                )
            )
        ),
        EmojiCategory(
            id = "travel",
            icon = "✈️",
            nameAr = "سفر وأماكن",
            nameEn = "Travel",
            emojis = sanitize(
                listOf(
                    "🌍", "🌎", "🌏", "🌐", "🗺️", "🧭", "🏔️", "⛰️", "🌋", "🗻",
                    "🏕️", "🏖️", "🏜️", "🏝️", "🏞️", "🏟️", "🏛️", "🏗️", "🧱", "🪨",
                    "🪵", "🛖", "🏘️", "🏚️", "🏠", "🏡", "🏢", "🏣", "🏤", "🏥",
                    "🏦", "🏨", "🏩", "🏪", "🏫", "🏬", "🏭", "🏯", "🏰", "💒",
                    "🗼", "🗽", "🕌", "🛕", "🕍", "⛩️", "🕋", "⛲", "⛺", "🌁",
                    "🌃", "🏙️", "🌄", "🌅", "🌆", "🌇", "🌉", "♨️", "🎠", "🛝",
                    "🎡", "🎢", "💈", "🎪", "🚂", "🚃", "🚄", "🚅", "🚆", "🚇",
                    "🚈", "🚉", "🚊", "🚝", "🚞", "🚋", "🚌", "🚍", "🚎", "🚐",
                    "🚑", "🚒", "🚓", "🚔", "🚕", "🚖", "🚗", "🚘", "🚙", "🛻",
                    "🚚", "🚛", "🚜", "🏎️", "🏍️", "🛵", "🦽", "🦼", "🛺", "🚲",
                    "🛴", "🛹", "🛼", "🚏", "🛣️", "🛤️", "🛢️", "⛽", "🛞", "🚨",
                    "🚥", "🚦", "🛑", "🚧", "⚓", "🛟", "⛵", "🛶", "🚤", "🛳️",
                    "⛴️", "🛥️", "🚢", "✈️", "🛩️", "🛫", "🛬", "🪂", "💺", "🚁",
                    "🚟", "🚠", "🚡", "🛰️", "🚀", "🛸"
                )
            )
        ),
        EmojiCategory(
            id = "objects",
            icon = "📸",
            nameAr = "أغراض",
            nameEn = "Objects",
            emojis = sanitize(
                listOf(
                    "⌚", "📱", "📲", "💻", "⌨️", "🖥️", "🖨️", "🖱️", "🖲️", "🕹️",
                    "🗜️", "💽", "💾", "💿", "📀", "📼", "📷", "📸", "📹", "🎥",
                    "📽️", "🎞️", "📞", "☎️", "📟", "📠", "📺", "📻", "🧭", "⏱️",
                    "⏲️", "⏰", "🕰️", "⌛", "⏳", "📡", "🔋", "🪫", "🔌", "💡",
                    "🔦", "🕯️", "🪔", "🧯", "💰", "🪙", "💴", "💵", "💶", "💷",
                    "💸", "💳", "🧾", "💎", "⚖️", "🪜", "🧰", "🪛", "🔧", "🔨",
                    "⚒️", "🛠️", "⛏️", "🪚", "🔩", "⚙️", "🪤", "🧲", "🔫", "💣",
                    "🧨", "🪓", "🔪", "🗡️", "⚔️", "🛡️", "🚬", "⚰️", "🪦", "⚱️",
                    "🏺", "🔮", "📿", "🧿", "💈", "⚗️", "🔭", "🔬", "🕳️", "🩹",
                    "🩺", "💊", "💉", "🩸", "🧬", "🦠", "🧫", "🧪", "🌡️", "🧹",
                    "🧺", "🧻", "🚽", "🚰", "🚿", "🛁", "🧼", "🫧", "🪥", "🧽",
                    "🛎️", "🔑", "🗝️", "🚪", "🪑", "🛋️", "🛏️", "🛌", "🧸", "🖼️",
                    "🛍️", "🎀", "🎁", "🎈", "🎏", "✉️", "📩", "📨", "📧", "💌",
                    "📥", "📤", "📦", "🏷️", "🪧", "📪", "📫", "📬", "📭", "📮",
                    "📯", "📜", "📃", "📄", "📑", "🧾", "📊", "📈", "📉", "🗒️",
                    "🗓️", "📆", "📅", "🗑️", "📇", "🗃️", "🗳️", "🗄️", "📋", "📁",
                    "📂", "🗂️", "🗞️", "📰", "📓", "📔", "📒", "📕", "📗", "📘",
                    "📙", "📚", "📖", "🔖", "🧷", "🔗", "📎", "🖇️", "📐", "📏",
                    "🧮", "📌", "📍", "✂️", "🖊️", "🖋️", "✒️", "🖌️", "🖍️", "📝",
                    "✏️", "🔍", "🔎", "🔏", "🔐", "🔒", "🔓", "👑", "👒", "🎓",
                    "🧢", "🪖", "💄", "💍", "💼", "👜", "👝", "🎒", "🧳", "🕶️", "👓"
                )
            )
        ),
        EmojiCategory(
            id = "symbols",
            icon = "❤️",
            nameAr = "رموز",
            nameEn = "Symbols",
            emojis = sanitize(
                listOf(
                    "❤️", "🩷", "🧡", "💛", "💚", "💙", "🩵", "💜", "🤎", "🖤",
                    "🩶", "🤍", "💔", "❤️‍🔥", "❤️‍🩹", "❣️", "💕", "💞", "💓", "💗",
                    "💖", "💘", "💝", "💟", "☮️", "✝️", "☪️", "🕉️", "☸️", "🪯",
                    "✡️", "🔯", "🕎", "☯️", "☦️", "🛐", "⛎", "♈", "♉", "♊",
                    "♋", "♌", "♍", "♎", "♏", "♐", "♑", "♒", "♓", "🆔",
                    "⚛️", "🉑", "☢️", "☣️", "📴", "📳", "🈶", "🈚", "🈸", "🈺",
                    "🈷️", "✴️", "🆚", "💮", "🉐", "㊙️", "㊗️", "🈴", "🈵", "🈹",
                    "🈲", "🅰️", "🅱️", "🆎", "🆑", "🅾️", "🆘", "❌", "⭕", "🛑",
                    "⛔", "📛", "🚫", "💯", "💢", "♨️", "🚷", "🚯", "🚳", "🚱",
                    "🔞", "📵", "🚭", "❗", "❕", "❓", "❔", "‼️", "⁉️", "🔅",
                    "🔆", "〽️", "⚠️", "🚸", "🔱", "⚜️", "🔰", "♻️", "✅", "🈯",
                    "💹", "❇️", "✳️", "❎", "🌐", "💠", "Ⓜ️", "🌀", "💤", "🏧",
                    "🚾", "♿", "🅿️", "🛗", "🛂", "🛃", "🛄", "🛅", "🚹", "🚺",
                    "🚼", "⚧️", "🚻", "🚮", "🎦", "📶", "🛜", "🔣", "ℹ️", "🔤",
                    "🔡", "🔠", "🔢", "#️⃣", "*️⃣", "0️⃣", "1️⃣", "2️⃣", "3️⃣", "4️⃣",
                    "5️⃣", "6️⃣", "7️⃣", "8️⃣", "9️⃣", "🔟", "🔼", "🔽", "◀️", "▶️",
                    "⏸️", "⏹️", "⏺️", "⏏️", "⏮️", "⏭️", "⏯️", "🔀", "🔁", "🔂",
                    "⬆️", "↗️", "➡️", "↘️", "⬇️", "↙️", "⬅️", "↖️", "↕️", "↔️",
                    "↩️", "↪️", "⤴️", "⤵️", "🔃", "🔄", "🔙", "🔚", "🔛", "🔜",
                    "🔝", "➕", "➖", "➗", "✖️", "♾️", "💲", "💱", "™️", "©️",
                    "®️", "✔️", "☑️", "🔘", "🔴", "🟠", "🟡", "🟢", "🔵", "🟣",
                    "⚫", "⚪", "🟤", "🔺", "🔻", "🔸", "🔹", "🔶", "🔷", "🔳",
                    "🔲", "▪️", "▫️", "◾", "◽", "◼️", "◻️", "🟥", "🟧", "🟨",
                    "🟩", "🟦", "🟪", "⬛", "⬜", "🟫", "🔇", "🔈", "🔉", "🔊",
                    "🔔", "🔕", "📣", "📢", "💬", "💭", "🗯️", "♠️", "♣️", "♥️",
                    "♦️", "🃏", "🎴", "🀄", "🕐", "🕑", "🕒", "🕓", "🕔", "🕕",
                    "🕖", "🕗", "🕘", "🕙", "🕚", "🕛"
                )
            )
        ),
        EmojiCategory(
            id = "flags",
            icon = "🇪🇬",
            nameAr = "أعلام",
            nameEn = "Flags",
            emojis = sanitize(
                listOf(
                    "🏁", "🚩", "🎌", "🏴", "🏳️", "🏴‍☠️",
                    "🇪🇬", "🇵🇸", "🇸🇦", "🇦🇪", "🇰🇼", "🇶🇦", "🇧🇭", "🇴🇲", "🇯🇴", "🇱🇧",
                    "🇸🇾", "🇮🇶", "🇲🇦", "🇹🇳", "🇩🇿", "🇱🇾", "🇸🇩", "🇾🇪", "🇲🇷", "🇸🇴",
                    "🇩🇯", "🇰🇲", "🇹🇷", "🇫🇷", "🇬🇧", "🇮🇹", "🇪🇸", "🇩🇪", "🇵🇹", "🇬🇷",
                    "🇨🇭", "🇳🇱", "🇧🇪", "🇦🇹", "🇸🇪", "🇳🇴", "🇩🇰", "🇫🇮", "🇮🇪", "🇵🇱",
                    "🇷🇺", "🇺🇦", "🇺🇸", "🇨🇦", "🇲🇽", "🇧🇷", "🇦🇷", "🇨🇴", "🇨🇱", "🇵🇪",
                    "🇯🇵", "🇰🇷", "🇨🇳", "🇹🇼", "🇹🇭", "🇻🇳", "🇲🇾", "🇮🇩", "🇸🇬", "🇵🇭",
                    "🇮🇳", "🇵🇰", "🇧🇩", "🇱🇰", "🇦🇫", "🇮🇷", "🇦🇺", "🇳🇿", "🇿🇦", "🇳🇬",
                    "🇰🇪", "🇪🇹", "🇬🇭", "🇸🇳"
                )
            )
        )
    )

    val allEmojis: List<String> by lazy {
        categories.flatMap { it.emojis }.filter { !isForbidden(it) }
    }
}

@Composable
fun SafeEmojiPickerDialog(
    isArabic: Boolean,
    onSelectEmoji: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedCategoryId by remember { mutableStateOf(SafeEmojiCatalog.categories.first().id) }
    val activeCategory = remember(selectedCategoryId) {
        SafeEmojiCatalog.categories.firstOrNull { it.id == selectedCategoryId }
            ?: SafeEmojiCatalog.categories.first()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isArabic) "اختر إيموجي" else "Pick Emoji") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(SafeEmojiCatalog.categories, key = { it.id }) { cat ->
                        FilterChip(
                            selected = cat.id == activeCategory.id,
                            onClick = { selectedCategoryId = cat.id },
                            label = {
                                Text(
                                    "${cat.icon} ${if (isArabic) cat.nameAr else cat.nameEn}",
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                ) {
                    items(activeCategory.emojis) { emoji ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSelectEmoji(emoji)
                                    onDismiss()
                                }
                        ) {
                            Text(
                                text = emoji,
                                fontSize = 26.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isArabic) "إغلاق" else "Close")
            }
        }
    )
}

private enum class EditorTool {
    NONE,
    BRUSH,
    TEXT,
    EMOJI,
    STICKER,
    LOCATION
}

private data class DoodleStroke(
    val points: List<Offset>,
    val color: Color,
    val strokeWidthRatio: Float = 0.012f
)

private data class TextStickerItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val normX: Float = 0.5f,
    val normY: Float = 0.5f,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val fontSizeSp: Float = 26f,
    val color: Color = Color.White,
    val outlineColor: Color = Color.Black,
    val hasOutline: Boolean = true,
    val hasBorderFrame: Boolean = false,
    val borderFrameColor: Color = Color.White,
    val boxWidthScale: Float = 1f,
    val boxHeightScale: Float = 1f,
    val fontStyle: EditorFontStyle = EditorFontStyle.BOLD
)

private data class EmojiStickerItem(
    val id: String = UUID.randomUUID().toString(),
    val emoji: String,
    val normX: Float = 0.5f,
    val normY: Float = 0.4f,
    val scale: Float = 1f,
    val rotation: Float = 0f
)

private data class RomanticStickerItem(
    val id: String = UUID.randomUUID().toString(),
    val stickerId: String,
    val emoji: String,
    val labelAr: String,
    val labelEn: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val assetPathAr: String? = null,
    val assetPathEn: String? = null,
    val normX: Float = 0.5f,
    val normY: Float = 0.6f,
    val scale: Float = 1f,
    val rotation: Float = 0f
)

private data class LocationStickerItem(
    val id: String = UUID.randomUUID().toString(),
    val locationName: String,
    val normX: Float = 0.5f,
    val normY: Float = 0.82f,
    val scale: Float = 1f,
    val rotation: Float = 0f
)

private data class PhotoOverlayItem(
    val id: String = UUID.randomUUID().toString(),
    val bitmap: Bitmap,
    val normX: Float = 0.5f,
    val normY: Float = 0.5f,
    val scale: Float = 1f,
    val rotation: Float = 0f
)

private data class EditorSnapshot(
    val strokes: List<DoodleStroke>,
    val overlayPhotos: List<PhotoOverlayItem>,
    val texts: List<TextStickerItem>,
    val emojis: List<EmojiStickerItem>,
    val romanticStickers: List<RomanticStickerItem>,
    val locations: List<LocationStickerItem>
)

private val EditorColors = listOf(
    Color(0xFFFFFFFF),
    Color(0xFF1F1B1D),
    Color(0xFFE56B82),
    Color(0xFFFF4D6D),
    Color(0xFFFFB703),
    Color(0xFF8ECAE6),
    Color(0xFF4CAF50),
    Color(0xFF9C27B0),
    Color(0xFFFF7043),
    Color(0xFFF48FB1),
    Color(0xFF26A69A),
    Color(0xFF5C6BC0)
)

@Composable
fun PhotoEditorDialog(
    imageUri: Uri,
    isArabic: Boolean,
    saveText: String,
    cancelText: String,
    onSavedEditedPath: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val playSound = LocalSoundEffects.current

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var rotationDegrees by remember { mutableIntStateOf(0) }
    var activeTool by remember { mutableStateOf(EditorTool.NONE) }
    var selectedColor by remember { mutableStateOf(EditorColors[0]) }
    var brushSizeRatio by remember { mutableFloatStateOf(0.012f) }

    val strokes = remember { mutableStateListOf<DoodleStroke>() }
    val overlayPhotos = remember { mutableStateListOf<PhotoOverlayItem>() }
    val textStickers = remember { mutableStateListOf<TextStickerItem>() }
    val emojiStickers = remember { mutableStateListOf<EmojiStickerItem>() }
    val romanticStickers = remember { mutableStateListOf<RomanticStickerItem>() }
    val locationStickers = remember { mutableStateListOf<LocationStickerItem>() }

    val undoStack = remember { mutableStateListOf<EditorSnapshot>() }
    val redoStack = remember { mutableStateListOf<EditorSnapshot>() }

    var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var selectedStickerId by remember { mutableStateOf<String?>(null) }

    var showTextComposer by remember { mutableStateOf(false) }
    var editingTextItem by remember { mutableStateOf<TextStickerItem?>(null) }
    var selectedEmojiCategoryIdx by remember { mutableIntStateOf(0) }
    var stickerCategoryTab by remember { mutableIntStateOf(0) } // 0 = Static, 1 = Animated
    var showLocationDialog by remember { mutableStateOf(false) }
    var customLocationInput by remember { mutableStateOf("") }

    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
    var isSaving by remember { mutableStateOf(false) }

    var isDraggingOverlay by remember { mutableStateOf(false) }
    var dragPointerWindow by remember { mutableStateOf(Offset.Zero) }
    var trashBoundsWindow by remember { mutableStateOf<Rect?>(null) }
    val isHoveringTrash = remember(isDraggingOverlay, dragPointerWindow, trashBoundsWindow) {
        isDraggingOverlay && trashBoundsWindow?.inflate(44f)?.contains(dragPointerWindow) == true
    }

    fun pushUndoCheckpoint() {
        val snap = EditorSnapshot(
            strokes = strokes.toList(),
            overlayPhotos = overlayPhotos.toList(),
            texts = textStickers.toList(),
            emojis = emojiStickers.toList(),
            romanticStickers = romanticStickers.toList(),
            locations = locationStickers.toList()
        )
        undoStack.add(snap)
        if (undoStack.size > 40) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun removeOverlayById(targetId: String) {
        pushUndoCheckpoint()
        overlayPhotos.removeAll { it.id == targetId }
        textStickers.removeAll { it.id == targetId }
        emojiStickers.removeAll { it.id == targetId }
        romanticStickers.removeAll { it.id == targetId }
        locationStickers.removeAll { it.id == targetId }
        if (selectedStickerId == targetId) selectedStickerId = null
        playSound(AppSoundEffect.TAP)
    }

    fun applySnapshot(snap: EditorSnapshot) {
        strokes.clear()
        strokes.addAll(snap.strokes)
        overlayPhotos.clear()
        overlayPhotos.addAll(snap.overlayPhotos)
        textStickers.clear()
        textStickers.addAll(snap.texts)
        emojiStickers.clear()
        emojiStickers.addAll(snap.emojis)
        romanticStickers.clear()
        romanticStickers.addAll(snap.romanticStickers)
        locationStickers.clear()
        locationStickers.addAll(snap.locations)
        selectedStickerId = null
    }

    fun performUndo() {
        if (undoStack.isEmpty()) return
        val current = EditorSnapshot(
            strokes = strokes.toList(),
            overlayPhotos = overlayPhotos.toList(),
            texts = textStickers.toList(),
            emojis = emojiStickers.toList(),
            romanticStickers = romanticStickers.toList(),
            locations = locationStickers.toList()
        )
        redoStack.add(current)
        val prev = undoStack.removeAt(undoStack.lastIndex)
        applySnapshot(prev)
    }

    fun performRedo() {
        if (redoStack.isEmpty()) return
        val current = EditorSnapshot(
            strokes = strokes.toList(),
            overlayPhotos = overlayPhotos.toList(),
            texts = textStickers.toList(),
            emojis = emojiStickers.toList(),
            romanticStickers = romanticStickers.toList(),
            locations = locationStickers.toList()
        )
        undoStack.add(current)
        val next = redoStack.removeAt(redoStack.lastIndex)
        applySnapshot(next)
    }

    val addPhotoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { pickedUri ->
        if (pickedUri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { decodeSampledBitmap(context, pickedUri, 1080) }
                if (bmp != null) {
                    pushUndoCheckpoint()
                    val created = PhotoOverlayItem(bitmap = bmp)
                    overlayPhotos.add(created)
                    selectedStickerId = created.id
                    activeTool = EditorTool.NONE
                }
            }
        }
    }

    LaunchedEffect(imageUri) {
        sourceBitmap = withContext(Dispatchers.IO) { decodeSampledBitmap(context, imageUri, 1920) }
    }

    // IMPORTANT: Rotation applies ONLY to the underlying image bitmap, never to overlays/texts/emojis!
    val displayBitmap = remember(sourceBitmap, rotationDegrees) {
        val bmp = sourceBitmap ?: return@remember null
        if (rotationDegrees % 360 == 0) bmp
        else rotateBitmap(bmp, rotationDegrees.toFloat())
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
            color = Color(0xFF141113)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = cancelText, tint = Color.White)
                    }
                    Text(
                        text = if (isArabic) "تعديل الصورة" else "Edit Photo",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Button(
                        enabled = displayBitmap != null && !isSaving,
                        onClick = {
                            val bmp = displayBitmap ?: return@Button
                            isSaving = true
                            scope.launch {
                                val savedPath = withContext(Dispatchers.IO) {
                                    renderAndSaveEditedBitmap(
                                        context = context,
                                        base = bmp,
                                        strokes = strokes.toList(),
                                        overlayPhotos = overlayPhotos.toList(),
                                        texts = textStickers.toList(),
                                        emojis = emojiStickers.toList(),
                                        romanticStickers = romanticStickers.toList(),
                                        locations = locationStickers.toList(),
                                        canvasSize = canvasSize,
                                        isArabic = isArabic
                                    )
                                }
                                isSaving = false
                                if (savedPath != null) {
                                    playSound(AppSoundEffect.PHOTO_SAVED)
                                    onSavedEditedPath(savedPath)
                                }
                                onDismiss()
                            }
                        },
                        modifier = Modifier.testTag("photo_editor_save_button")
                    ) {
                        Text(saveText)
                    }
                }

                // Canvas + Interactive Stickers Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (displayBitmap != null) {
                        val ratio = (displayBitmap.width.toFloat() / displayBitmap.height.coerceAtLeast(1)).coerceIn(0.45f, 2.2f)
                        val contentDir = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
                        // Force LTR on interactive canvas so X pan gestures and normalized offsets match visual screen & exported bitmap 1:1
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(ratio)
                                    .clip(RoundedCornerShape(18.dp))
                                    .onSizeChanged { canvasSize = it }
                                    .pointerInput(activeTool, selectedColor, brushSizeRatio) {
                                        if (activeTool != EditorTool.BRUSH) return@pointerInput
                                        detectDragGestures(
                                            onDragStart = { start ->
                                                selectedStickerId = null
                                                activePoints = listOf(start)
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                activePoints = activePoints + change.position
                                            },
                                            onDragEnd = {
                                                if (activePoints.size >= 2) {
                                                    pushUndoCheckpoint()
                                                    strokes.add(
                                                        DoodleStroke(
                                                            points = activePoints,
                                                            color = selectedColor,
                                                            strokeWidthRatio = brushSizeRatio
                                                        )
                                                    )
                                                }
                                                activePoints = emptyList()
                                            },
                                            onDragCancel = { activePoints = emptyList() }
                                        )
                                    }
                                    .clickable(enabled = activeTool != EditorTool.BRUSH) {
                                        selectedStickerId = null
                                    }
                            ) {
                                val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                                val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                                Image(
                                    bitmap = displayBitmap.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )

                                // Doodle layer
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val drawPathList: (DoodleStroke) -> Unit = { stroke ->
                                        if (stroke.points.size >= 2) {
                                            val path = Path().apply {
                                                moveTo(stroke.points.first().x, stroke.points.first().y)
                                                for (i in 1 until stroke.points.size) {
                                                    lineTo(stroke.points[i].x, stroke.points[i].y)
                                                }
                                            }
                                            drawPath(
                                                path = path,
                                                color = stroke.color,
                                                style = Stroke(
                                                    width = (size.minDimension * stroke.strokeWidthRatio).coerceAtLeast(4f),
                                                    cap = StrokeCap.Round,
                                                    join = StrokeJoin.Round
                                                )
                                            )
                                        }
                                    }
                                    strokes.forEach(drawPathList)
                                    if (activePoints.size >= 2) {
                                        drawPathList(DoodleStroke(activePoints, selectedColor, brushSizeRatio))
                                    }
                                }

                                // Added Photo Overlay Layers (pinch-to-zoom, rotate, drag anywhere)
                                overlayPhotos.forEachIndexed { idx, photo ->
                                    val isSelected = selectedStickerId == photo.id
                                    val baseMaxDp = 136f * photo.scale
                                    val imgRatio = photo.bitmap.width.toFloat() / photo.bitmap.height.coerceAtLeast(1)
                                    val wDp = if (imgRatio >= 1f) baseMaxDp else baseMaxDp * imgRatio
                                    val hDp = if (imgRatio >= 1f) baseMaxDp / imgRatio else baseMaxDp
                                    DraggableStickerContainer(
                                        normX = photo.normX,
                                        normY = photo.normY,
                                        rotationDegrees = photo.rotation,
                                        boxWidthPx = boxW,
                                        boxHeightPx = boxH,
                                        isSelected = isSelected,
                                        onTap = { selectedStickerId = photo.id },
                                        onTransform = { dx, dy, zoom, rotationDelta ->
                                            val cur = overlayPhotos.getOrNull(idx) ?: return@DraggableStickerContainer
                                            overlayPhotos[idx] = cur.copy(
                                                normX = (cur.normX + dx / boxW).coerceIn(0.05f, 0.95f),
                                                normY = (cur.normY + dy / boxH).coerceIn(0.05f, 1.35f),
                                                scale = (cur.scale * zoom).coerceIn(0.35f, 4.0f),
                                                rotation = cur.rotation + rotationDelta
                                            )
                                        },
                                        onDragStateChange = { dragging, winPos ->
                                            isDraggingOverlay = dragging
                                            dragPointerWindow = winPos
                                            if (dragging) selectedStickerId = photo.id
                                        },
                                        onDragEnd = { endPos ->
                                            val overTrash = trashBoundsWindow?.inflate(44f)?.contains(endPos) == true
                                            isDraggingOverlay = false
                                            if (overTrash) removeOverlayById(photo.id)
                                        }
                                    ) {
                                        Image(
                                            bitmap = photo.bitmap.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .size(wDp.dp, hDp.dp)
                                                .clip(RoundedCornerShape((10 * photo.scale).coerceAtLeast(4f).dp))
                                        )
                                    }
                                }

                                // Location Stickers
                                locationStickers.forEachIndexed { idx, loc ->
                                    val isSelected = selectedStickerId == loc.id
                                    DraggableStickerContainer(
                                        normX = loc.normX,
                                        normY = loc.normY,
                                        rotationDegrees = loc.rotation,
                                        boxWidthPx = boxW,
                                        boxHeightPx = boxH,
                                        isSelected = isSelected,
                                        onTap = { selectedStickerId = loc.id },
                                        onTransform = { dx, dy, zoom, rotationDelta ->
                                            val cur = locationStickers.getOrNull(idx) ?: return@DraggableStickerContainer
                                            locationStickers[idx] = cur.copy(
                                                normX = (cur.normX + dx / boxW).coerceIn(0.06f, 0.94f),
                                                normY = (cur.normY + dy / boxH).coerceIn(0.06f, 1.35f),
                                                scale = (cur.scale * zoom).coerceIn(0.45f, 3.2f),
                                                rotation = cur.rotation + rotationDelta
                                            )
                                        },
                                        onDragStateChange = { dragging, winPos ->
                                            isDraggingOverlay = dragging
                                            dragPointerWindow = winPos
                                            if (dragging) selectedStickerId = loc.id
                                        },
                                        onDragEnd = { endPos ->
                                            val overTrash = trashBoundsWindow?.inflate(44f)?.contains(endPos) == true
                                            isDraggingOverlay = false
                                            if (overTrash) removeOverlayById(loc.id)
                                        }
                                    ) {
                                        CompositionLocalProvider(LocalLayoutDirection provides contentDir) {
                                            Surface(
                                                color = Color.White.copy(alpha = 0.92f),
                                                shape = RoundedCornerShape(16.dp),
                                                shadowElevation = 4.dp
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(
                                                        horizontal = (10 * loc.scale).dp,
                                                        vertical = (5 * loc.scale).dp
                                                    )
                                                ) {
                                                    Icon(
                                                        Icons.Default.LocationOn,
                                                        contentDescription = null,
                                                        tint = Color(0xFFE53935),
                                                        modifier = Modifier.size((18 * loc.scale).dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        text = loc.locationName,
                                                        color = Color(0xFF1F1B1D),
                                                        fontSize = (14f * loc.scale).sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Emoji Stickers
                                emojiStickers.forEachIndexed { idx, emo ->
                                    val isSelected = selectedStickerId == emo.id
                                    DraggableStickerContainer(
                                        normX = emo.normX,
                                        normY = emo.normY,
                                        rotationDegrees = emo.rotation,
                                        boxWidthPx = boxW,
                                        boxHeightPx = boxH,
                                        isSelected = isSelected,
                                        onTap = { selectedStickerId = emo.id },
                                        onTransform = { dx, dy, zoom, rotationDelta ->
                                            val cur = emojiStickers.getOrNull(idx) ?: return@DraggableStickerContainer
                                            emojiStickers[idx] = cur.copy(
                                                normX = (cur.normX + dx / boxW).coerceIn(0.06f, 0.94f),
                                                normY = (cur.normY + dy / boxH).coerceIn(0.06f, 1.35f),
                                                scale = (cur.scale * zoom).coerceIn(0.4f, 4.0f),
                                                rotation = cur.rotation + rotationDelta
                                            )
                                        },
                                        onDragStateChange = { dragging, winPos ->
                                            isDraggingOverlay = dragging
                                            dragPointerWindow = winPos
                                            if (dragging) selectedStickerId = emo.id
                                        },
                                        onDragEnd = { endPos ->
                                            val overTrash = trashBoundsWindow?.inflate(44f)?.contains(endPos) == true
                                            isDraggingOverlay = false
                                            if (overTrash) removeOverlayById(emo.id)
                                        }
                                    ) {
                                        Text(
                                            text = emo.emoji,
                                            fontSize = (42f * emo.scale).sp
                                        )
                                    }
                                }

                                // Romantic Stickers
                                romanticStickers.forEachIndexed { idx, stk ->
                                    val isSelected = selectedStickerId == stk.id
                                    DraggableStickerContainer(
                                        normX = stk.normX,
                                        normY = stk.normY,
                                        rotationDegrees = stk.rotation,
                                        boxWidthPx = boxW,
                                        boxHeightPx = boxH,
                                        isSelected = isSelected,
                                        onTap = { selectedStickerId = stk.id },
                                        onTransform = { dx, dy, zoom, rotationDelta ->
                                            val cur = romanticStickers.getOrNull(idx) ?: return@DraggableStickerContainer
                                            romanticStickers[idx] = cur.copy(
                                                normX = (cur.normX + dx / boxW).coerceIn(0.06f, 0.94f),
                                                normY = (cur.normY + dy / boxH).coerceIn(0.06f, 1.35f),
                                                scale = (cur.scale * zoom).coerceIn(0.45f, 3.6f),
                                                rotation = cur.rotation + rotationDelta
                                            )
                                        },
                                        onDragStateChange = { dragging, winPos ->
                                            isDraggingOverlay = dragging
                                            dragPointerWindow = winPos
                                            if (dragging) selectedStickerId = stk.id
                                        },
                                        onDragEnd = { endPos ->
                                            val overTrash = trashBoundsWindow?.inflate(44f)?.contains(endPos) == true
                                            isDraggingOverlay = false
                                            if (overTrash) removeOverlayById(stk.id)
                                        }
                                    ) {
                                        val stkAssetPath = if (isArabic) {
                                            stk.assetPathAr ?: stk.assetPathEn
                                        } else {
                                            stk.assetPathEn ?: stk.assetPathAr
                                        }
                                        if (!stkAssetPath.isNullOrBlank()) {
                                            val model = remember(stkAssetPath) {
                                                ImageRequest.Builder(context)
                                                    .data("file:///android_asset/$stkAssetPath")
                                                    .build()
                                            }
                                            AsyncImage(
                                                model = model,
                                                contentDescription = if (isArabic) stk.labelAr else stk.labelEn,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.size((110f * stk.scale).dp)
                                            )
                                        } else {
                                            CompositionLocalProvider(LocalLayoutDirection provides contentDir) {
                                                Surface(
                                                    color = Color(stk.secondaryHex).copy(alpha = 0.94f),
                                                    shape = RoundedCornerShape((18 * stk.scale).dp),
                                                    shadowElevation = 4.dp,
                                                    border = BorderStroke(
                                                        width = (1.5f * stk.scale).dp,
                                                        color = Color(stk.primaryHex).copy(alpha = 0.85f)
                                                    )
                                                ) {
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        modifier = Modifier.padding(
                                                            horizontal = (12 * stk.scale).dp,
                                                            vertical = (7 * stk.scale).dp
                                                        )
                                                    ) {
                                                        Text(
                                                            text = stk.emoji,
                                                            fontSize = (28f * stk.scale).sp
                                                        )
                                                        Text(
                                                            text = if (isArabic) stk.labelAr else stk.labelEn,
                                                            color = Color(stk.primaryHex),
                                                            fontSize = (13f * stk.scale).sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Rich Social-Media Text Stickers
                                textStickers.forEachIndexed { idx, item ->
                                    val isSelected = selectedStickerId == item.id
                                    DraggableStickerContainer(
                                        normX = item.normX,
                                        normY = item.normY,
                                        rotationDegrees = item.rotation,
                                        boxWidthPx = boxW,
                                        boxHeightPx = boxH,
                                        isSelected = isSelected,
                                        onTap = {
                                            if (selectedStickerId == item.id) {
                                                editingTextItem = item
                                                showTextComposer = true
                                            } else {
                                                selectedStickerId = item.id
                                            }
                                        },
                                        onTransform = { dx, dy, zoom, rotationDelta ->
                                            val cur = textStickers.getOrNull(idx) ?: return@DraggableStickerContainer
                                            textStickers[idx] = cur.copy(
                                                normX = (cur.normX + dx / boxW).coerceIn(0.06f, 0.94f),
                                                normY = (cur.normY + dy / boxH).coerceIn(0.06f, 1.35f),
                                                scale = (cur.scale * zoom).coerceIn(0.45f, 3.8f),
                                                rotation = cur.rotation + rotationDelta
                                            )
                                        },
                                        onResizeWidth = { deltaRatio ->
                                            val cur = textStickers.getOrNull(idx) ?: return@DraggableStickerContainer
                                            textStickers[idx] = cur.copy(
                                                boxWidthScale = (cur.boxWidthScale + deltaRatio).coerceIn(0.55f, 2.6f)
                                            )
                                        },
                                        onResizeHeight = { deltaRatio ->
                                            val cur = textStickers.getOrNull(idx) ?: return@DraggableStickerContainer
                                            textStickers[idx] = cur.copy(
                                                boxHeightScale = (cur.boxHeightScale + deltaRatio).coerceIn(0.65f, 2.8f)
                                            )
                                        },
                                        onResizeUniform = { deltaRatio ->
                                            val cur = textStickers.getOrNull(idx) ?: return@DraggableStickerContainer
                                            textStickers[idx] = cur.copy(
                                                scale = (cur.scale + deltaRatio).coerceIn(0.45f, 3.8f)
                                            )
                                        },
                                        onDragStateChange = { dragging, winPos ->
                                            isDraggingOverlay = dragging
                                            dragPointerWindow = winPos
                                            if (dragging) selectedStickerId = item.id
                                        },
                                        onDragEnd = { endPos ->
                                            val overTrash = trashBoundsWindow?.inflate(44f)?.contains(endPos) == true
                                            isDraggingOverlay = false
                                            if (overTrash) removeOverlayById(item.id)
                                        }
                                    ) {
                                        CompositionLocalProvider(LocalLayoutDirection provides contentDir) {
                                            StyledSocialTextBadge(item = item)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Tool-Specific Secondary Drawers
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Categorized Keyboard-Style Emoji Tray (only when Emoji tool is active)
                    if (activeTool == EditorTool.EMOJI) {
                        val categories = SafeEmojiCatalog.categories
                        val activeCategory = categories[selectedEmojiCategoryIdx.coerceIn(0, categories.lastIndex)]
                        Surface(
                            color = Color(0xFF211C1F),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp)
                                ) {
                                    items(categories.size) { index ->
                                        val cat = categories[index]
                                        FilterChip(
                                            selected = selectedEmojiCategoryIdx == index,
                                            onClick = { selectedEmojiCategoryIdx = index },
                                            label = {
                                                Text(
                                                    "${cat.icon} ${if (isArabic) cat.nameAr else cat.nameEn}",
                                                    maxLines = 1
                                                )
                                            }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(minSize = 44.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(165.dp)
                                ) {
                                    items(activeCategory.emojis) { emoji ->
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    pushUndoCheckpoint()
                                                    val created = EmojiStickerItem(
                                                        emoji = emoji,
                                                        normX = 0.5f,
                                                        normY = 0.45f,
                                                        scale = 1f
                                                    )
                                                    emojiStickers.add(created)
                                                    selectedStickerId = created.id
                                                    activeTool = EditorTool.NONE
                                                }
                                        ) {
                                            Text(emoji, fontSize = 26.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Romantic Stickers Tray (only when Sticker tool is active, split Static vs Animated)
                    val catalogStickers by RomanticStickerCatalog.stickersState.collectAsStateWithLifecycle()
                    LaunchedEffect(Unit) {
                        withContext(Dispatchers.IO) {
                            RomanticStickerCatalog.ensureLoaded(context)
                        }
                    }
                    if (activeTool == EditorTool.STICKER) {
                        val allAvailableStickers = remember(catalogStickers) {
                            catalogStickers.ifEmpty { RomanticStickerCatalog.allStickers }
                        }
                        val staticList = remember(allAvailableStickers) {
                            allAvailableStickers.filter { !it.isAnimatedCategory }
                        }
                        val animatedList = remember(allAvailableStickers) {
                            allAvailableStickers.filter { it.isAnimatedCategory }
                        }
                        val activeList = if (stickerCategoryTab == 0) staticList else animatedList

                        Surface(
                            color = Color(0xFF211C1F),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    FilterChip(
                                        selected = stickerCategoryTab == 0,
                                        onClick = { stickerCategoryTab = 0 },
                                        shape = CircleShape,
                                        label = {
                                            Text(
                                                if (isArabic) "ثابتة (${staticList.size})" else "Static (${staticList.size})",
                                                maxLines = 1
                                            )
                                        },
                                        modifier = Modifier.testTag("photo_editor_stickers_static_tab")
                                    )
                                    FilterChip(
                                        selected = stickerCategoryTab == 1,
                                        onClick = { stickerCategoryTab = 1 },
                                        shape = CircleShape,
                                        label = {
                                            Text(
                                                if (isArabic) "متحركة (${animatedList.size})" else "Animated (${animatedList.size})",
                                                maxLines = 1
                                            )
                                        },
                                        modifier = Modifier.testTag("photo_editor_stickers_animated_tab")
                                    )
                                }
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(3),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    contentPadding = PaddingValues(2.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(195.dp)
                                        .testTag("photo_editor_sticker_grid")
                                ) {
                                    items(activeList, key = { it.id }) { stk ->
                                        val pickerAssetPath = if (isArabic) {
                                            stk.assetPathAr ?: stk.assetPathEn
                                        } else {
                                            stk.assetPathEn ?: stk.assetPathAr
                                        }
                                        Surface(
                                            color = if (!pickerAssetPath.isNullOrBlank()) Color(0xFF2E262B) else Color(stk.secondaryHex),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    pushUndoCheckpoint()
                                                    val created = RomanticStickerItem(
                                                        stickerId = stk.id,
                                                        emoji = stk.emoji,
                                                        labelAr = stk.labelAr,
                                                        labelEn = stk.labelEn,
                                                        primaryHex = stk.primaryHex,
                                                        secondaryHex = stk.secondaryHex,
                                                        assetPathAr = stk.assetPathAr,
                                                        assetPathEn = stk.assetPathEn
                                                    )
                                                    romanticStickers.add(created)
                                                    selectedStickerId = created.id
                                                    activeTool = EditorTool.NONE
                                                }
                                                .testTag("photo_editor_sticker_${stk.id}")
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                            ) {
                                                if (!pickerAssetPath.isNullOrBlank()) {
                                                    val model = remember(pickerAssetPath) {
                                                        ImageRequest.Builder(context)
                                                            .data("file:///android_asset/$pickerAssetPath")
                                                            .build()
                                                    }
                                                    AsyncImage(
                                                        model = model,
                                                        contentDescription = if (isArabic) stk.labelAr else stk.labelEn,
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier.size(56.dp)
                                                    )
                                                } else {
                                                    Text(stk.emoji, fontSize = 24.sp)
                                                }
                                                Text(
                                                    text = if (isArabic) stk.labelAr else stk.labelEn,
                                                    color = if (!pickerAssetPath.isNullOrBlank()) Color.White else Color(stk.primaryHex),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Brush Colors & Size Slider ONLY appear when Brush tool is selected!
                    if (activeTool == EditorTool.BRUSH) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = if (isArabic) "سمك الخط" else "Size",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                            Spacer(Modifier.width(8.dp))
                            Slider(
                                value = brushSizeRatio,
                                onValueChange = { brushSizeRatio = it },
                                valueRange = 0.006f..0.032f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            modifier = Modifier.testTag("photo_editor_color_bar")
                        ) {
                            items(EditorColors) { col ->
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(col)
                                        .border(
                                            width = if (selectedColor == col) 3.dp else 1.dp,
                                            color = if (selectedColor == col) Color.White else Color.Gray,
                                            shape = CircleShape
                                        )
                                        .clickable { selectedColor = col }
                                )
                            }
                        }
                    }

                    // Bottom Area: Show drag-to-delete trash drop target while dragging any overlay (hides toolbar buttons),
                    // otherwise show outlined circular toolbar buttons including Undo + Redo side-by-side.
                    if (isDraggingOverlay) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isHoveringTrash) Color(0xFFE53935) else Color(0xFF3E1C24),
                                border = BorderStroke(
                                    width = if (isHoveringTrash) 2.2.dp else 1.5.dp,
                                    color = if (isHoveringTrash) Color.White else Color(0xFFFF6B81)
                                ),
                                modifier = Modifier
                                    .scale(if (isHoveringTrash) 1.12f else 1.0f)
                                    .onGloballyPositioned { trashBoundsWindow = it.boundsInWindow() }
                                    .testTag("photo_editor_drag_trash_zone")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Delete",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = if (isArabic) "اسحب هنا للحذف" else "Drop here to delete",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    } else {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                EditorOutlinedCircleButton(
                                    icon = Icons.AutoMirrored.Filled.RotateRight,
                                    contentDescription = "Rotate",
                                    tint = Color.White,
                                    selected = false,
                                    testTag = "photo_editor_rotate",
                                    onClick = {
                                        playSound(AppSoundEffect.TAP)
                                        rotationDegrees = (rotationDegrees + 90) % 360
                                    }
                                )
                            }
                            item {
                                EditorOutlinedCircleButton(
                                    icon = Icons.Default.Brush,
                                    contentDescription = "Brush",
                                    tint = if (activeTool == EditorTool.BRUSH) Color(0xFFFFB3C1) else Color.White,
                                    selected = activeTool == EditorTool.BRUSH,
                                    testTag = "photo_editor_brush",
                                    onClick = {
                                        playSound(AppSoundEffect.TAP)
                                        activeTool = if (activeTool == EditorTool.BRUSH) EditorTool.NONE else EditorTool.BRUSH
                                    }
                                )
                            }
                            item {
                                EditorOutlinedCircleButton(
                                    icon = Icons.Default.Title,
                                    contentDescription = "Text",
                                    tint = if (textStickers.isNotEmpty()) Color(0xFFFFB3C1) else Color.White,
                                    selected = textStickers.isNotEmpty(),
                                    testTag = "photo_editor_text",
                                    onClick = {
                                        playSound(AppSoundEffect.TAP)
                                        editingTextItem = null
                                        activeTool = EditorTool.NONE
                                        showTextComposer = true
                                    }
                                )
                            }
                            item {
                                EditorOutlinedCircleButton(
                                    icon = Icons.Default.EmojiEmotions,
                                    contentDescription = "Emoji",
                                    tint = if (activeTool == EditorTool.EMOJI || emojiStickers.isNotEmpty()) Color(0xFFFFB3C1) else Color.White,
                                    selected = activeTool == EditorTool.EMOJI,
                                    testTag = "photo_editor_emoji",
                                    onClick = {
                                        playSound(AppSoundEffect.TAP)
                                        activeTool = if (activeTool == EditorTool.EMOJI) EditorTool.NONE else EditorTool.EMOJI
                                    }
                                )
                            }
                            item {
                                EditorOutlinedCircleButton(
                                    icon = Icons.Default.Favorite,
                                    contentDescription = if (isArabic) "ملصقات" else "Stickers",
                                    tint = if (activeTool == EditorTool.STICKER || romanticStickers.isNotEmpty()) Color(0xFFFFB3C1) else Color.White,
                                    selected = activeTool == EditorTool.STICKER,
                                    testTag = "photo_editor_stickers",
                                    onClick = {
                                        playSound(AppSoundEffect.TAP)
                                        activeTool = if (activeTool == EditorTool.STICKER) EditorTool.NONE else EditorTool.STICKER
                                    }
                                )
                            }
                            item {
                                EditorOutlinedCircleButton(
                                    icon = Icons.Default.AddPhotoAlternate,
                                    contentDescription = if (isArabic) "إضافة صورة" else "Add Photo",
                                    tint = if (overlayPhotos.isNotEmpty()) Color(0xFFFFB3C1) else Color.White,
                                    selected = overlayPhotos.isNotEmpty(),
                                    testTag = "photo_editor_add_photo",
                                    onClick = {
                                        playSound(AppSoundEffect.TAP)
                                        activeTool = EditorTool.NONE
                                        addPhotoLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                )
                            }
                            item {
                                EditorOutlinedCircleButton(
                                    icon = Icons.Default.LocationOn,
                                    contentDescription = "Location",
                                    tint = if (locationStickers.isNotEmpty()) Color(0xFFFFB3C1) else Color.White,
                                    selected = locationStickers.isNotEmpty(),
                                    testTag = "photo_editor_location",
                                    onClick = {
                                        playSound(AppSoundEffect.TAP)
                                        activeTool = EditorTool.NONE
                                        customLocationInput = ""
                                        showLocationDialog = true
                                    }
                                )
                            }
                            item {
                                EditorOutlinedCircleButton(
                                    icon = Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = "Undo",
                                    tint = if (undoStack.isNotEmpty()) Color.White else Color.Gray,
                                    selected = false,
                                    enabled = undoStack.isNotEmpty(),
                                    testTag = "photo_editor_undo",
                                    onClick = {
                                        playSound(AppSoundEffect.TAP)
                                        performUndo()
                                    }
                                )
                            }
                            item {
                                EditorOutlinedCircleButton(
                                    icon = Icons.AutoMirrored.Filled.Redo,
                                    contentDescription = "Redo",
                                    tint = if (redoStack.isNotEmpty()) Color.White else Color.Gray,
                                    selected = false,
                                    enabled = redoStack.isNotEmpty(),
                                    testTag = "photo_editor_redo",
                                    onClick = {
                                        playSound(AppSoundEffect.TAP)
                                        performRedo()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Rich Social-Media Text Composer Dialog (font style, size slider, color, outline & rounded border frame)
    if (showTextComposer) {
        val editing = editingTextItem
        var tempText by remember(editing) { mutableStateOf(editing?.text ?: "") }
        var tempFontSize by remember(editing) { mutableFloatStateOf(editing?.fontSizeSp ?: 26f) }
        var tempTextColor by remember(editing) { mutableStateOf(editing?.color ?: EditorColors[0]) }
        var tempHasOutline by remember(editing) { mutableStateOf(editing?.hasOutline ?: true) }
        var tempOutlineColor by remember(editing) { mutableStateOf(editing?.outlineColor ?: EditorColors[1]) }
        var tempHasBorderFrame by remember(editing) { mutableStateOf(editing?.hasBorderFrame ?: false) }
        var tempBorderFrameColor by remember(editing) { mutableStateOf(editing?.borderFrameColor ?: EditorColors[0]) }
        var tempFontStyle by remember(editing) { mutableStateOf(editing?.fontStyle ?: EditorFontStyle.BOLD) }

        AlertDialog(
            onDismissRequest = {
                showTextComposer = false
                editingTextItem = null
            },
            title = { Text(if (isArabic) "كتابة نص على الصورة" else "Add Text") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    // Live preview
                    Surface(
                        color = Color(0xFF211C1F),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        ) {
                            StyledSocialTextBadge(
                                TextStickerItem(
                                    text = tempText.ifBlank { if (isArabic) "معاينة النص" else "Text Preview" },
                                    scale = 1f,
                                    fontSizeSp = tempFontSize,
                                    color = tempTextColor,
                                    outlineColor = tempOutlineColor,
                                    hasOutline = tempHasOutline,
                                    hasBorderFrame = tempHasBorderFrame,
                                    borderFrameColor = tempBorderFrameColor,
                                    boxWidthScale = editing?.boxWidthScale ?: 1f,
                                    boxHeightScale = editing?.boxHeightScale ?: 1f,
                                    fontStyle = tempFontStyle
                                )
                            )
                        }
                    }

                    OutlinedTextField(
                        value = tempText,
                        onValueChange = { tempText = it },
                        label = { Text(if (isArabic) "اكتب هنا..." else "Type text...") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = if (isArabic) "نوع الخط" else "Font Style",
                        style = MaterialTheme.typography.labelMedium
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(EditorFontStyle.entries) { style ->
                            FilterChip(
                                selected = tempFontStyle == style,
                                onClick = { tempFontStyle = style },
                                label = { Text(if (isArabic) style.labelAr else style.labelEn) }
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isArabic) "الحجم: ${tempFontSize.roundToInt()}" else "Size: ${tempFontSize.roundToInt()}",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Spacer(Modifier.width(8.dp))
                        Slider(
                            value = tempFontSize,
                            onValueChange = { tempFontSize = it },
                            valueRange = 16f..54f,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = if (isArabic) "لون النص" else "Text Color",
                        style = MaterialTheme.typography.labelMedium
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(EditorColors) { col ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(col)
                                    .border(
                                        width = if (tempTextColor == col) 3.dp else 1.dp,
                                        color = if (tempTextColor == col) MaterialTheme.colorScheme.primary else Color.Gray,
                                        shape = CircleShape
                                    )
                                    .clickable { tempTextColor = col }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isArabic) "إطار خارجي للنص" else "Text Outline",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Switch(checked = tempHasOutline, onCheckedChange = { tempHasOutline = it })
                    }

                    if (tempHasOutline) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(EditorColors) { col ->
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(col)
                                        .border(
                                            width = if (tempOutlineColor == col) 3.dp else 1.dp,
                                            color = if (tempOutlineColor == col) MaterialTheme.colorScheme.primary else Color.Gray,
                                            shape = CircleShape
                                        )
                                        .clickable { tempOutlineColor = col }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isArabic) "إطار دائري حول النص" else "Rounded Box Frame",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Switch(
                            checked = tempHasBorderFrame,
                            onCheckedChange = { tempHasBorderFrame = it }
                        )
                    }

                    if (tempHasBorderFrame) {
                        Text(
                            text = if (isArabic) "لون الإطار الدائري" else "Frame Border Color",
                            style = MaterialTheme.typography.labelMedium
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(EditorColors) { col ->
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(col)
                                        .border(
                                            width = if (tempBorderFrameColor == col) 3.dp else 1.dp,
                                            color = if (tempBorderFrameColor == col) MaterialTheme.colorScheme.primary else Color.Gray,
                                            shape = CircleShape
                                        )
                                        .clickable { tempBorderFrameColor = col }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                CircularConfirmButton(
                    text = saveText,
                    enabled = tempText.isNotBlank(),
                    onClick = {
                        pushUndoCheckpoint()
                        if (editing != null) {
                            val idx = textStickers.indexOfFirst { it.id == editing.id }
                            if (idx >= 0) {
                                textStickers[idx] = editing.copy(
                                    text = tempText.trim(),
                                    fontSizeSp = tempFontSize,
                                    color = tempTextColor,
                                    outlineColor = tempOutlineColor,
                                    hasOutline = tempHasOutline,
                                    hasBorderFrame = tempHasBorderFrame,
                                    borderFrameColor = tempBorderFrameColor,
                                    fontStyle = tempFontStyle
                                )
                                selectedStickerId = editing.id
                            }
                        } else {
                            val created = TextStickerItem(
                                text = tempText.trim(),
                                fontSizeSp = tempFontSize,
                                color = tempTextColor,
                                outlineColor = tempOutlineColor,
                                hasOutline = tempHasOutline,
                                hasBorderFrame = tempHasBorderFrame,
                                borderFrameColor = tempBorderFrameColor,
                                fontStyle = tempFontStyle
                            )
                            textStickers.add(created)
                            selectedStickerId = created.id
                        }
                        showTextComposer = false
                        editingTextItem = null
                    }
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = cancelText,
                    onClick = {
                        showTextComposer = false
                        editingTextItem = null
                    }
                )
            }
        )
    }

    // Location Sticker Picker Dialog backed by app's Governorate & City catalog
    if (showLocationDialog) {
        var selectedGovId by remember { mutableStateOf(EgyptLocationsCatalog.governorates.first().id) }
        val selectedGov = remember(selectedGovId) {
            EgyptLocationsCatalog.governorates.firstOrNull { it.id == selectedGovId }
                ?: EgyptLocationsCatalog.governorates.first()
        }
        val filteredEntries = remember(selectedGov, customLocationInput, isArabic) {
            val q = customLocationInput.trim()
            if (q.isBlank()) {
                selectedGov.cities.map { city -> selectedGov to city }
            } else {
                EgyptLocationsCatalog.governorates.flatMap { gov ->
                    gov.cities.map { city -> gov to city }
                }.filter { (gov, city) ->
                    city.nameAr.contains(q, ignoreCase = true) ||
                        city.nameEn.contains(q, ignoreCase = true) ||
                        gov.nameAr.contains(q, ignoreCase = true) ||
                        gov.nameEn.contains(q, ignoreCase = true)
                }
            }
        }
        AlertDialog(
            onDismissRequest = { showLocationDialog = false },
            title = { Text(if (isArabic) "إضافة المكان" else "Add Location") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = customLocationInput,
                        onValueChange = { customLocationInput = it },
                        label = { Text(if (isArabic) "ابحث أو اكتب اسم المكان..." else "Search city or type custom place...") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = if (isArabic) "المحافظات والمدن:" else "Governorates & Cities:",
                        style = MaterialTheme.typography.labelLarge
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(EgyptLocationsCatalog.governorates, key = { it.id }) { gov ->
                            FilterChip(
                                selected = selectedGovId == gov.id,
                                onClick = {
                                    selectedGovId = gov.id
                                    customLocationInput = ""
                                },
                                label = { Text(if (isArabic) gov.nameAr else gov.nameEn) }
                            )
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 260.dp)
                    ) {
                        items(filteredEntries, key = { (gov, city) -> "${gov.id}_${city.nameEn}_${city.lat}_${city.lon}" }) { (gov, city) ->
                            val cityLabel = if (isArabic) city.nameAr else city.nameEn
                            val govLabel = if (isArabic) gov.nameAr else gov.nameEn
                            val fullPlace = "$cityLabel، $govLabel"
                            OutlinedButton(
                                onClick = {
                                    pushUndoCheckpoint()
                                    val created = LocationStickerItem(locationName = fullPlace)
                                    locationStickers.add(created)
                                    selectedStickerId = created.id
                                    showLocationDialog = false
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(cityLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                CircularConfirmButton(
                    text = saveText,
                    enabled = customLocationInput.isNotBlank(),
                    onClick = {
                        pushUndoCheckpoint()
                        val created = LocationStickerItem(locationName = customLocationInput.trim())
                        locationStickers.add(created)
                        selectedStickerId = created.id
                        showLocationDialog = false
                    }
                )
            },
            dismissButton = {
                CircularCancelButton(
                    text = cancelText,
                    onClick = { showLocationDialog = false }
                )
            }
        )
    }
}

@Composable
private fun EditorOutlinedCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    selected: Boolean,
    enabled: Boolean = true,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (selected) Color(0xFFFFB3C1).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
        border = BorderStroke(
            width = 1.25.dp,
            color = when {
                !enabled -> Color.White.copy(alpha = 0.18f)
                selected -> Color(0xFFFFB3C1)
                else -> Color.White.copy(alpha = 0.42f)
            }
        ),
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun DraggableStickerContainer(
    normX: Float,
    normY: Float,
    rotationDegrees: Float,
    boxWidthPx: Float,
    boxHeightPx: Float,
    isSelected: Boolean,
    onTap: () -> Unit,
    onTransform: (dx: Float, dy: Float, zoom: Float, rotationDelta: Float) -> Unit,
    onDragStateChange: (Boolean, Offset) -> Unit,
    onDragEnd: (Offset) -> Unit,
    onResizeWidth: ((deltaRatio: Float) -> Unit)? = null,
    onResizeHeight: ((deltaRatio: Float) -> Unit)? = null,
    onResizeUniform: ((deltaRatio: Float) -> Unit)? = null,
    content: @Composable () -> Unit
) {
    var selfSize by remember { mutableStateOf(IntSize.Zero) }
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val xPx = (normX * boxWidthPx - selfSize.width / 2f).roundToInt()
    val yPx = (normY * boxHeightPx - selfSize.height / 2f).roundToInt()

    // Keep pointerInput outside graphicsLayer rotation so pan vectors remain unrotated on screen
    Box(
        modifier = Modifier
            .offset { IntOffset(xPx, yPx) }
            .onSizeChanged { selfSize = it }
            .onGloballyPositioned { coords = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    var rotation = 0f
                    var zoom = 1f
                    var pan = Offset.Zero
                    var pastTouchSlop = false
                    val touchSlop = viewConfiguration.touchSlop
                    var dragReported = false
                    var lastWindowPoint = Offset.Zero

                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val canceled = event.changes.any { it.isConsumed }
                        if (!canceled) {
                            val zoomChange = event.calculateZoom()
                            val rotationChange = event.calculateRotation()
                            val panChange = event.calculatePan()

                            if (!pastTouchSlop) {
                                zoom *= zoomChange
                                rotation += rotationChange
                                pan += panChange
                                val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                val zoomMotion = kotlin.math.abs(1f - zoom) * centroidSize
                                val rotationMotion = kotlin.math.abs(rotation * kotlin.math.PI.toFloat() * centroidSize / 180f)
                                val panMotion = pan.getDistance()
                                if (zoomMotion > touchSlop || rotationMotion > touchSlop || panMotion > touchSlop) {
                                    pastTouchSlop = true
                                }
                            }

                            if (pastTouchSlop) {
                                val centroid = event.calculateCentroid(useCurrent = true)
                                if (centroid != Offset.Unspecified) {
                                    coords?.takeIf { it.isAttached }?.let { c ->
                                        lastWindowPoint = c.localToWindow(centroid)
                                    }
                                }
                                dragReported = true
                                onDragStateChange(true, lastWindowPoint)
                                if (rotationChange != 0f || zoomChange != 1f || panChange != Offset.Zero) {
                                    onTransform(panChange.x, panChange.y, zoomChange, rotationChange)
                                }
                                event.changes.forEach {
                                    if (it.positionChanged()) it.consume()
                                }
                            }
                        }
                    } while (!canceled && event.changes.any { it.pressed })

                    if (dragReported) {
                        onDragEnd(lastWindowPoint)
                    }
                }
            }
            .clickable(onClick = onTap)
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    rotationZ = rotationDegrees
                }
                .then(
                    if (isSelected) {
                        Modifier
                            .border(1.5.dp, Color(0xFFFFB3C1), RoundedCornerShape(12.dp))
                            .padding(8.dp)
                    } else Modifier
                )
        ) {
            content()
            if (isSelected && onResizeWidth != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = 12.dp)
                        .size(26.dp)
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                onResizeWidth(dragAmount.x / 180f)
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 6.dp, height = 18.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(1.5.dp, Color(0xFFFF4D6D), CircleShape)
                    )
                }
            }
            if (isSelected && onResizeHeight != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = 12.dp)
                        .size(26.dp)
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                onResizeHeight(dragAmount.y / 140f)
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 18.dp, height = 6.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(1.5.dp, Color(0xFFFF4D6D), CircleShape)
                    )
                }
            }
            if (isSelected && onResizeUniform != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 12.dp, y = 12.dp)
                        .size(26.dp)
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                onResizeUniform((dragAmount.x + dragAmount.y) / 220f)
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF4D6D))
                            .border(2.dp, Color.White, CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
private fun StyledSocialTextBadge(item: TextStickerItem) {
    val fontFamily = when (item.fontStyle) {
        EditorFontStyle.SERIF -> FontFamily.Serif
        EditorFontStyle.MONO -> FontFamily.Monospace
        EditorFontStyle.CURSIVE -> FontFamily.Cursive
        else -> FontFamily.SansSerif
    }
    val weight = if (item.fontStyle == EditorFontStyle.BOLD || item.fontStyle == EditorFontStyle.HIGHLIGHT) {
        FontWeight.ExtraBold
    } else {
        FontWeight.SemiBold
    }
    val effectiveSp = (item.fontSizeSp * item.scale).sp
    val baseStyle = TextStyle(
        fontSize = effectiveSp,
        fontFamily = fontFamily,
        fontWeight = weight,
        textAlign = TextAlign.Center
    )
    val padH = (12f * item.scale * item.boxWidthScale).coerceAtLeast(8f).dp
    val padV = (6f * item.scale * item.boxHeightScale).coerceAtLeast(4f).dp
    val boxSizeMod = Modifier
        .then(
            if (item.boxWidthScale < 0.98f) {
                Modifier.widthIn(max = (220f * item.scale * item.boxWidthScale).coerceAtLeast(72f).dp)
            } else if (item.boxWidthScale > 1.02f) {
                Modifier.defaultMinSize(minWidth = (128f * item.scale * item.boxWidthScale).dp)
            } else {
                Modifier
            }
        )
        .then(
            if (item.boxHeightScale > 1.02f) {
                Modifier.defaultMinSize(minHeight = (38f * item.scale * item.boxHeightScale).dp)
            } else {
                Modifier
            }
        )

    val frameShape = if (item.hasBorderFrame) CircleShape else RoundedCornerShape(12.dp)
    val frameBorder = if (item.hasBorderFrame) {
        BorderStroke(
            width = (2.2f * item.scale).coerceIn(1.5f, 6f).dp,
            color = item.borderFrameColor
        )
    } else null

    val containerColor = if (item.fontStyle == EditorFontStyle.HIGHLIGHT) {
        if (item.hasOutline) item.outlineColor.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.65f)
    } else {
        Color.Transparent
    }

    if (item.fontStyle == EditorFontStyle.HIGHLIGHT || item.hasBorderFrame) {
        Surface(
            color = containerColor,
            shape = frameShape,
            border = frameBorder,
            modifier = boxSizeMod
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = padH, vertical = padV)
            ) {
                if (item.hasOutline && item.fontStyle != EditorFontStyle.HIGHLIGHT) {
                    Text(
                        text = item.text,
                        color = item.outlineColor,
                        style = baseStyle.copy(
                            drawStyle = Stroke(width = (item.fontSizeSp * item.scale * 0.22f).coerceAtLeast(3f), join = StrokeJoin.Round)
                        )
                    )
                }
                Text(
                    text = item.text,
                    color = item.color,
                    style = baseStyle
                )
            }
        }
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = boxSizeMod.padding(horizontal = padH, vertical = padV)
        ) {
            if (item.hasOutline) {
                Text(
                    text = item.text,
                    color = item.outlineColor,
                    style = baseStyle.copy(
                        drawStyle = Stroke(width = (item.fontSizeSp * item.scale * 0.22f).coerceAtLeast(3f), join = StrokeJoin.Round)
                    )
                )
            }
            Text(
                text = item.text,
                color = item.color,
                style = baseStyle
            )
        }
    }
}

private fun decodeSampledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    return runCatching {
        val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, optsBounds) }
        var sample = 1
        while (optsBounds.outWidth / sample > maxDim || optsBounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val optsDecode = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, optsDecode) }
    }.getOrNull()
}

private fun rotateBitmap(source: Bitmap, angle: Float): Bitmap {
    val matrix = android.graphics.Matrix().apply { postRotate(angle) }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
}

private fun renderAndSaveEditedBitmap(
    context: Context,
    base: Bitmap,
    strokes: List<DoodleStroke>,
    overlayPhotos: List<PhotoOverlayItem>,
    texts: List<TextStickerItem>,
    emojis: List<EmojiStickerItem>,
    romanticStickers: List<RomanticStickerItem>,
    locations: List<LocationStickerItem>,
    canvasSize: IntSize,
    isArabic: Boolean
): String? {
    return runCatching {
        val outBmp = base.copy(Bitmap.Config.ARGB_8888, true) ?: return null
        val canvas = Canvas(outBmp)
        val sx = outBmp.width.toFloat() / canvasSize.width.coerceAtLeast(1)
        val sy = outBmp.height.toFloat() / canvasSize.height.coerceAtLeast(1)
        val scaleAvg = (sx + sy) / 2f

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        strokes.forEach { stroke ->
            if (stroke.points.size >= 2) {
                strokePaint.color = stroke.color.toArgb()
                strokePaint.strokeWidth = (minOf(outBmp.width, outBmp.height) * stroke.strokeWidthRatio).coerceAtLeast(6f)
                val p = android.graphics.Path()
                p.moveTo(stroke.points.first().x * sx, stroke.points.first().y * sy)
                for (i in 1 until stroke.points.size) {
                    p.lineTo(stroke.points[i].x * sx, stroke.points[i].y * sy)
                }
                canvas.drawPath(p, strokePaint)
            }
        }

        // Draw Added Overlay Photos
        val photoPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        overlayPhotos.forEach { photo ->
            val cx = photo.normX * outBmp.width
            val cy = photo.normY * outBmp.height
            val baseMaxPx = (minOf(outBmp.width, outBmp.height) * 0.36f * photo.scale).coerceAtLeast(64f)
            val imgRatio = photo.bitmap.width.toFloat() / photo.bitmap.height.coerceAtLeast(1)
            val drawW = if (imgRatio >= 1f) baseMaxPx else baseMaxPx * imgRatio
            val drawH = if (imgRatio >= 1f) baseMaxPx / imgRatio else baseMaxPx
            val dstRect = RectF(cx - drawW / 2f, cy - drawH / 2f, cx + drawW / 2f, cy + drawH / 2f)
            canvas.save()
            try {
                canvas.rotate(photo.rotation, cx, cy)
                val clipRadius = (minOf(drawW, drawH) * 0.08f).coerceAtLeast(8f)
                val clipPath = android.graphics.Path().apply {
                    addRoundRect(dstRect, clipRadius, clipRadius, android.graphics.Path.Direction.CW)
                }
                canvas.clipPath(clipPath)
                canvas.drawBitmap(photo.bitmap, null, dstRect, photoPaint)
            } finally {
                canvas.restore()
            }
        }

        // Draw Location Stickers
        locations.forEach { loc ->
            val cx = loc.normX * outBmp.width
            val cy = loc.normY * outBmp.height
            val label = "📍 ${loc.locationName}"
            val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = "#1F1B1D".toColorInt()
                textSize = (outBmp.width * 0.042f * loc.scale).coerceAtLeast(24f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val textWidth = txtPaint.measureText(label)
            val padH = txtPaint.textSize * 0.65f
            val padV = txtPaint.textSize * 0.45f
            val bgRect = RectF(
                cx - textWidth / 2f - padH,
                cy - txtPaint.textSize / 2f - padV,
                cx + textWidth / 2f + padH,
                cy + txtPaint.textSize / 2f + padV
            )
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(235, 255, 255, 255)
            }
            val baseline = cy - (txtPaint.descent() + txtPaint.ascent()) / 2f
            canvas.save()
            try {
                canvas.rotate(loc.rotation, cx, cy)
                canvas.drawRoundRect(bgRect, bgRect.height() / 2f, bgRect.height() / 2f, bgPaint)
                canvas.drawText(label, cx, baseline, txtPaint)
            } finally {
                canvas.restore()
            }
        }

        // Draw Emoji Stickers
        emojis.forEach { emo ->
            val cx = emo.normX * outBmp.width
            val cy = emo.normY * outBmp.height
            val emoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = (minOf(outBmp.width, outBmp.height) * 0.11f * emo.scale).coerceAtLeast(36f)
                textAlign = Paint.Align.CENTER
            }
            val baseline = cy - (emoPaint.descent() + emoPaint.ascent()) / 2f
            canvas.save()
            try {
                canvas.rotate(emo.rotation, cx, cy)
                canvas.drawText(emo.emoji, cx, baseline, emoPaint)
            } finally {
                canvas.restore()
            }
        }

        // Draw Romantic Stickers
        romanticStickers.forEach { stk ->
            val cx = stk.normX * outBmp.width
            val cy = stk.normY * outBmp.height
            val stkAssetPath = if (isArabic) {
                stk.assetPathAr ?: stk.assetPathEn
            } else {
                stk.assetPathEn ?: stk.assetPathAr
            }
            if (!stkAssetPath.isNullOrBlank()) {
                val decoded = runCatching {
                    context.assets.open(stkAssetPath).use { BitmapFactory.decodeStream(it) }
                }.getOrNull() ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    runCatching {
                        val src = ImageDecoder.createSource(context.assets, stkAssetPath)
                        ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        }
                    }.getOrNull()
                } else null
                if (decoded != null) {
                    val targetSize = (minOf(outBmp.width, outBmp.height) * 0.24f * stk.scale).coerceAtLeast(88f)
                    val dstRect = RectF(
                        cx - targetSize / 2f,
                        cy - targetSize / 2f,
                        cx + targetSize / 2f,
                        cy + targetSize / 2f
                    )
                    canvas.save()
                    try {
                        canvas.rotate(stk.rotation, cx, cy)
                        canvas.drawBitmap(decoded, null, dstRect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
                    } finally {
                        canvas.restore()
                    }
                    decoded.recycle()
                    return@forEach
                }
            }
            val label = if (isArabic) stk.labelAr else stk.labelEn
            val emojiPx = (minOf(outBmp.width, outBmp.height) * 0.085f * stk.scale).coerceAtLeast(30f)
            val labelPx = (minOf(outBmp.width, outBmp.height) * 0.036f * stk.scale).coerceAtLeast(20f)
            val emoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = emojiPx
                textAlign = Paint.Align.CENTER
            }
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = stk.primaryHex.toInt()
                textSize = labelPx
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val maxTxtW = maxOf(emoPaint.measureText(stk.emoji), labelPaint.measureText(label))
            val padH = labelPx * 0.85f
            val padV = labelPx * 0.55f
            val cardW = maxTxtW + padH * 2f
            val cardH = emojiPx + labelPx * 1.35f + padV * 2f
            val rect = RectF(cx - cardW / 2f, cy - cardH / 2f, cx + cardW / 2f, cy + cardH / 2f)
            val radius = (cardH * 0.28f)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = stk.secondaryHex.toInt()
                alpha = 242
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = stk.primaryHex.toInt()
                style = Paint.Style.STROKE
                strokeWidth = (labelPx * 0.12f).coerceAtLeast(3f)
            }
            canvas.save()
            try {
                canvas.rotate(stk.rotation, cx, cy)
                canvas.drawRoundRect(rect, radius, radius, bgPaint)
                canvas.drawRoundRect(rect, radius, radius, borderPaint)

                val emoCenterY = rect.top + padV + emojiPx * 0.52f
                val emoBaseline = emoCenterY - (emoPaint.descent() + emoPaint.ascent()) / 2f
                canvas.drawText(stk.emoji, cx, emoBaseline, emoPaint)

                val lblCenterY = rect.bottom - padV - labelPx * 0.45f
                val lblBaseline = lblCenterY - (labelPaint.descent() + labelPaint.ascent()) / 2f
                canvas.drawText(label, cx, lblBaseline, labelPaint)
            } finally {
                canvas.restore()
            }
        }

        // Draw Rich Social-Media Text Stickers
        texts.forEach { item ->
            val cx = item.normX * outBmp.width
            val cy = item.normY * outBmp.height
            val pxSize = (item.fontSizeSp * item.scale * scaleAvg * 2.1f)
                .coerceIn(28f, outBmp.width * 0.25f)
            val tf = when (item.fontStyle) {
                EditorFontStyle.SERIF -> Typeface.create(Typeface.SERIF, Typeface.NORMAL)
                EditorFontStyle.MONO -> Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                EditorFontStyle.CURSIVE -> Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                EditorFontStyle.BOLD, EditorFontStyle.HIGHLIGHT -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                EditorFontStyle.CLASSIC -> Typeface.DEFAULT
            }

            val fillPaint = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = item.color.toArgb()
                textSize = pxSize
                typeface = tf
                textAlign = Paint.Align.CENTER
            }

            val rawLines = item.text.lines()
            val wrapWidthPx = if (item.boxWidthScale < 0.98f) {
                (outBmp.width * 0.45f * item.scale * item.boxWidthScale).coerceAtLeast(pxSize * 2.4f).roundToInt()
            } else {
                Int.MAX_VALUE
            }
            val lines = if (wrapWidthPx < Int.MAX_VALUE) {
                val wrapped = mutableListOf<String>()
                rawLines.forEach { para ->
                    if (fillPaint.measureText(para) <= wrapWidthPx) {
                        wrapped.add(para)
                    } else {
                        var current = StringBuilder()
                        para.split(" ").forEach { word ->
                            val candidate = if (current.isEmpty()) word else "$current $word"
                            if (fillPaint.measureText(candidate) <= wrapWidthPx) {
                                current = StringBuilder(candidate)
                            } else {
                                if (current.isNotEmpty()) wrapped.add(current.toString())
                                current = StringBuilder(word)
                            }
                        }
                        if (current.isNotEmpty()) wrapped.add(current.toString())
                    }
                }
                wrapped.ifEmpty { rawLines }
            } else {
                rawLines
            }

            val lineHeight = pxSize * 1.25f
            val totalHeight = lines.size * lineHeight
            val maxLineWidth = lines.maxOfOrNull { fillPaint.measureText(it) } ?: 0f
            val padH = pxSize * 0.5f * item.boxWidthScale
            val padV = pxSize * 0.35f * item.boxHeightScale
            val boxW = maxOf(
                maxLineWidth + padH * 2f,
                if (item.boxWidthScale > 1.02f) pxSize * 3.8f * item.boxWidthScale else 0f
            )
            val boxH = maxOf(
                totalHeight + padV * 2f,
                if (item.boxHeightScale > 1.02f) pxSize * 1.6f * item.boxHeightScale else 0f
            )
            val rect = RectF(cx - boxW / 2f, cy - boxH / 2f, cx + boxW / 2f, cy + boxH / 2f)
            val cornerRadius = if (item.hasBorderFrame) minOf(rect.width(), rect.height()) / 2f else pxSize * 0.45f

            canvas.save()
            try {
                canvas.rotate(item.rotation, cx, cy)
                if (item.fontStyle == EditorFontStyle.HIGHLIGHT) {
                    val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (item.hasOutline) item.outlineColor.toArgb()
                        else android.graphics.Color.argb(180, 0, 0, 0)
                    }
                    canvas.drawRoundRect(rect, cornerRadius, cornerRadius, pillPaint)
                }

                lines.forEachIndexed { i, line ->
                    val yCenter = cy - totalHeight / 2f + (i + 0.5f) * lineHeight
                    val baseline = yCenter - (fillPaint.descent() + fillPaint.ascent()) / 2f
                    if (item.hasOutline && item.fontStyle != EditorFontStyle.HIGHLIGHT) {
                        val outPaint = Paint(fillPaint).apply {
                            color = item.outlineColor.toArgb()
                            style = Paint.Style.STROKE
                            strokeWidth = (pxSize * 0.16f).coerceAtLeast(4f)
                            strokeJoin = Paint.Join.ROUND
                        }
                        canvas.drawText(line, cx, baseline, outPaint)
                    }
                    canvas.drawText(line, cx, baseline, fillPaint)
                }

                if (item.hasBorderFrame) {
                    val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = item.borderFrameColor.toArgb()
                        style = Paint.Style.STROKE
                        strokeWidth = (pxSize * 0.10f).coerceIn(4f, 16f)
                    }
                    canvas.drawRoundRect(rect, cornerRadius, cornerRadius, framePaint)
                }
            } finally {
                canvas.restore()
            }
        }

        val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
        val file = File(mediaDir, "edited_${System.currentTimeMillis()}.jpg")
        if (!file.canonicalPath.startsWith(mediaDir.canonicalPath + File.separator)) return null
        FileOutputStream(file).use { out ->
            outBmp.compress(Bitmap.CompressFormat.JPEG, 94, out)
        }
        file.absolutePath
    }.getOrNull()
}
