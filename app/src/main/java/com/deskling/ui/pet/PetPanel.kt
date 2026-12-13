@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.deskling.ui.pet

import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import com.deskling.ui.components.isNarrow
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SportsBaseball
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deskling.DeskViewModel
import com.deskling.core.FocusPhase
import com.deskling.core.LifeStage
import com.deskling.core.MoonCalc
import com.deskling.core.Mood
import com.deskling.core.MoodContext
import com.deskling.core.PetEngine
import com.deskling.core.PetEvent
import com.deskling.core.PetState
import com.deskling.core.ShopItem
import com.deskling.core.Slot
import com.deskling.core.Species
import com.deskling.pet.PetAction
import com.deskling.pet.PetFigure
import com.deskling.pet.Pose
import com.deskling.pet.SkyState
import com.deskling.pet.drawBed
import com.deskling.pet.drawBowl
import com.deskling.pet.drawItemIcon
import com.deskling.pet.drawRoom
import com.deskling.pet.drawToy
import com.deskling.pet.poseFor
import com.deskling.pet.Walker
import com.deskling.pet.walkSpeed
import com.deskling.pet.wandersIn
import com.deskling.ui.components.LocalStillFrames
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.random.Random
import com.deskling.pet.roomLayout
import com.deskling.ui.Ambient
import com.deskling.ui.components.DeskSheet
import com.deskling.ui.components.DeskText
import com.deskling.ui.components.LocalDeskClock
import com.deskling.ui.components.ProgressBar
import com.deskling.ui.components.SectionLabel
import com.deskling.ui.components.SubText
import com.deskling.ui.components.rememberLoop
import com.deskling.ui.components.rememberNow
import com.deskling.ui.theme.LocalLook
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun PetPanel(vm: DeskViewModel, ambient: Ambient) {
    val pet by vm.stores.pet.flow.collectAsStateWithLifecycle()
    if (!pet.adopted) AdoptScreen(vm) else PetHome(vm, ambient, pet)
}

private enum class Sheet { SHOP, BADGES }

// ----------------------------------------------------------------------------- the pet's room

