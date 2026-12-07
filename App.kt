package com.example.jarvislauncher

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

object Hud {
    val Bg = Color(0xFF05080D)
    val Panel = Color(0xFF0B121A)
    val Cyan = Color(0xFF4FD8FF)
    val CyanDim = Color(0xFF1E6F8F)
    val Red = Color(0xFFFF2D55)
    val Text = Color(0xFFB8E8F7)
    val White = Color(0xFFEAFBFF)
}

@Composable
fun HudTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Hud.Cyan,
            secondary = Hud.Red,
            background = Hud.Bg,
            surface = Hud.Panel,
            onBackground = Hud.Text,
            onSurface = Hud.Text
        ),
        content = content
    )
}

/** Visual/behavioural state of the assistant orb. Step 2 will drive this from real STT/LLM/TTS. */
enum class AssistantState { Idle, Listening, Thinking, Speaking }

data class AlertUi(val title: String, val body: String)

data class HomeUiState(
    val time: String = "",
    val date: String = "",
    val assistant: AssistantState = AssistantState.Idle,
    val selectedMenu: Int = -1,
    val alert: AlertUi? = AlertUi("BED TIME IN 15 MIN", "Wind down. Screen off soon.")
)

class HomeViewModel : ViewModel() {
    private val _ui = MutableStateFlow(HomeUiState())
    val ui: StateFlow<HomeUiState> = _ui

    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
    private val dateFmt = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Locale.getDefault())

    init {
        viewModelScope.launch {
            while (true) {
                val now = LocalDateTime.now()
                _ui.update { it.copy(time = now.format(timeFmt), date = now.format(dateFmt).uppercase()) }
                delay(1000)
            }
        }
    }

    fun selectMenu(i: Int) = _ui.update { it.copy(selectedMenu = if (it.selectedMenu == i) -1 else i) }
    fun dismissAlert() = _ui.update { it.copy(alert = null) }

    /** Hold-to-talk. DEMO ONLY: fakes Thinking -> Speaking -> Idle so you can see the orb animate. */
    fun onMic(pressed: Boolean) {
        if (pressed) {
            _ui.update { it.copy(assistant = AssistantState.Listening) }
        } else viewModelScope.launch {
            _ui.update { it.copy(assistant = AssistantState.Thinking) }
            delay(1500)
            _ui.update { it.copy(assistant = AssistantState.Speaking) }
            delay(1800)
            _ui.update { it.copy(assistant = AssistantState.Idle) }
        }
    }
}

/** Animated "arc reactor" orb. Reacts to the assistant state (idle / listening / thinking / speaking). */
@Composable
fun ReactorOrb(state: AssistantState, modifier: Modifier = Modifier) {
    val speed = when (state) {
        AssistantState.Idle -> 1f
        AssistantState.Listening -> 1.6f
        AssistantState.Thinking -> 3.2f
        AssistantState.Speaking -> 2f
    }
    val accent = if (state == AssistantState.Thinking) Hud.Red else Hud.Cyan

    // Smooth, state-dependent rotation (accumulate angle so speed changes never jump)
    var angle by remember { mutableFloatStateOf(0f) }
    val speedNow by rememberUpdatedState(speed)
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { n ->
                if (last != 0L) angle = (angle + (n - last) / 1e9f * 30f * speedNow) % 3600f
                last = n
            }
        }
    }

    val t = rememberInfiniteTransition(label = "orb")
    val pulse by t.animateFloat(
        0.94f, 1.06f,
        infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse"
    )
    val ripple by t.animateFloat(
        0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "ripple"
    )

    Canvas(modifier.aspectRatio(1f)) {
        val c = center
        val r = size.minDimension / 2f

        // soft glow
        drawCircle(
            Brush.radialGradient(listOf(accent.copy(alpha = 0.32f), Color.Transparent), c, r),
            radius = r
        )
        // listening ripple
        if (state == AssistantState.Listening) {
            drawCircle(accent.copy(alpha = (1f - ripple) * 0.6f), r * (0.55f + 0.45f * ripple), c, style = Stroke(3f))
        }
        // outer dashed ring
        rotate(angle * 0.4f, c) {
            drawCircle(
                accent.copy(alpha = 0.55f), r * 0.96f, c,
                style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 10f)))
            )
        }
        // three counter-rotating arc segments
        rotate(-angle * 0.8f, c) {
            for (i in 0 until 3) {
                drawArc(
                    accent, i * 120f + 10f, 70f, false,
                    topLeft = Offset(c.x - r * 0.82f, c.y - r * 0.82f),
                    size = Size(r * 1.64f, r * 1.64f),
                    style = Stroke(4f, cap = StrokeCap.Round)
                )
            }
        }
        // inner bright ring
        drawCircle(Hud.White.copy(alpha = 0.9f), r * 0.55f * pulse, c, style = Stroke(3f))
        // swirling spirals (the "vortex" in the middle)
        for (k in 0 until 3) {
            rotate(angle * (1.5f + k * 0.4f) + k * 120f, c) {
                drawPath(spiral(c, r * 0.5f), accent.copy(alpha = 0.85f), style = Stroke(2.2f))
            }
        }
        // core
        drawCircle(
            Brush.radialGradient(listOf(Color.White, accent, Color.Transparent), c, r * 0.14f * pulse),
            radius = r * 0.14f * pulse, center = c
        )
    }
}

