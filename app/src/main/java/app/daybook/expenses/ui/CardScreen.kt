package app.daybook.expenses.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.expenses.R
import app.daybook.expenses.data.CardBack
import app.daybook.expenses.data.Todo
import app.daybook.expenses.phone.CardPhoto
import app.daybook.expenses.phone.CardStyle
import app.daybook.expenses.phone.Invite
import app.daybook.expenses.phone.Photos
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

/** The invitation, its colours or your own picture, and where to send it. */
@Composable
fun CardScreen(vm: DaybookViewModel, id: String) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val todos by vm.todos.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf(settings.name) }
    var plain by rememberSaveable { mutableStateOf(CardStyle.entries.firstOrNull { it.name == settings.card } ?: CardStyle.RED) }
    val event = (todos ?: return Waiting()).firstOrNull { it.id == id } ?: return Waiting()
    val back = settings.cards[id]
    // With a picture, the colours lie over it and belong to this card alone.
    val style = back?.let { b -> CardStyle.entries.firstOrNull { it.name == b.style } } ?: plain
    val photo by produceState<Bitmap?>(null, back?.photo) { value = null; value = back?.let { Photos.load(context, it.photo, 1000) } }
    val picture = rememberCard(event, name.trim(), style, back, photo)
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { it?.let { uri -> vm.saveCard(context, event, style, uri) } }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { uri -> vm.useOnCard(context, event, uri, style) } }
    fun choose() = gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    fun send(where: Invite.Where) = vm.shareCard(context, event, style, where)

    Page(
        "Share the card", nav::back, smallTitle = true, heroHeight = 430.dp,
        actions = { RoundButton(R.drawable.ic_pencil, "Edit the event") { if (nav.stack.getOrNull(nav.stack.size - 2) == "event/$id") nav.back() else nav.go("event/$id") } },
        footer = {
            Row(Modifier.fillMaxWidth()) {
                SendButton("WhatsApp", R.drawable.ic_whatsapp_on, 0xFF1FA855, Modifier.weight(1f)) { send(Invite.Where.WHATSAPP) }
                SendButton("Messenger", R.drawable.ic_messenger_on, 0xFF2F7BE5, Modifier.weight(1f)) { send(Invite.Where.MESSENGER) }
                SendButton("Email", R.drawable.ic_envelope_on, 0xFFC2364C, Modifier.weight(1f)) { send(Invite.Where.EMAIL) }
                SendButton("Save", R.drawable.ic_save_on, 0xFF6D6873, Modifier.weight(1f)) { save.launch("Invitation ${event.title.filter { it.isLetterOrDigit() || it == ' ' }.trim()}.png") }
                SendButton("More", R.drawable.ic_share_on, 0xFF6D6873, Modifier.weight(1f)) { send(Invite.Where.MORE) }
            }
        },
    ) {
        val shape = RoundedCornerShape(30.dp)
        Box(Modifier.padding(start = 40.dp, end = 40.dp, top = 6.dp).fillMaxWidth().aspectRatio(Invite.WIDTH.toFloat() / Invite.HEIGHT)) {
            picture?.let {
                Image(
                    it.asImageBitmap(), "Invitation. " + Invite.text(event, name.trim()),
                    Modifier.fillMaxSize().shadow(18.dp, shape, ambientColor = Color(0xFF3A0A16), spotColor = Color(0xFF3A0A16)).clip(shape),
                )
            }
        }
        Row(Modifier.align(Alignment.CenterHorizontally).padding(start = Edge, end = Edge, top = 20.dp).widthIn(max = 52.dp * (CardStyle.entries.size + if (back == null) 0 else 1))) {
            CardStyle.entries.forEach { s ->
                Swatch(Modifier.weight(1f), s == style && back?.color == null, "${s.name.lowercase()} card", Brush.linearGradient(listOf(Color(s.top), Color(s.end)))) {
                    if (back == null) { plain = s; vm.change { it.copy(card = s.name) } } else vm.setCard(event, back.copy(style = s.name, color = null))
                }
            }
            if (back != null) Swatch(Modifier.weight(1f), back.color != null, "Your own colour", back.color?.let { SolidColor(Color(it)) } ?: Brush.sweepGradient(RAINBOW), R.drawable.ic_plus.takeIf { back.color == null }) {
                nav.sheet = { ColorSheet(back.color ?: style.end, tile = R.drawable.ic_image) { c -> vm.settings.value.cards[id]?.let { vm.setCard(event, it.copy(color = c)) }; nav.sheet = null } }
            }
        }
        if (back == null) SoftButton("Use your own photo", Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp), R.drawable.ic_image) { choose() }
        else {
            Spacer(Modifier.height(16.dp))
            Card(Modifier.padding(horizontal = Edge), padding = PaddingValues(18.dp)) {
                val color = Color(back.color ?: style.end)
                Slide("Colour over the photo", back.strength / MOST, "${(back.strength * 100).roundToInt()}%", Brush.horizontalGradient(listOf(color.copy(alpha = 0f), color.copy(alpha = MOST))), color) { vm.setCard(event, back.copy(strength = it * MOST)) }
                val sideways = photo?.let { Invite.sideways(it.width, it.height) }
                if (sideways != null) {
                    Spacer(Modifier.height(8.dp))
                    val where = if (back.at < .2f) 0 else if (back.at > .8f) 2 else 1
                    Slide("Part that shows", back.at, (if (sideways) listOf("Left", "Middle", "Right") else listOf("Top", "Middle", "Bottom"))[where], SolidColor(Color.Transparent), p.accent) { vm.setCard(event, back.copy(at = it)) }
                }
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SoftButton("Change photo", Modifier.weight(1f)) { choose() }
                    SoftButton("Remove", Modifier.weight(1f)) { vm.setCard(event, null) }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Form { Field("Your name on the card", name, { n -> name = n; vm.change { it.copy(name = n.trim()) } }, hint = "Optional", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words)) }
        Spacer(Modifier.height(4.dp))
    }
}