@Composable
private fun PetHome(vm: DeskViewModel, ambient: Ambient, pet: PetState) {
    val weather by vm.stores.weather.flow.collectAsStateWithLifecycle()
    val focus by vm.stores.focusTimer.flow.collectAsStateWithLifecycle()
    val clock = LocalDeskClock.current
    val now = rememberNow(1000)
    val scope = rememberCoroutineScope()

    var celebrateUntil by remember { mutableLongStateOf(0L) }
    var awakeUntil by remember { mutableLongStateOf(0L) }
    var action by remember { mutableStateOf(PetAction.NONE) }
    var actionKey by remember { mutableIntStateOf(0) }
    var lookAt by remember { mutableStateOf<Offset?>(null) }
    var bowlFull by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var lastPetMs by remember { mutableLongStateOf(0L) }
    val toyFly = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        vm.petResults.collect { r ->
            if (r.leveledUp || r.newStage != null || r.newBadges.isNotEmpty()) celebrateUntil = clock.nowMs() + 6_000
        }
    }

    fun perform(a: PetAction, ms: Long) {
        action = a
        actionKey += 1
        val key = actionKey
        scope.launch { delay(ms); if (actionKey == key) action = PetAction.NONE }
    }

    val nowMs = now.toInstant().toEpochMilli()
    val condition = weather?.condition
    val isDay = weather?.current?.isDay ?: (now.hour in 7..18)
    val mood = PetEngine.mood(
        pet,
        MoodContext(now.toInstant(), now.zone, ambient.mode, condition, isDay, focus.running && focus.phase == FocusPhase.FOCUS, nowMs < celebrateUntil),
    )
    val awake = clock.nowMs() < awakeUntil
    val sleeping = poseFor(mood, action, awake) == Pose.SLEEP

    fun onTap() {
        if (mood == Mood.SLEEPING) awakeUntil = clock.nowMs() + 20_000
        perform(PetAction.HOP, 800)
        vm.petEvent(PetEvent.Tapped)
    }
    fun onStroke() {
        val t = clock.nowMs()
        if (mood == Mood.SLEEPING) awakeUntil = t + 20_000
        perform(PetAction.PURR, 1_600)
        if (t - lastPetMs > 1_500) { lastPetMs = t; vm.petEvent(PetEvent.Petted) }
    }
    fun onTreat() {
        if (pet.dailyTreats >= PetEngine.DAILY_FREE_TREATS) { vm.petEvent(PetEvent.Treat); return } // the engine explains why
        awakeUntil = clock.nowMs() + 20_000
        bowlFull = true
        perform(PetAction.EAT, 1_800)
        vm.petEvent(PetEvent.Treat)
        scope.launch { delay(1_700); bowlFull = false }
    }
    fun onPlay() {
        awakeUntil = clock.nowMs() + 20_000
        vm.petEvent(PetEvent.Played)
        scope.launch {
            toyFly.snapTo(0f)
            toyFly.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
            perform(PetAction.POUNCE, 900)
            delay(500)
            toyFly.animateTo(0f, tween(700, easing = FastOutSlowInEasing))
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val portrait = maxHeight > maxWidth
        val room: @Composable (Modifier) -> Unit = { m ->
            Box(m.clip(RoundedCornerShape(28.dp))) {
                RoomView(
                    pet = pet, mood = mood, condition = condition, hour = now.hour + now.minute / 60f,
                    moonPhase = remember(now.toLocalDate()) { MoonCalc.phase(now.toInstant()).phase },
                    sleeping = sleeping, awake = awake, action = action, actionKey = actionKey,
                    lookAt = lookAt, onLook = { lookAt = it }, bowlFull = bowlFull, toyFly = toyFly.value,
                    onTap = ::onTap, onStroke = ::onStroke,
                )
            }
        }
        val side: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PetSummary(pet, mood)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip(Modifier.weight(1f), { CoinGlyph(Modifier.size(18.dp)) }, "${pet.coins}", "coins")
                    StatChip(Modifier.weight(1f), { Icon(Icons.Rounded.LocalFireDepartment, null, Modifier.size(18.dp), tint = Color(0xFFFF8A3D)) }, "${pet.streakDays}", if (pet.streakDays == 1) "day" else "days")
                }
                val treatsLeft = (PetEngine.DAILY_FREE_TREATS - pet.dailyTreats).coerceAtLeast(0)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(Icons.Rounded.Cookie, "Treat", "$treatsLeft left today", Modifier.weight(1f), ::onTreat)
                    ActionButton(Icons.Rounded.SportsBaseball, "Play", "fetch!", Modifier.weight(1f), ::onPlay)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(Icons.Rounded.Storefront, "Shop", "hats & rooms", Modifier.weight(1f)) { sheet = Sheet.SHOP }
                    ActionButton(Icons.Rounded.EmojiEvents, "Badges", "${pet.badges.size} of ${PetEngine.BADGES.size}", Modifier.weight(1f)) { sheet = Sheet.BADGES }
                }
            }
        }
        if (portrait) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                room(Modifier.fillMaxWidth().weight(1f))
                side(Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                room(Modifier.fillMaxHeight().weight(1f))
                side(Modifier.width(300.dp).fillMaxHeight())
            }
        }
        when (sheet) {
            Sheet.SHOP -> ShopSheet(vm, pet) { sheet = null }
            Sheet.BADGES -> BadgeSheet(pet) { sheet = null }
            null -> {}
        }
    }
}