private fun spiral(c: Offset, maxR: Float): Path = Path().apply {
    moveTo(c.x, c.y)
    var t = 0f
    while (t <= 1f) {
        val a = t * 4f * PI.toFloat()
        lineTo(c.x + maxR * t * cos(a), c.y + maxR * t * sin(a))
        t += 0.02f
    }
}

private const val START = 160f     // canvas degrees (0 = 3 o'clock, clockwise)
private const val TOTAL = 220f     // arc covers the top of the ring like the reference HUD
private const val GAP = 2.5f

/** Curved segmented menu that wraps around the orb. */
@Composable
fun RadialMenu(
    items: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val measurer = rememberTextMeasurer()
    val seg = TOTAL / items.size

    Canvas(
        modifier
            .aspectRatio(1f)
            .pointerInput(items.size) {
                detectTapGestures { p ->
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val R = size.width / 2f
                    val dx = p.x - c.x
                    val dy = p.y - c.y
                    val dist = hypot(dx, dy)
                    if (dist in R * 0.62f..R) {
                        val a = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
                        val rel = (a - START + 720f) % 360f
                        if (rel < TOTAL) onSelect((rel / seg).toInt().coerceIn(0, items.lastIndex))
                    }
                }
            }
    ) {
        val c = center
        val R = size.minDimension / 2f
        val ringR = R * 0.80f
        val stroke = R * 0.17f
        val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 9.sp, color = Hud.White)

        items.forEachIndexed { i, label ->
            val s = START + i * seg + GAP / 2
            val on = i == selected
            drawArc(
                color = if (on) Hud.Cyan.copy(alpha = 0.55f) else Hud.CyanDim.copy(alpha = 0.35f),
                startAngle = s, sweepAngle = seg - GAP, useCenter = false,
                topLeft = Offset(c.x - ringR, c.y - ringR), size = Size(ringR * 2, ringR * 2),
                style = Stroke(stroke)
            )
            drawArc(                                   // thin outline on the outer edge
                color = if (on) Hud.Cyan else Hud.CyanDim,
                startAngle = s, sweepAngle = seg - GAP, useCenter = false,
                topLeft = Offset(c.x - (ringR + stroke / 2), c.y - (ringR + stroke / 2)),
                size = Size((ringR + stroke / 2) * 2, (ringR + stroke / 2) * 2),
                style = Stroke(2f, cap = StrokeCap.Round)
            )
            val mid = Math.toRadians((START + (i + 0.5f) * seg).toDouble())
            val tl = measurer.measure(label, style)
            drawText(
                tl,
                topLeft = Offset(
                    c.x + ringR * cos(mid).toFloat() - tl.size.width / 2f,
                    c.y + ringR * sin(mid).toFloat() - tl.size.height / 2f
                )
            )
        }
    }
}

data class DockItem(val label: String, val onClick: () -> Unit)

/** Curved bottom dock: 2 shortcuts - hold-to-talk mic - 2 shortcuts. */
@Composable
fun ArcDock(
    left: List<DockItem>,          // exactly 2
    right: List<DockItem>,         // exactly 2
    micActive: Boolean,
    onMic: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxWidth().height(128.dp)) {
        Canvas(Modifier.matchParentSize()) {
            val p = Path().apply {
                moveTo(size.width * 0.04f, size.height * 0.22f)
                quadraticTo(size.width / 2f, size.height * 1.25f, size.width * 0.96f, size.height * 0.22f)
            }
            drawPath(p, Hud.CyanDim, style = Stroke(2f))
        }
        Row(
            Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Top
        ) {
            left.forEachIndexed { i, it -> DockButton(it, if (i == 0) 6.dp else 34.dp) }
            Mic(micActive, onMic)
            right.forEachIndexed { i, it -> DockButton(it, if (i == 0) 34.dp else 6.dp) }
        }
    }
}

