package com.example.mszabliskov2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Wspólne klocki ekranów: duże przyciski (co najmniej 60 dp), karty i nagłówki.

private val CardShape = RoundedCornerShape(20.dp)
private val ButtonShape = RoundedCornerShape(16.dp)
private val ButtonPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)

/** Tekst, który nigdy nie łamie słowa w środku: gdy długie słowo się nie mieści, litery trochę maleją. */
@Composable
fun Label(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = fonts.body,
    color: Color = palette.text,
    align: TextAlign? = null
) {
    val glued = remember(text) { Texts.glue(text) }
    var fit by remember(text, style) { mutableStateOf(1f) }
    Text(
        text = glued,
        modifier = modifier,
        style = if (fit == 1f) style else style.copy(fontSize = style.fontSize * fit, lineHeight = style.lineHeight * fit),
        color = color,
        textAlign = align,
        onTextLayout = { if (fit > 0.55f && it.breaksWord(glued)) fit *= 0.92f }
    )
}

private fun TextLayoutResult.breaksWord(text: String): Boolean = (0 until lineCount - 1).any { line ->
    val end = getLineEnd(line)
    end in 1 until text.length && !text[end - 1].isWhitespace() && !text[end].isWhitespace() && text[end - 1] != '-'
}

@Composable
fun Heading(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = fonts.heading,
    color: Color = palette.text
) = Label(text, modifier.semantics { heading() }, style, color)

@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    filled: Boolean = true,
    enabled: Boolean = true
) {
    val size = modifier.fillMaxWidth().heightIn(min = 60.dp)
    val content: @Composable () -> Unit = {
        if (icon != null && room > 200f) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
        }
        Label(text, style = fonts.button, color = LocalContentColor.current, align = TextAlign.Center)
    }
    if (filled) {
        Button(
            onClick = onClick, modifier = size, enabled = enabled, shape = ButtonShape, contentPadding = ButtonPadding,
            colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.onPrimary)
        ) { content() }
    } else {
        OutlinedButton(
            onClick = onClick, modifier = size, enabled = enabled, shape = ButtonShape, contentPadding = ButtonPadding,
            border = BorderStroke(2.dp, palette.primary),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.card, contentColor = palette.primary)
        ) { content() }
    }
}

@Composable
fun InfoCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier = modifier.fillMaxWidth().clip(CardShape).background(palette.card).padding(18.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    content = content
)

/** Cała karta jest jednym dużym przyciskiem prowadzącym dalej. */
@Composable
fun LinkCard(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null
) = Row(
    modifier = modifier
        .fillMaxWidth()
        .clip(CardShape)
        .background(palette.card)
        .clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 68.dp)
        .padding(horizontal = 18.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp)
) {
    if (icon != null && room > 230f) {
        Icon(icon, contentDescription = null, tint = palette.primary, modifier = Modifier.size(30.dp))
    }
    Column(Modifier.weight(1f)) {
        Label(title, style = fonts.button)
        if (!subtitle.isNullOrBlank()) Label(subtitle, style = fonts.small, color = palette.textSoft)
    }
    Icon(AppIcons.Next, contentDescription = null, tint = palette.primary, modifier = Modifier.size(28.dp))
}

/** Opcja do wyboru: zaznaczona ma ramkę i znak, nie tylko inny kolor. */
@Composable
fun ChoiceCard(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) = Row(
    modifier = modifier
        .fillMaxWidth()
        .clip(CardShape)
        .background(if (isSelected) palette.chip else palette.card)
        .border(if (isSelected) 3.dp else 1.dp, if (isSelected) palette.primary else palette.line, CardShape)
        .clickable(role = Role.RadioButton, onClick = onClick)
        .semantics { selected = isSelected }
        .heightIn(min = 64.dp)
        .padding(horizontal = 18.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Column(Modifier.weight(1f)) {
        Label(title, style = fonts.button)
        if (!subtitle.isNullOrBlank()) Label(subtitle, style = fonts.small, color = palette.textSoft)
    }
    if (isSelected) {
        Icon(AppIcons.Check, contentDescription = null, tint = palette.primary, modifier = Modifier.size(30.dp))
    }
}

/** Kafelek z krótkim napisem, np. godziną, układany w siatkę. */
@Composable
fun Tile(text: String, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) = Box(
    modifier = modifier
        .clip(ButtonShape)
        .background(if (isSelected) palette.primary else palette.card)
        .border(if (isSelected) 3.dp else 1.dp, if (isSelected) palette.primary else palette.line, ButtonShape)
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { selected = isSelected }
        .heightIn(min = 60.dp)
        .padding(horizontal = 4.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center
) {
    Label(text, style = fonts.button, color = if (isSelected) palette.onPrimary else palette.text, align = TextAlign.Center)
}

@Composable
fun <T> TileGrid(items: List<T>, columns: Int, tile: @Composable (T, Modifier) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(columns).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { tile(it, Modifier.weight(1f).fillMaxHeight()) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }

@Composable
fun Strip(text: String, isUrgent: Boolean, icon: ImageVector) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .clip(ButtonShape)
        .background(if (isUrgent) palette.hurry else palette.good)
        .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
) {
    val color = if (isUrgent) palette.onHurry else palette.onGood
    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(28.dp))
    Label(text, style = fonts.button, color = color)
}

@Composable
fun IconLine(icon: ImageVector, text: String, style: TextStyle = fonts.body) = Row(
    horizontalArrangement = Arrangement.spacedBy(10.dp)
) {
    Icon(icon, contentDescription = null, tint = palette.textSoft, modifier = Modifier.size(26.dp))
    Label(text, style = style, color = palette.textSoft)
}

@Composable
fun HourChip(text: String) = Box(
    Modifier.clip(RoundedCornerShape(12.dp)).background(palette.chip).padding(horizontal = 13.dp, vertical = 7.dp)
) {
    Label(text, style = fonts.heading, color = palette.onChip)
}

/** Układa elementy w wierszach i przenosi nadmiar niżej, przy każdej wielkości liter. */
@Composable
fun Wrap(modifier: Modifier = Modifier, gap: Dp = 8.dp, content: @Composable () -> Unit) =
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val space = gap.roundToPx()
        val items = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val positions = ArrayList<Pair<Int, Int>>(items.size)
        var x = 0
        var y = 0
        var rowHeight = 0
        items.forEach { item ->
            if (x > 0 && x + item.width > constraints.maxWidth) {
                x = 0
                y += rowHeight + space
                rowHeight = 0
            }
            positions += x to y
            x += item.width + space
            rowHeight = maxOf(rowHeight, item.height)
        }
        layout(constraints.maxWidth, (y + rowHeight).coerceAtLeast(constraints.minHeight)) {
            items.forEachIndexed { i, item -> item.placeRelative(positions[i].first, positions[i].second) }
        }
    }