/** The most a colour covers: some of the picture always stays in sight. */
private const val MOST = .9f

/**
 * The card as it will be sent. While a slider moves, only the newest position is drawn once the last one is done,
 * so the picture keeps up with the finger instead of working through every step.
 */
@Composable
private fun rememberCard(event: Todo, name: String, style: CardStyle, back: CardBack?, photo: Bitmap?): Bitmap? {
    val context = LocalContext.current
    val wanted by rememberUpdatedState(Wanted(event, name, style, back, photo))
    val picture = remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(Unit) {
        snapshotFlow { wanted }.conflate().collect { w ->
            // A picture that is still being opened is worth waiting for.
            if (w.back == null || w.photo != null) picture.value = withContext(Dispatchers.Default) { Invite.draw(context, w.event, w.name, w.style, .75f, w.photo?.takeIf { w.back != null }?.let { CardPhoto(it, w.back!!) }) }
        }
    }
    return picture.value
}

private data class Wanted(val event: Todo, val name: String, val style: CardStyle, val back: CardBack?, val photo: Bitmap?)

@Composable
private fun Swatch(modifier: Modifier, on: Boolean, label: String, fill: Brush, icon: Int? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(modifier, contentAlignment = Alignment.Center) {
        // Seven of them still fit on a narrow phone, and stay round.
        Box(
            Modifier.widthIn(max = 42.dp).fillMaxWidth().aspectRatio(1f).press(sink = .88f, onClick = onClick).semantics { selected = on; contentDescription = label }.then(if (on) Modifier.border(2.5.dp, p.accent, CircleShape) else Modifier).padding(5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.fillMaxSize().clip(CircleShape).background(fill).border(1.dp, p.rule, CircleShape), contentAlignment = Alignment.Center) {
                if (icon != null) Box(Modifier.size(20.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) { Glyph(icon, Color(0xFF26222A), 11.dp) }
            }
        }
    }
}

@Composable
private fun SendButton(label: String, icon: Int, color: Long, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.press(sink = .9f, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Tile(icon, color, 52.dp)
        BasicText(label, Modifier.padding(top = 6.dp), style = Type.tick.copy(color = LocalPalette.current.ink), maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(8.sp, Type.tick.fontSize, .5.sp))
    }
}