@Composable
private fun RoomView(
    pet: PetState,
    mood: Mood,
    condition: com.deskling.core.Condition?,
    hour: Float,
    moonPhase: Double,
    sleeping: Boolean,
    awake: Boolean,
    action: PetAction,
    actionKey: Int,
    lookAt: Offset?,
    onLook: (Offset?) -> Unit,
    bowlFull: Boolean,
    toyFly: Float,
    onTap: () -> Unit,
    onStroke: () -> Unit,
) {
    val home = pet.equipped[Slot.BACKDROP] ?: "cozy_room"
    val rooms = remember(pet.owned) { PetEngine.SHOP.filter { it.slot == Slot.BACKDROP && it.id in pet.owned }.map { it.id } }
    val phase by rememberLoop(16_000)
    val density = LocalDensity.current
    val still = LocalStillFrames.current
    // The room on show: home, or one of the other rooms you own that the pet has wandered into.
    var room by remember { mutableStateOf(home) }
    var leaving by remember { mutableStateOf<String?>(null) }
    var slideDir by remember { mutableFloatStateOf(1f) }
    val slide = remember { Animatable(0f) }
    val walker = remember { Walker(0.5f) }
    val busy by rememberUpdatedState(action != PetAction.NONE || lookAt != null)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val layout = remember(room, wPx, hPx) { roomLayout(room, Rect(0f, 0f, wPx, hPx)) }
        val bed = layout.bedArea
        val pa = layout.petArea
        // How far the pet's middle may go, as a fraction of the room: the figure is about 0.6 of
        // its box's height wide. Just past the edges is where it slips out to another room.
        val half = pa.height * 0.32f / wPx
        val lo = half + 0.03f
        val hi = 1f - half - 0.03f
        val out = pa.width * 0.5f / wPx + 0.02f
        val speed = walkSpeed(pa.height, PetEngine.stage(PetEngine.level(pet.xp))) / wPx

        LaunchedEffect(home) { if (room != home) { room = home; leaving = null; slide.snapTo(0f); walker.place(0.5f) } }
        val canWander = !still && !sleeping && wandersIn(mood) && wPx > 0f
        LaunchedEffect(canWander, rooms, home, wPx) {
            // Tidy up anything a cancelled trip left half done.
            slide.snapTo(0f); leaving = null
            if (walker.x.value !in lo..hi) walker.place(walker.x.value.coerceIn(lo, hi))
            if (!canWander) {
                // Bedtime (or a quiet mood): go home.
                if (room != home) { room = home; walker.place(0.5f) }
                return@LaunchedEffect
            }
            val rnd = Random(System.nanoTime())
            while (true) {
                delay(4_000L + rnd.nextLong(8_000))
                if (busy) continue
                val trip = rooms.size > 1 && rnd.nextFloat() < (if (room == home) 0.2f else 0.4f)
                if (trip) {
                    val next = if (room != home && rnd.nextFloat() < 0.6f) home else rooms.filter { it != room }.random(rnd)
                    val dir = if (walker.x.value > 0.5f) 1f else -1f
                    walker.walkTo(if (dir > 0) 1f + out else -out, speed)
                    leaving = room; room = next; slideDir = dir
                    slide.snapTo(1f)
                    slide.animateTo(0f, tween(900, easing = FastOutSlowInEasing))
                    leaving = null
                    walker.place(if (dir > 0) -out else 1f + out)
                    walker.walkTo(lo + rnd.nextFloat() * (hi - lo) * 0.6f + (if (dir > 0) 0f else (hi - lo) * 0.4f), speed)
                } else {
                    // Stroll somewhere new in the room, a decent distance away.
                    var to = lo + rnd.nextFloat() * (hi - lo)
                    if (kotlin.math.abs(to - walker.x.value) < (hi - lo) * 0.2f) to = if (walker.x.value > 0.5f) lo + (hi - lo) * 0.2f else hi - (hi - lo) * 0.2f
                    walker.walkTo(to, speed)
                }
            }
        }

        val cx = walker.x.value * wPx
        val petRect = if (sleeping) {
            // Curled up in the bed.
            val ph = bed.width * 0.62f
            val bottom = bed.top + bed.height * 0.62f
            Rect(bed.center.x - ph * 0.75f, bottom - ph, bed.center.x + ph * 0.75f, bottom)
        } else Rect(cx - pa.width / 2, pa.top, cx + pa.width / 2, pa.bottom)
        val toyTarget = Offset(petRect.left + petRect.width * 0.28f, layout.floorY + hPx * 0.1f)

        Canvas(Modifier.fillMaxSize()) {
            // Moving between rooms pans the view: the new room slides in from the side the pet left by.
            val shift = slide.value * size.width * slideDir
            leaving?.let { drawRoom(it, SkyState(hour, condition, moonPhase), phase, Rect(Offset(shift - size.width * slideDir, 0f), size)) }
            drawRoom(room, SkyState(hour, condition, moonPhase), phase, Rect(Offset(shift, 0f), size))
            translate(left = shift) {
                drawBowl(layout.bowlAt, size.height * 0.075f, bowlFull)
                drawBed(pet.equipped[Slot.BED] ?: "basket", bed)
                val toyPos = lerp(layout.toyAt, toyTarget, toyFly) - Offset(0f, sin(toyFly * PI).toFloat() * size.height * 0.14f)
                drawToy(pet.equipped[Slot.TOY] ?: "yarn", toyPos, size.height * 0.055f, phase)
            }
        }
        val currentTap by androidx.compose.runtime.rememberUpdatedState(onTap)
        val currentStroke by androidx.compose.runtime.rememberUpdatedState(onStroke)
        Box(
            Modifier
                .offset { IntOffset(petRect.left.roundToInt(), petRect.top.roundToInt()) }
                .size(with(density) { petRect.width.toDp() }, with(density) { petRect.height.toDp() })
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        onLook(down.position)
                        var travelled = 0f
                        var stroke = 0f
                        var last = down.position
                        val slop = viewConfiguration.touchSlop
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            val d = (ch.position - last).getDistance()
                            travelled += d; stroke += d; last = ch.position
                            onLook(ch.position)
                            if (travelled > slop) ch.consume() // keep the pager still while stroking
                            if (stroke > 120.dp.toPx()) { stroke = 0f; currentStroke() }
                        }
                        onLook(null)
                        if (travelled <= slop) currentTap()
                    }
                },
        ) {
            PetFigure(
                pet, mood, Modifier.fillMaxSize(), action = action, actionKey = actionKey, lookTarget = lookAt, awake = awake,
                walking = walker.walking, facing = walker.facing,
            )
        }
        // A gentle hint the first few days.
        if (pet.counters.pets < 3 && !sleeping) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 14.dp).clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 12.dp, vertical = 6.dp),
            ) { Text("Stroke ${pet.name} to say hello", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp, fontFamily = LocalLook.current.theme.uiFont) }
        }
    }
}

