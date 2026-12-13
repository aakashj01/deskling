package com.deskling.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deskling.DeskViewModel
import com.deskling.core.CountdownMath
import com.deskling.data.StickyNote
import com.deskling.ui.components.DeskSheet
import com.deskling.ui.components.DeskText
import com.deskling.ui.components.SectionLabel
import com.deskling.ui.components.SubText
import com.deskling.ui.components.WheelPicker
import com.deskling.ui.components.rememberNow
import com.deskling.ui.theme.LocalLook
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val Inks = listOf(Color(0xFF263238), Color(0xFFD32F2F), Color(0xFF1565C0), Color(0xFF2E7D32), Color(0xFF6A1B9A))

/** Draw a note with your finger. It shows on the home screen's sticky-note card. */
@Composable
fun NoteEditor(vm: DeskViewModel, onClose: () -> Unit) {
    val saved by vm.stores.note.flow.collectAsStateWithLifecycle()
    val strokes = remember { mutableStateListOf<StickyNote.Stroke>().apply { addAll(saved.strokes) } }
    val current = remember { mutableStateListOf<Float>() }
    var ink by remember { mutableIntStateOf(0) }
    var paper by remember { mutableIntStateOf(saved.paper) }
    val p = LocalLook.current.palette

    fun save() { vm.saveNote(StickyNote(strokes.toList(), paper)); onClose() }

    DeskSheet("Sticky note", onClose) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            Box(
                Modifier.fillMaxHeight().aspectRatio(2f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(16.dp))
                    .background(NotePapers[paper % NotePapers.size])
                    .pointerInput(ink) {
                        detectDragGestures(
                            onDragStart = { o -> current.clear(); current += o.x / size.width; current += o.y / size.height },
                            onDrag = { change, _ ->
                                change.consume()
                                current += (change.position.x / size.width).coerceIn(0f, 1f)
                                current += (change.position.y / size.height).coerceIn(0f, 1f)
                            },
                            onDragEnd = {
                                if (current.size >= 4) strokes += StickyNote.Stroke(Inks[ink].toArgb(), current.toList())
                                current.clear()
                            },
                        )
                    },
            ) {
                val live = if (current.size >= 4) strokes + StickyNote.Stroke(Inks[ink].toArgb(), current.toList()) else strokes.toList()
                NoteDrawing(StickyNote(live, paper), Modifier.fillMaxSize())
                if (strokes.isEmpty() && current.isEmpty()) {
                    Text("Write or doodle here", Modifier.align(Alignment.Center), color = Color(0x55000000), fontSize = 18.sp, fontFamily = LocalLook.current.theme.uiFont)
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Ink")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Inks.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(c)
                                .border(if (i == ink) 3.dp else 0.dp, p.accent, CircleShape).clickable { ink = i },
                        )
                    }
                }
                SectionLabel("Paper")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NotePapers.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(c)
                                .border(if (i == paper) 3.dp else 0.dp, p.accent, RoundedCornerShape(8.dp)).clickable { paper = i },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) }) { Icon(Icons.Rounded.Undo, "Undo", tint = p.text) }
                    TextButton(onClick = { strokes.clear() }) { Text("Clear", color = p.text) }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = ::save, colors = ButtonDefaults.buttonColors(containerColor = p.accent)) { Text("Save") }
                }
            }
        }
    }
}

/** Add and remove countdowns (birthdays, trips, deadlines) shown on the home screen. */
@Composable
fun CountdownEditor(vm: DeskViewModel, onClose: () -> Unit) {
    val countdowns by vm.stores.countdowns.flow.collectAsStateWithLifecycle()
    val today = rememberNow(60_000).toLocalDate()
    val p = LocalLook.current.palette
    var title by remember { mutableStateOf("") }
    val start = today.plusDays(30)
    var day by remember { mutableIntStateOf(start.dayOfMonth) }
    var month by remember { mutableIntStateOf(start.monthValue) }
    var year by remember { mutableIntStateOf(start.year) }
    var yearly by remember { mutableStateOf(false) }
    val ym = java.time.YearMonth.of(year, month)
    val date = LocalDate.of(year, month, day.coerceAtMost(ym.lengthOfMonth()))

    DeskSheet("Countdowns", onClose) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                SectionLabel("Counting down to")
                if (countdowns.isEmpty()) SubText("Nothing yet. Add a birthday, a trip or a deadline.", size = 14.sp, maxLines = 2)
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(countdowns.sortedBy { CountdownMath.daysUntil(it, today) }, key = { it.id }) { c ->
                        val d = CountdownMath.daysUntil(c, today)
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.card).padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                DeskText(c.title, size = 16.sp, weight = FontWeight.Medium)
                                SubText(CountdownMath.targetDate(c, today).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())) + if (c.yearly) " · every year" else "", size = 12.sp)
                            }
                            DeskText(CountdownMath.label(d), size = 15.sp, weight = FontWeight.SemiBold, color = p.accent)
                            IconButton(onClick = { vm.deleteCountdown(c.id) }) { Icon(Icons.Rounded.Delete, "Delete", tint = p.subtext) }
                        }
                    }
                }
            }
            Column(Modifier.width(330.dp).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("What's coming up?") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    WheelPicker(31, start.dayOfMonth - 1, { "${it + 1}" }, { day = it + 1 }, Modifier.width(70.dp), itemHeight = 40.dp, textSize = 24.sp)
                    WheelPicker(12, start.monthValue - 1, { Month.of(it + 1).getDisplayName(TextStyle.SHORT, Locale.getDefault()) }, { month = it + 1 }, Modifier.width(96.dp), itemHeight = 40.dp, textSize = 24.sp)
                    WheelPicker(6, start.year - today.year, { "${today.year + it}" }, { year = today.year + it }, Modifier.width(100.dp), itemHeight = 40.dp, textSize = 24.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DeskText("Every year", size = 15.sp, modifier = Modifier.weight(1f))
                    Switch(yearly, { yearly = it }, colors = SwitchDefaults.colors(checkedTrackColor = p.accent))
                }
                Button(
                    onClick = { vm.addCountdown(title.ifBlank { "Countdown" }, date, yearly); title = "" },
                    enabled = !date.isBefore(today) || yearly,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = p.accent),
                ) { Text("Add · " + date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))) }
            }
        }
    }
}
