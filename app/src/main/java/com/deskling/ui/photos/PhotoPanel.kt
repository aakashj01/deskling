@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.deskling.ui.photos

import androidx.compose.foundation.layout.FlowRow
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.deskling.DeskViewModel
import com.deskling.ui.alarms.Choice
import com.deskling.ui.components.DeskText
import com.deskling.ui.components.GlassCard
import com.deskling.ui.components.LocalStillFrames
import com.deskling.ui.components.SectionLabel
import com.deskling.ui.components.SubText
import com.deskling.ui.components.clockText
import com.deskling.ui.components.rememberNow
import com.deskling.ui.theme.LocalLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

@Composable
fun PhotoPanel(vm: DeskViewModel) {
    val settings by vm.stores.settings.flow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var folderPhotos by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var showControls by remember { mutableStateOf(false) }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            vm.updateSettings { it.copy(photoFolder = uri.toString()) }
        }
    }
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            for (u in uris) runCatching { context.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            vm.updateSettings { s -> s.copy(photoUris = (s.photoUris + uris.map { it.toString() }).distinct()) }
        }
    }

    // Re-read the folder now and then, so new photos appear on their own.
    LaunchedEffect(settings.photoFolder) {
        while (true) {
            folderPhotos = settings.photoFolder?.let { listFolder(context, Uri.parse(it)) } ?: emptyList()
            delay(30 * 60_000L)
        }
    }
    val all = remember(folderPhotos, settings.photoUris) { (folderPhotos + settings.photoUris.map(Uri::parse)).distinct() }

    if (all.isEmpty()) {
        EmptyPhotos(onFolder = { pickFolder.launch(null) }, onPhotos = { pickPhotos.launch(arrayOf("image/*")) })
        return
    }

    var cycle by remember { mutableIntStateOf(0) }
    val order = remember(all, settings.photoShuffle, cycle) { if (settings.photoShuffle) all.shuffled(Random(cycle * 31L + all.size)) else all }
    var index by remember { mutableIntStateOf(0) }
    var userKey by remember { mutableIntStateOf(0) }
    fun step(by: Int) {
        val n = index + by
        if (n >= order.size) { cycle++; index = 0 } else index = ((n % order.size) + order.size) % order.size
        userKey++
    }
    val still = LocalStillFrames.current
    LaunchedEffect(order, index, userKey, settings.photoSeconds) {
        if (still) return@LaunchedEffect
        delay(settings.photoSeconds * 1000L)
        step(1)
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val current = order[index.coerceIn(0, order.size - 1)]
        Crossfade(current, animationSpec = tween(1400), label = "photo") { uri -> KenBurnsPhoto(uri, settings.photoSeconds) }

        // invisible tap zones: back · options · forward
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight().clickable(indication = null, interactionSource = null) { step(-1) })
            Box(Modifier.weight(2f).fillMaxHeight().clickable(indication = null, interactionSource = null) { showControls = !showControls })
            Box(Modifier.weight(1f).fillMaxHeight().clickable(indication = null, interactionSource = null) { step(1) })
        }

        if (settings.photoShowClock) PhotoClock(Modifier.align(Alignment.BottomStart), settings.use24h)

        AnimatedVisibility(showControls, Modifier.align(Alignment.TopEnd), enter = fadeIn(), exit = fadeOut()) {
            PhotoControls(
                count = all.size, position = index + 1, seconds = settings.photoSeconds, shuffle = settings.photoShuffle, clock = settings.photoShowClock,
                onSeconds = { s -> vm.updateSettings { it.copy(photoSeconds = s) } },
                onShuffle = { b -> vm.updateSettings { it.copy(photoShuffle = b) } },
                onClock = { b -> vm.updateSettings { it.copy(photoShowClock = b) } },
                onFolder = { pickFolder.launch(null) },
                onPhotos = { pickPhotos.launch(arrayOf("image/*")) },
                onClear = { vm.updateSettings { it.copy(photoFolder = null, photoUris = emptyList()) }; showControls = false },
            )
        }
    }
}

/** Lists images in a picked folder and one level of subfolders. */
private suspend fun listFolder(context: Context, tree: Uri): List<Uri> = withContext(Dispatchers.IO) {
    val out = ArrayList<Uri>()
    fun walk(docId: String, depth: Int) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        runCatching {
            context.contentResolver.query(
                children,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_MIME_TYPE),
                null, null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val mime = c.getString(1) ?: ""
                    when {
                        mime.startsWith("image/") -> out += DocumentsContract.buildDocumentUriUsingTree(tree, id)
                        mime == DocumentsContract.Document.MIME_TYPE_DIR && depth < 1 -> walk(id, depth + 1)
                    }
                    if (out.size >= 5000) break
                }
            }
        }
    }
    runCatching { walk(DocumentsContract.getTreeDocumentId(tree), 0) }
    out
}