@Composable
private fun PetSummary(pet: PetState, mood: Mood) {
    val level = PetEngine.level(pet.xp)
    val stage = PetEngine.stage(level)
    val lo = PetEngine.xpForLevel(level)
    val hi = PetEngine.xpForLevel(level + 1)
    SideCard {
        Row(verticalAlignment = Alignment.Bottom) {
            DeskText(pet.name, size = 24.sp, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
            SubText("${stage.label} ${pet.species.label.lowercase()}", size = 13.sp, modifier = Modifier.padding(bottom = 3.dp))
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            DeskText("Level $level", size = 14.sp, weight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            SubText("${pet.xp - lo} / ${hi - lo} XP", size = 12.sp)
        }
        Spacer(Modifier.height(5.dp))
        ProgressBar(PetEngine.levelProgress(pet.xp), height = 8.dp)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Favorite, null, Modifier.size(15.dp), tint = Color(0xFFFF6F91))
            Spacer(Modifier.width(6.dp))
            DeskText(mood.label, size = 14.sp)
            Spacer(Modifier.weight(1f))
            val next = when (stage) { LifeStage.BABY -> "grows at Lv 5"; LifeStage.YOUNG -> "grown-up at Lv 12"; LifeStage.GROWN -> "" }
            if (next.isNotEmpty()) SubText(next, size = 12.sp)
        }
        Spacer(Modifier.height(5.dp))
        ProgressBar(pet.happiness / 100f, color = Color(0xFFFF6F91), height = 6.dp)
    }
}

@Composable
private fun SideCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalLook.current.palette
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(p.card)
            .border(1.dp, p.text.copy(alpha = if (p.isLight) 0.06f else 0.08f), shape)
            .padding(14.dp),
        content = content,
    )
}

@Composable
private fun StatChip(modifier: Modifier, icon: @Composable () -> Unit, value: String, unit: String) {
    val p = LocalLook.current.palette
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).background(p.card).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.width(8.dp))
        DeskText(value, size = 17.sp, weight = FontWeight.SemiBold)
        Spacer(Modifier.width(4.dp))
        SubText(unit, size = 12.sp)
    }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String, sub: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalLook.current.palette
    Row(
        modifier.clip(RoundedCornerShape(18.dp)).background(p.accent.copy(alpha = if (p.isLight) 0.14f else 0.2f))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(p.accent.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(19.dp), tint = p.accent)
        }
        Spacer(Modifier.width(9.dp))
        Column {
            DeskText(label, size = 15.sp, weight = FontWeight.SemiBold)
            SubText(sub, size = 11.sp)
        }
    }
}

/** A small gold coin. */
@Composable
fun CoinGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE89A), Color(0xFFF5B82E), Color(0xFFC9861A)), center.copy(x = center.x - r * 0.3f, y = center.y - r * 0.3f), r * 1.6f), r)
        drawCircle(Color(0xFF9C6A12).copy(alpha = 0.5f), r * 0.68f, style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.12f))
        drawCircle(Color.White.copy(alpha = 0.5f), r * 0.18f, center.copy(x = center.x - r * 0.35f, y = center.y - r * 0.35f))
    }
}