@Composable
private fun DockButton(item: DockItem, top: androidx.compose.ui.unit.Dp) {
    Column(
        Modifier.padding(top = top).clickable { item.onClick() }.padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(38.dp).border(1.dp, Hud.Cyan, CircleShape).background(Hud.Panel, CircleShape))
        Spacer(Modifier.height(4.dp))
        Text(item.label, color = Hud.Text, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun Mic(active: Boolean, onMic: (Boolean) -> Unit) {
    val c = if (active) Hud.Red else Hud.Cyan
    Column(Modifier.padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(58.dp)
                .border(2.dp, c, CircleShape)
                .background(c.copy(alpha = 0.15f), CircleShape)
                .pointerInput(Unit) {
                    detectTapGestures(onPress = { onMic(true); tryAwaitRelease(); onMic(false) })
                },
            contentAlignment = Alignment.Center
        ) { Text("MIC", color = c, fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
        Spacer(Modifier.height(3.dp))
        Text("HOLD TO TALK", color = Hud.Text.copy(alpha = 0.7f), fontSize = 8.sp, fontFamily = FontFamily.Monospace)
    }
}

/** Faint blueprint grid behind everything. */
fun Modifier.hudGrid(): Modifier = drawBehind {
    val step = 32.dp.toPx()
    var x = 0f
    while (x < size.width) { drawLine(Hud.Cyan.copy(alpha = 0.05f), Offset(x, 0f), Offset(x, size.height)); x += step }
    var y = 0f
    while (y < size.height) { drawLine(Hud.Cyan.copy(alpha = 0.05f), Offset(0f, y), Offset(size.width, y)); y += step }
}

@Composable
fun rememberBatteryPercent(): Int {
    val ctx = LocalContext.current
    var pct by remember { mutableIntStateOf(100) }
    DisposableEffect(ctx) {
        val r = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { pct = readPct(i) }
        }
        val sticky = ctx.registerReceiver(r, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        sticky?.let { pct = readPct(it) }
        onDispose { ctx.unregisterReceiver(r) }
    }
    return pct
}

private fun readPct(i: Intent): Int {
    val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
    val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    return (level * 100f / scale).toInt()
}

@Composable
fun StatusRow(time: String, date: String, battery: Int) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(time, color = Hud.White, fontSize = 34.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            Text(date, color = Hud.Text.copy(alpha = 0.7f), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
        Text(
            "PWR $battery%",
            color = if (battery <= 15) Hud.Red else Hud.Cyan,
            fontSize = 12.sp, fontFamily = FontFamily.Monospace
        )
    }
}

/** Red urgent banner (e.g. "BED TIME IN 15 MIN") with LATER / GOT IT. */
@Composable
fun AlertCard(alert: AlertUi, onLater: () -> Unit, onGotIt: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp)
            .border(1.dp, Hud.Red.copy(alpha = 0.6f)).background(Hud.Panel)
    ) {
        Text(
            alert.title, color = Hud.White, fontSize = 15.sp, fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().background(Hud.Red).padding(horizontal = 12.dp, vertical = 6.dp)
        )
        Text(alert.body, color = Hud.Text, fontSize = 11.sp, fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(12.dp))
        Row(Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 10.dp), horizontalArrangement = Arrangement.End) {
            Text("LATER", color = Hud.Cyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace,
                modifier = Modifier.clickable { onLater() }.border(1.dp, Hud.Cyan).padding(horizontal = 14.dp, vertical = 6.dp))
            Spacer(Modifier.width(10.dp))
            Text("GOT IT", color = Hud.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace,
                modifier = Modifier.clickable { onGotIt() }.background(Hud.Red).padding(horizontal = 14.dp, vertical = 6.dp))
        }
    }
}

private val MENU = listOf("HEALTH", "WEATHER", "ASTRO", "TASKS", "AGENTS", "NOTES", "CTRL")

@Composable
fun HomeScreen(vm: HomeViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val battery = rememberBatteryPercent()

    BackHandler(enabled = true) { /* a launcher must not "go back" out of home */ }

    Column(
        Modifier.fillMaxSize().background(Hud.Bg).hudGrid()
            .statusBarsPadding().navigationBarsPadding()
    ) {
        StatusRow(ui.time, ui.date, battery)

        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            RadialMenu(MENU, ui.selectedMenu, vm::selectMenu, Modifier.fillMaxWidth(0.98f))
            ReactorOrb(ui.assistant, Modifier.fillMaxWidth(0.5f))
        }

        ui.alert?.let { AlertCard(it, onLater = vm::dismissAlert, onGotIt = vm::dismissAlert) }
        Spacer(Modifier.height(6.dp))

        ArcDock(
            left = listOf(
                DockItem("PHONE") { startSafe(ctx, Intent(Intent.ACTION_DIAL)) },
                DockItem("MSG") { startSafe(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("sms:"))) }
            ),
            right = listOf(
                DockItem("APPS") { /* TODO step 3: open app drawer */ },
                DockItem("CAMERA") { startSafe(ctx, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }
            ),
            micActive = ui.assistant == AssistantState.Listening,
            onMic = vm::onMic
        )
    }
}

private fun startSafe(ctx: Context, i: Intent) {
    try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { HudTheme { HomeScreen() } }
    }
}