/**
 * One photo. Photos shaped like the screen fill it and drift slowly (a "Ken Burns" pan); others
 * are shown whole over a soft, blurred copy of themselves so nothing important is cropped.
 */
@Composable
private fun KenBurnsPhoto(uri: Uri, seconds: Int) {
    var natural by remember(uri) { mutableStateOf<Size?>(null) }
    val drift = remember(uri) { Animatable(0f) }
    val dir = remember(uri) { Random(uri.hashCode()).let { floatArrayOf(it.nextFloat() * 2 - 1, it.nextFloat() * 2 - 1) } }
    val still = LocalStillFrames.current
    LaunchedEffect(uri) { if (!still) drift.animateTo(1f, tween((seconds + 2) * 1000, easing = LinearEasing)) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenRatio = maxWidth.value / maxHeight.value
        val ratio = natural?.let { if (it.height > 0f) it.width / it.height else null }
        val fills = ratio == null || kotlin.math.abs(ratio - screenRatio) / screenRatio < 0.28f
        if (!fills) {
            AsyncImage(
                uri, null, Modifier.fillMaxSize().blur(36.dp).graphicsLayer { alpha = 0.55f },
                contentScale = ContentScale.Crop,
            )
        }
        val t = drift.value
        AsyncImage(
            model = uri,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                if (fills) {
                    val s = 1.04f + 0.1f * t
                    scaleX = s; scaleY = s
                    translationX = dir[0] * size.width * 0.03f * t
                    translationY = dir[1] * size.height * 0.03f * t
                }
            },
            contentScale = if (fills) ContentScale.Crop else ContentScale.Fit,
            onState = { st -> if (st is AsyncImagePainter.State.Success) natural = st.painter.intrinsicSize },
        )
    }
}

@Composable
private fun PhotoClock(modifier: Modifier, use24h: Boolean) {
    val now = rememberNow(1000)
    val look = LocalLook.current
    val ct = clockText(now.toLocalTime(), use24h)
    Box(
        modifier.fillMaxWidth().height(160.dp)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)))),
        contentAlignment = Alignment.BottomStart,
    ) {
        Column(Modifier.padding(start = 32.dp, bottom = 22.dp)) {
            Text(ct.hhmm + (if (ct.suffix.isNotEmpty()) " " + ct.suffix.lowercase() else ""), color = Color.White, fontSize = 64.sp, fontFamily = look.theme.clockFont, fontWeight = FontWeight.Light, lineHeight = 64.sp)
            Text(now.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())), color = Color.White.copy(alpha = 0.85f), fontSize = 17.sp, fontFamily = look.theme.uiFont)
        }
    }
}

@Composable
private fun PhotoControls(
    count: Int, position: Int, seconds: Int, shuffle: Boolean, clock: Boolean,
    onSeconds: (Int) -> Unit, onShuffle: (Boolean) -> Unit, onClock: (Boolean) -> Unit,
    onFolder: () -> Unit, onPhotos: () -> Unit, onClear: () -> Unit,
) {
    Column(
        Modifier.padding(18.dp).width(330.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xE6121420)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Photo $position of $count", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        }
        Text("CHANGE EVERY", color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((s, label) in listOf(10 to "10 s", 20 to "20 s", 60 to "1 min", 300 to "5 min")) Choice(label, seconds == s) { onSeconds(s) }
        }
        LabeledSwitch("Shuffle", shuffle, onShuffle)
        LabeledSwitch("Show the time", clock, onClock)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onFolder) { Text("Folder", color = Color.White) }
            OutlinedButton(onClick = onPhotos) { Text("Add photos", color = Color.White) }
            OutlinedButton(onClick = onClear) { Text("Clear", color = Color(0xFFFF8A80)) }
        }
    }
}

@Composable
private fun LabeledSwitch(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalLook.current.palette
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = p.accent))
    }
}

@Composable
private fun EmptyPhotos(onFolder: () -> Unit, onPhotos: () -> Unit) {
    val p = LocalLook.current.palette
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        GlassCard(Modifier.widthIn(max = 520.dp), padding = 26.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(52.dp), tint = p.accent)
                Spacer(Modifier.height(10.dp))
                DeskText("Your photo deck", size = 22.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                SubText(
                    "Pick a folder (say, Camera or a shared album synced to this phone) and new photos join the deck on their own. Or hand-pick a few favourites.",
                    size = 13.sp, maxLines = 4,
                )
                Spacer(Modifier.height(16.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onFolder, colors = ButtonDefaults.buttonColors(containerColor = p.accent)) {
                        Icon(Icons.Rounded.Folder, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Choose a folder")
                    }
                    OutlinedButton(onClick = onPhotos) {
                        Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(18.dp), tint = p.text); Spacer(Modifier.width(8.dp)); Text("Pick photos", color = p.text)
                    }
                }
                Spacer(Modifier.height(10.dp))
                SectionLabel("Photos stay on this phone")
            }
        }
    }
}