// ----------------------------------------------------------------------------- sheets

@Composable
private fun ShopSheet(vm: DeskViewModel, pet: PetState, onClose: () -> Unit) {
    val p = LocalLook.current.palette
    val scope = rememberCoroutineScope()
    var slot by remember { mutableStateOf(Slot.HEAD) }
    var selected by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val level = PetEngine.level(pet.xp)
    val sel = selected?.let(PetEngine::item)
    val wearable = { s: Slot -> s == Slot.NECK || s == Slot.HEAD || s == Slot.FACE }

    val preview: @Composable (Modifier, Modifier) -> Unit = { mod, figureMod ->
        Column(mod) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoinGlyph(Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
                DeskText("${pet.coins} coins", size = 16.sp, weight = FontWeight.Medium)
            }
            Box(figureMod.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                if (sel == null || wearable(sel.slot)) {
                    val preview = if (sel != null) pet.copy(equipped = pet.equipped + (sel.slot to sel.id)) else pet
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp)).background(p.text.copy(alpha = 0.05f))) {
                        PetFigure(preview, Mood.HAPPY, Modifier.fillMaxSize().padding(10.dp), showParticles = false)
                    }
                } else {
                    Canvas(Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp)).background(p.text.copy(alpha = 0.05f))) {
                        val r = if (sel.slot == Slot.BACKDROP) Rect(Offset.Zero, size) else Rect(size.width * 0.1f, size.height * 0.12f, size.width * 0.9f, size.height * 0.88f)
                        drawItemIcon(sel.id, sel.slot, r)
                    }
                }
            }
            if (sel != null && sel.id !in pet.owned) {
                val locked = level < sel.minLevel
                val short = sel.price - pet.coins
                Button(
                    onClick = { scope.launch { message = vm.buy(sel.id) ?: "${sel.name} is yours!" } },
                    enabled = !locked && short <= 0,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = p.accent),
                ) {
                    Text(
                        when { locked -> "Unlocks at level ${sel.minLevel}"; short > 0 -> "Need $short more coins"; else -> "Buy for ${sel.price}" },
                        fontFamily = LocalLook.current.theme.uiFont,
                    )
                }
                SubText(
                    when {
                        short > 0 && !locked -> "Finish a focus session to earn coins."
                        sel.slot == Slot.BACKDROP -> "${sel.name}. ${pet.name} wanders between all the rooms you own."
                        else -> sel.name
                    },
                    size = 12.sp, modifier = Modifier.padding(top = 6.dp), maxLines = 2,
                )
            } else {
                SubText(message ?: "Tap an item to try it on. Tap what you own to wear it.", size = 12.sp, maxLines = 3)
            }
        }
    }
    val catalogue: @Composable (Modifier) -> Unit = { mod ->
        Column(mod) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (s in listOf(Slot.HEAD, Slot.FACE, Slot.NECK, Slot.TOY, Slot.BED, Slot.BACKDROP)) {
                    val on = s == slot
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(if (on) p.accent else p.text.copy(alpha = 0.07f))
                            .clickable { slot = s; selected = null; message = null }.padding(horizontal = 14.dp, vertical = 7.dp),
                    ) { DeskText(s.label, size = 13.sp, weight = FontWeight.Medium, color = if (on) Color.White else p.text) }
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyVerticalGrid(GridCells.Adaptive(132.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(PetEngine.SHOP.filter { it.slot == slot }, key = { it.id }) { item ->
                    ItemCard(item, pet, level, item.id == selected) {
                        selected = item.id
                        message = null
                        if (item.id in pet.owned) {
                            if (pet.equipped[item.slot] == item.id && wearable(item.slot)) vm.unequip(item.slot) else vm.equip(item.id)
                        }
                    }
                }
            }
        }
    }

    if (isNarrow()) {
        DeskSheet("Shop", onClose) {
            preview(Modifier.fillMaxWidth(), Modifier.height(190.dp))
            Spacer(Modifier.height(8.dp))
            catalogue(Modifier.fillMaxWidth().weight(1f))
        }
    } else {
        DeskSheet("Shop", onClose) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                preview(Modifier.width(230.dp).fillMaxHeight(), Modifier.weight(1f))
                catalogue(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun ItemCard(item: ShopItem, pet: PetState, level: Int, selected: Boolean, onClick: () -> Unit) {
    val p = LocalLook.current.palette
    val owned = item.id in pet.owned
    val equipped = pet.equipped[item.slot] == item.id
    val locked = level < item.minLevel
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.clip(shape).background(p.text.copy(alpha = if (selected) 0.12f else 0.05f))
            .border(if (equipped || selected) 2.dp else 1.dp, if (equipped) p.accent else if (selected) p.accent.copy(alpha = 0.5f) else p.text.copy(alpha = 0.06f), shape)
            .clickable(onClick = onClick).padding(10.dp),
    ) {
        Canvas(Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(12.dp))) {
            val r = if (item.slot == Slot.BACKDROP) Rect(Offset.Zero, size) else Rect(size.width * 0.15f, 0f, size.width * 0.85f, size.height)
            drawItemIcon(item.id, item.slot, r)
            if (locked) drawRect(Color.Black.copy(alpha = 0.35f))
        }
        Spacer(Modifier.height(6.dp))
        DeskText(item.name, size = 13.sp, weight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            when {
                equipped -> SubText(if (item.slot in setOf(Slot.HEAD, Slot.FACE, Slot.NECK)) "Wearing" else "In use", size = 12.sp)
                owned -> SubText("Owned", size = 12.sp)
                locked -> { Icon(Icons.Rounded.Lock, null, Modifier.size(12.dp), tint = p.subtext); Spacer(Modifier.width(4.dp)); SubText("Level ${item.minLevel}", size = 12.sp) }
                else -> { CoinGlyph(Modifier.size(12.dp)); Spacer(Modifier.width(4.dp)); SubText("${item.price}", size = 12.sp) }
            }
        }
    }
}

