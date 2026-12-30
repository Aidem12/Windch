package io.github.aidem12.caratulas

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        setContent { AppTheme { App() } }
    }

    override fun onStart() { super.onStart(); Live.start(this); if (Gps.allowed(this)) Live.placeAllowed(this) }
}

/** Gallery, one face, its editor: each on top of the one before. */
@Composable
private fun App() {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var shelf by rememberSaveable { mutableStateOf(false) }
    val grid = rememberLazyGridState()
    val depth = if (open == null) (if (shelf) 1 else 0) else if (editing) 2 else 1
    val back = { if (editing) editing = false else if (open != null) open = null else shelf = false }
    BackHandler(depth > 0) { back() }
    AnimatedContent(depth to open, Modifier.fillMaxSize().background(Palette.Background), transitionSpec = {
        val forward = targetState.first > initialState.first
        val push = spring(dampingRatio = .95f, stiffness = 230f, visibilityThreshold = IntOffset(1, 1))
        (slideInHorizontally(push) { if (forward) it else -it / 4 } + fadeIn(tween(320, easing = FastOutSlowInEasing)) togetherWith
            slideOutHorizontally(push) { if (forward) -it / 4 else it } + fadeOut(tween(300)))
            .apply { targetContentZIndex = targetState.first.toFloat() }
    }, label = "page") { (level, id) ->
        Box(Modifier.fillMaxSize().background(Palette.Background)) {
            EnterPage {
                // The face a page shows stays the same while the page slides away, even if it was just deleted.
                val start = remember { Studio.faces.firstOrNull { it.id == id } }
                val face = Studio.faces.firstOrNull { it.id == id } ?: start
                when {
                    level == 1 && id == null -> ShelfScreen(onBack = back)
                    level == 0 || face == null -> {
                        BackHandler(tab > 0) { tab = 0 }
                        AnimatedContent(tab, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(140)) }, label = "tab") {
                            when (it) {
                                0 -> GalleryScreen(grid, onShelf = { shelf = true }, onOpen = { open = it }, onNew = { f -> Studio.put(f); open = f.id; editing = true })
                                1 -> HealthScreen()
                                2 -> WatchScreen()
                                else -> NoticeScreen()
                            }
                        }
                        Tabs(tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
                    }
                    level == 1 -> FaceScreen(face, onBack = back, onShelf = { open = null; shelf = true }, onEdit = { editing = true }, onOpen = { open = it })
                    else -> EditorScreen(face, onBack = back)
                }
            }
        }
    }
    if (Lost.ringing) Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) { LostCard(Modifier) }
}

/** The parts of the app. What scrolls behind fades out under it. */
@Composable
private fun Tabs(selected: Int, modifier: Modifier, onSelect: (Int) -> Unit) {
    Row(modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Color.Transparent, .3f to Palette.Background.copy(alpha = .94f), 1f to Palette.Background)).navigationBarsPadding().padding(top = 22.dp, bottom = 8.dp)) {
        (listOf(tr("Carátulas", "Faces") to Icons.Watch, tr("Salud", "Health") to Icons.Heart, tr("Reloj", "Watch") to Icons.Clock) + if (BuildConfig.NOTICES) listOf(tr("Avisos", "Notices") to Icons.Bell) else emptyList()).forEachIndexed { i, (name, icon) ->
            val color = if (i == selected) Palette.Accent else Palette.Sub
            Column(Modifier.weight(1f).pressable(scale = .9f) { onSelect(i) }.padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icon, null, tint = color, modifier = Modifier.size(25.dp))
                Text(name, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}
