package app.daybook.expenses.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.daybook.expenses.R
import app.daybook.expenses.logic.addPeople
import app.daybook.expenses.logic.splitPeople

/**
 * The people of a record. Each one is a chip with a cross; touch and hold moves it. [people] is what is kept,
 * "Rafi, Nadia"; [typing] is a name still being written, which counts as well when the form is saved.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NamesField(label: String, people: String, typing: String, known: List<String>, onForget: (name: String, forget: Boolean) -> Unit, onNext: () -> Unit, onChange: (people: String, typing: String) -> Unit) {
    val p = LocalPalette.current
    val names = splitPeople(people)
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val view = remember { BringIntoViewRequester() }
    val write = remember { FocusRequester() }
    val suggestions = suggest(known.filter { n -> names.none { it.equals(n, true) } }, typing)
    fun add(more: String) = onChange(addPeople(people, more), "")

    // Leaving the field finishes the name you were writing.
    var wasIn by remember { mutableStateOf(false) }
    LaunchedEffect(focused) { if (wasIn && !focused && typing.isNotBlank()) add(typing); wasIn = focused }
    KeepInSight(view, focused, suggestions.isEmpty() to names.size)

    Column(Modifier.fillMaxWidth().bringIntoViewRequester(view)) {
        // The name of the field opens it too, as it does everywhere else.
        Text(label, Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures { write.requestFocus() } }.padding(start = 18.dp, end = 18.dp, top = 10.dp), color = if (focused) p.accent else p.ink2, style = Type.small)
        if (names.isNotEmpty()) {
            val shelf = rememberShelf(names) { from, to -> onChange(names.moved(from, to).joinToString(", "), typing) }
            FlowRow(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 7.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                names.forEach { name -> key(name) { NameChip(name, Modifier.movable(shelf, name, Pill)) { onChange(names.filter { it != name }.joinToString(", "), typing) } } }
            }
            if (names.size > 1) Text("Touch and hold a name to move it", Modifier.padding(start = 18.dp, end = 18.dp, top = 7.dp), color = p.ink2, style = Type.small)
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                typing,
                { text ->
                    // A comma or a new line ends a name.
                    val cut = text.indexOfLast { it == ',' || it == '\n' }
                    if (cut < 0) onChange(people, text) else onChange(addPeople(people, text.take(cut).replace('\n', ',')), text.substring(cut + 1).trimStart())
                },
                Modifier.weight(1f).focusRequester(write).semantics { contentDescription = label }, textStyle = Type.body.copy(color = p.ink, fontSize = 16.sp), cursorBrush = SolidColor(p.accent), singleLine = true, interactionSource = source,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next), keyboardActions = KeyboardActions(onNext = { if (typing.isBlank()) onNext() else add(typing) }),
                decorationBox = { inner ->
                    Box(Modifier.padding(start = 18.dp, end = 10.dp, top = if (names.isEmpty()) 0.dp else 9.dp, bottom = 10.dp)) {
                        if (typing.isEmpty()) Text(if (names.isEmpty()) "Name, or several with commas" else "Add another person", color = p.ink3, style = Type.body.copy(fontSize = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        inner()
                    }
                },
            )
            if (typing.isNotBlank()) Box(Modifier.size(40.dp).press(sink = .9f) { add(typing) }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(p.tint), contentAlignment = Alignment.Center) { Glyph(R.drawable.ic_plus, p.accent, 16.dp, "Add this person") }
            }
        }
        if (focused) Suggestions(suggestions, onForget, ::add)
    }
}

@Composable
private fun NameChip(name: String, modifier: Modifier, onRemove: () -> Unit) {
    val p = LocalPalette.current
    Row(modifier.height(40.dp).clip(Pill).background(p.fill).padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Face(name, 28.dp)
        Text(name, Modifier.padding(start = 8.dp).widthIn(max = 190.dp), color = p.ink, style = Type.medium.copy(fontSize = 14.5.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.size(40.dp).press(sink = .88f, onClick = onRemove), contentAlignment = Alignment.Center) { Glyph(R.drawable.ic_close, p.ink2, 14.dp, "Remove $name") }
    }
}