@Composable
private fun BadgeSheet(pet: PetState, onClose: () -> Unit) {
    val c = pet.counters
    val stats: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SectionLabel("Together")
            StatLine("Focus sessions", "${c.focusSessions}")
            StatLine("Focus minutes", "${c.focusMinutes}")
            StatLine("Up at first alarm", "${c.wokeOnTime}")
            StatLine("Best streak", "${pet.bestStreak} days")
            StatLine("Pets and treats", "${c.pets} · ${c.treats}")
            Spacer(Modifier.height(8.dp))
            SectionLabel("How to earn")
            SubText("Focus session: 2 XP a minute + coins", size = 12.sp, maxLines = 2)
            SubText("Up at the first alarm: 30 XP, 15 coins", size = 12.sp, maxLines = 2)
            SubText("Visit each day: streak bonus coins", size = 12.sp, maxLines = 2)
            Spacer(Modifier.height(8.dp))
        }
    }
    val narrow = isNarrow()
    DeskSheet("Badges", onClose) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            if (!narrow) Column(Modifier.width(250.dp).fillMaxHeight().verticalScroll(rememberScrollState())) { stats() }
            LazyVerticalGrid(GridCells.Adaptive(190.dp), Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (narrow) item(span = { GridItemSpan(maxLineSpan) }) { stats() }
                items(PetEngine.BADGES, key = { it.id }) { b ->
                    val earned = b.id in pet.badges
                    val p = LocalLook.current.palette
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 78.dp).clip(RoundedCornerShape(18.dp)).background(p.text.copy(alpha = if (earned) 0.08f else 0.04f)).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Medal(earned, Modifier.size(46.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            DeskText(b.name, size = 14.sp, weight = FontWeight.SemiBold, color = if (earned) p.text else p.subtext, maxLines = 2)
                            SubText(b.description, size = 12.sp, maxLines = 3)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        SubText(label, size = 13.sp)
        Spacer(Modifier.weight(1f))
        DeskText(value, size = 13.sp, weight = FontWeight.Medium)
    }
}

/** A ribboned medal: gold with a star when earned, a faint outline when not. */
@Composable
fun Medal(earned: Boolean, modifier: Modifier = Modifier) {
    val sub = LocalLook.current.palette.subtext
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val r = w * 0.34f
        val c = Offset(w / 2, h * 0.6f)
        if (earned) {
            for (side in listOf(-1f, 1f)) {
                val ribbon = Path().apply {
                    moveTo(w / 2 + side * w * 0.04f, 0f); lineTo(w / 2 + side * w * 0.3f, 0f)
                    lineTo(w / 2 + side * w * 0.12f, c.y - r * 0.6f); lineTo(w / 2 - side * w * 0.08f, c.y - r * 0.6f); close()
                }
                drawPath(ribbon, if (side < 0) Color(0xFF5C7CFA) else Color(0xFFE64980))
            }
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF0B3), Color(0xFFF5B82E), Color(0xFFB7791F)), c.copy(x = c.x - r * 0.3f, y = c.y - r * 0.35f), r * 1.7f), r, c)
            drawCircle(Color(0xFF8A5A12).copy(alpha = 0.45f), r * 0.78f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.08f))
            val star = Path()
            for (i in 0 until 10) {
                val a = -PI / 2 + i * PI / 5
                val rr = if (i % 2 == 0) r * 0.5f else r * 0.22f
                val pt = Offset(c.x + (cos(a) * rr).toFloat(), c.y + (sin(a) * rr).toFloat())
                if (i == 0) star.moveTo(pt.x, pt.y) else star.lineTo(pt.x, pt.y)
            }
            star.close()
            drawPath(star, Color(0xFFFFFBEA))
        } else {
            drawCircle(sub.copy(alpha = 0.35f), r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.1f))
            drawCircle(sub.copy(alpha = 0.12f), r * 0.8f, c)
        }
    }
}