/** Tarcza zegara z godziną mszy. Ozdoba: godzina jest też zapisana cyframi. */
@Composable
fun ClockFace(time: LocalTime, modifier: Modifier = Modifier) {
    val face = palette.chip
    val ink = palette.primary
    val accent = palette.gold
    Canvas(modifier) {
        val r = size.minDimension / 2
        fun at(turn: Double, length: Float) = Offset(
            center.x + (sin(turn * 2 * PI) * length).toFloat(),
            center.y - (cos(turn * 2 * PI) * length).toFloat()
        )
        drawCircle(face, r)
        for (i in 0 until 12) {
            val main = i % 3 == 0
            drawLine(ink, at(i / 12.0, r * if (main) 0.76f else 0.84f), at(i / 12.0, r * 0.92f), r * if (main) 0.07f else 0.04f)
        }
        val minutes = time.minute / 60.0
        drawLine(ink, center, at((time.hour % 12 + minutes) / 12.0, r * 0.5f), r * 0.11f, StrokeCap.Round)
        drawLine(ink, center, at(minutes, r * 0.7f), r * 0.075f, StrokeCap.Round)
        drawCircle(accent, r * 0.09f)
    }
}

@Composable
fun Waiting(text: String) = Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally)
) {
    CircularProgressIndicator(color = palette.primary)
    Label(text, style = fonts.button)
}

/** Ekran z przyciskiem "Wróć", tytułem i przewijaną treścią. */
@Composable
fun BackScreen(title: String, onBack: () -> Unit, state: LazyListState = rememberLazyListState(), content: LazyListScope.() -> Unit) =
    Column(Modifier.fillMaxSize().background(palette.background)) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(palette.frame)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(ButtonShape)
                    .clickable(role = Role.Button, onClick = onBack)
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(AppIcons.Back, contentDescription = null, tint = palette.onFrame, modifier = Modifier.size(30.dp))
                Label("Wróć", style = fonts.button, color = palette.onFrame)
            }
        }
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 18.dp, bottom = 24.dp + bottom),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Tytuł przewija się razem z treścią, żeby przy dużych literach nie zabierał ekranu
            item { Heading(title, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp), fonts.title) }
            content()
        }
    }

@Composable
fun BigDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    dismiss: String?,
    onDismiss: () -> Unit
) {
    // Okno Androida ma własną wielkość liter, dlatego przekazujemy mu ustawienie z aplikacji
    val density = LocalDensity.current
    Dialog(onDismissRequest = onDismiss) {
        CompositionLocalProvider(LocalDensity provides density) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CardShape)
                    .background(palette.card)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Heading(title, style = fonts.title)
                Label(text, Modifier.padding(bottom = 6.dp))
                BigButton(confirm, onConfirm)
                if (dismiss != null) BigButton(dismiss, onDismiss, filled = false)
            }
        }
    }
}

/** Pole w nagłówku: mały podpis i duża wartość, całe do naciśnięcia. */
@Composable
fun HeaderField(label: String, value: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) = Row(
    modifier = modifier
        .clip(ButtonShape)
        .background(palette.field)
        .clickable(role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) { contentDescription = "$label: $value. Zmień" }
        .heightIn(min = 68.dp)
        .padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp)
) {
    Icon(icon, contentDescription = null, tint = palette.onField, modifier = Modifier.size(26.dp))
    Column(Modifier.weight(1f)) {
        Label(label, style = fonts.small, color = palette.onFieldSoft)
        Label(value, style = fonts.button, color = palette.onField)
    }
}
