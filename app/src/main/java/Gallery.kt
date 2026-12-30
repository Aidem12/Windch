package io.github.aidem12.caratulas

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The watch's screen: its corners are round, and what falls outside them is not seen. */
val WatchShape = GenericShape { size, _ -> addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(size.width * .236f))) }

/** A face inside a watch's black edge. */
@Composable
fun WatchPicture(picture: ImageBitmap?, modifier: Modifier = Modifier, edge: Float = 6f, over: @Composable () -> Unit = {}) {
    Box(modifier.aspectRatio(FACE_W / FACE_H.toFloat()).clip(WatchShape).background(Color.Black).border(1.dp, Color(0xFF44464C), WatchShape).padding(edge.dp)) {
        if (picture != null) Image(picture, null, Modifier.fillMaxSize().clip(WatchShape), filterQuality = FilterQuality.Medium)
        over()
    }
}

@Composable
fun GalleryScreen(state: LazyGridState, onShelf: () -> Unit, onOpen: (String) -> Unit, onNew: (Face) -> Unit) {
    val bars = WindowInsets.systemBars.asPaddingValues()
    var restoring by remember { mutableStateOf(false) }
    val gone by remember { derivedStateOf { Studio.gone() } }
    LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(), state,
        PaddingValues(16.dp, bars.calculateTopPadding() + 12.dp, 16.dp, bars.calculateBottomPadding() + 96.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp).enter(0), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Carátulas", "Faces"), fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Pill(tr("Nueva", "New"), Icons.Add) { onNew(Face(Studio.newId(), tr("Mi carátula", "My face"))) }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            val context = LocalContext.current
            Row(Modifier.fillMaxWidth().enter(1), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(tr("En el reloj", "On the watch"), Icons.Watch, Modifier.weight(1f), onClick = onShelf)
                // Named in the other language, for whoever doesn't read this one.
                Pill(tr("English", "Español"), null) { Language.switch(context) }
            }
        }
        itemsIndexed(Studio.faces, key = { _, f -> f.id }) { i, face ->
            Column(Modifier.animateItem().enter(i + 1, pop = true).pressable { onOpen(face.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                WatchPicture(Studio.pictures[face.id], Modifier.fillMaxWidth())
                Text(face.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
            }
        }
        if (gone.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Pill(tr("Recuperar carátulas borradas (${gone.size})", "Restore deleted faces (${gone.size})"), Icons.Undo, Modifier.fillMaxWidth()) { restoring = true } }
    }
    if (restoring && gone.isNotEmpty()) RestoreQuestion(gone, onDismiss = { restoring = false }) { Studio.restore(it); if (gone.isEmpty()) restoring = false }
}