// ----------------------------------------------------------------------------- adoption

internal val suggestedNames = mapOf(
    Species.CAT to "Mochi", Species.FOX to "Ember", Species.RED_PANDA to "Maple",
    Species.SHIBA to "Hachi", Species.BUNNY to "Clover", Species.RACCOON to "Bandit",
)

/** The six species side by side (or stacked on a narrow screen), the chosen one highlighted. */
@Composable
internal fun SpeciesPicker(selected: Species, exclude: Species? = null, onPick: (Species) -> Unit) {
    val p = LocalLook.current.palette
    val all = Species.entries.filter { it != exclude }
        if (isNarrow()) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (s in all) {
                val on = s == selected
                val shape = RoundedCornerShape(20.dp)
                Row(
                    Modifier.fillMaxWidth().clip(shape).background(if (on) p.accent.copy(alpha = 0.16f) else p.card)
                        .border(if (on) 2.dp else 1.dp, if (on) p.accent else p.text.copy(alpha = 0.08f), shape)
                        .clickable { onPick(s) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(76.dp)) {
                        PetFigure(
                            PetState(adopted = true, species = s, name = s.label, equipped = emptyMap()),
                            if (on) Mood.HAPPY else Mood.CONTENT, Modifier.fillMaxSize(),
                            stageOverride = LifeStage.BABY, showParticles = false,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        DeskText(s.label, size = 17.sp, weight = FontWeight.SemiBold)
                        SubText(s.blurb, size = 13.sp, maxLines = 2)
                    }
                }
            }
        } else Row(Modifier.widthIn(max = 940.dp).fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (s in all) {
                val on = s == selected
                val shape = RoundedCornerShape(22.dp)
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(shape).background(if (on) p.accent.copy(alpha = 0.16f) else p.card)
                        .border(if (on) 2.dp else 1.dp, if (on) p.accent else p.text.copy(alpha = 0.08f), shape)
                        .clickable { onPick(s) }.padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth().height(100.dp)) {
                        PetFigure(
                            PetState(adopted = true, species = s, name = s.label, equipped = emptyMap()),
                            if (on) Mood.HAPPY else Mood.CONTENT, Modifier.fillMaxSize(),
                            stageOverride = LifeStage.BABY, showParticles = false,
                        )
                    }
                    DeskText(s.label, size = 16.sp, weight = FontWeight.SemiBold)
                    SubText(s.blurb, size = 12.sp, maxLines = 3, align = TextAlign.Center)
                }
            }
        }
}


@Composable
private fun AdoptScreen(vm: DeskViewModel) {
    val p = LocalLook.current.palette
    var species by remember { mutableStateOf(Species.FOX) }
    var name by remember { mutableStateOf("") }
    val finalName = name.trim().ifBlank { suggestedNames.getValue(species) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        DeskText("Adopt a desk pet", size = 28.sp, weight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        SubText("It grows when you focus, get up on time and say hello each day. It never gets sick or sad; when you're away it naps.", size = 14.sp, maxLines = 3, modifier = Modifier.widthIn(max = 640.dp))
        Spacer(Modifier.height(14.dp))
        val narrow = isNarrow()
        SpeciesPicker(species) { species = it }
        Spacer(Modifier.height(14.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(10.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(16) },
                label = { Text("Name") }, placeholder = { Text(suggestedNames.getValue(species)) },
                singleLine = true, modifier = if (narrow) Modifier.fillMaxWidth() else Modifier.width(240.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { vm.adopt(species, finalName) }),
            )
            Button(onClick = { vm.adopt(species, finalName) }, colors = ButtonDefaults.buttonColors(containerColor = p.accent), modifier = (if (narrow) Modifier.fillMaxWidth() else Modifier).height(52.dp)) {
                Text("Adopt $finalName", fontFamily = LocalLook.current.theme.uiFont, fontSize = 16.sp)
            }
        }
    }
}

/**
 * Swapping pets is a big moment, so it takes three deliberate steps: pick the new pet, read
 * exactly what changes, then a final "are you sure?".
 */
@Composable
internal fun ChangePetSheet(vm: DeskViewModel, onClose: () -> Unit) {
    val pet by vm.stores.pet.flow.collectAsStateWithLifecycle()
    val p = LocalLook.current.palette
    val warn = Color(0xFFE5484D)
    var species by remember { mutableStateOf(Species.entries.first { it != pet.species }) }
    var name by remember { mutableStateOf("") }
    var step by remember { mutableIntStateOf(0) }
    val finalName = name.trim().ifBlank { suggestedNames.getValue(species) }
    val level = PetEngine.level(pet.xp)
    val oldName = pet.name
    DeskSheet(if (step == 0) "Change pet" else "Say goodbye to $oldName?", onClose) {
        if (step == 0) {
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                SubText("Choose who moves onto your desk next.", size = 14.sp, maxLines = 2)
                Spacer(Modifier.height(12.dp))
                SpeciesPicker(species) { species = it }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(16) },
                    label = { Text("Name") }, placeholder = { Text(suggestedNames.getValue(species)) },
                    singleLine = true, modifier = if (isNarrow()) Modifier.fillMaxWidth() else Modifier.width(280.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                )
            }
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(onClick = onClose) { Text("Keep $oldName", color = p.subtext) }
                Button(onClick = { step = 1 }, colors = ButtonDefaults.buttonColors(containerColor = p.accent)) { Text("Continue") }
            }
        } else {
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    PetCard(pet, Mood.CONTENT, "$oldName · level $level")
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(28.dp), tint = p.subtext)
                    PetCard(PetState(adopted = true, species = species, name = finalName, equipped = emptyMap()), Mood.HAPPY, "$finalName · level 1")
                }
                Spacer(Modifier.height(10.dp))
                Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DeskText("$oldName the ${pet.species.label.lowercase()} leaves your desk. $finalName arrives as a baby at level 1.", size = 15.sp, maxLines = 3)
                    SubText("You keep ${pet.coins} coins, ${pet.owned.size} items, ${pet.badges.size} badges and your ${pet.streakDays}-day streak.", size = 13.sp, maxLines = 3)
                    DeskText("${oldName}'s level $level can't be brought back.", size = 13.sp, color = warn, maxLines = 2)
                }
            }
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(onClick = { step = 0 }) { Text("Back", color = p.subtext) }
                OutlinedButton(onClick = onClose) { Text("Keep $oldName", color = p.text) }
                Button(onClick = { step = 2 }, colors = ButtonDefaults.buttonColors(containerColor = warn)) { Text("Change to $finalName") }
            }
        }
    }
    if (step == 2) {
        AlertDialog(
            onDismissRequest = { step = 1 },
            title = { Text("Are you completely sure?") },
            text = { Text("$oldName and level $level will be gone for good. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { vm.changePet(species, finalName); onClose() }) { Text("Yes, welcome $finalName", color = warn) }
            },
            dismissButton = { TextButton(onClick = onClose) { Text("No, keep $oldName") } },
        )
    }
}

@Composable
private fun PetCard(pet: PetState, mood: Mood, caption: String) {
    val p = LocalLook.current.palette
    Column(
        Modifier.width(160.dp).clip(RoundedCornerShape(20.dp)).background(p.card).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(92.dp)) { PetFigure(pet, mood, Modifier.fillMaxSize(), showParticles = false) }
        DeskText(caption, size = 14.sp, weight = FontWeight.Medium)
    }
}
