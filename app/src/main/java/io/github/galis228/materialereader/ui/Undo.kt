package io.github.galis228.materialereader.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Something just removed that can still be brought back for a few seconds. */
class UndoItem(val text: String, val undo: suspend () -> Unit, val at: Long = System.currentTimeMillis())

/** «Удалено — Отменить»: one bar for the whole app, above every screen. */
object Undo {
    val current = MutableStateFlow<UndoItem?>(null)
    fun show(text: String, undo: suspend () -> Unit) { current.value = UndoItem(text, undo) }
}

@Composable
fun UndoHost(bottom: androidx.compose.ui.unit.Dp = 88.dp) {
    val item by Undo.current.collectAsState()
    var shown by remember { mutableStateOf<UndoItem?>(null) }
    item?.let { shown = it }
    LaunchedEffect(item) {
        val it = item ?: return@LaunchedEffect
        kotlinx.coroutines.delay(6_000)
        if (Undo.current.value === it) Undo.current.value = null
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(item != null, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.navigationBarsPadding().padding(bottom = bottom, start = 16.dp, end = 16.dp)) {
            val s = shown ?: return@AnimatedVisibility
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 6.dp, modifier = Modifier.widthIn(max = 520.dp)) {
                Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.text, Modifier.weight(1f, fill = false).padding(vertical = 14.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = {
                        Undo.current.value = null
                        scope.launch { s.undo() }
                    }) { Text("Отменить", color = MaterialTheme.colorScheme.inversePrimary) }
                }
            }
        }
    }
}

/** Removes books at once and offers to bring them back. */
suspend fun removeBooksWithUndo(library: io.github.galis228.materialereader.data.Library, ids: Collection<String>) {
    val gone = library.remove(ids)
    if (gone.isEmpty()) return
    Undo.show(if (gone.size == 1) "«${gone[0].title}» удалена" else "Удалено книг: ${gone.size}") { library.restore(gone) }
}

/** Removes a shelf (the books stay) and offers to bring it back with its books. */
suspend fun deleteShelfWithUndo(library: io.github.galis228.materialereader.data.Library, name: String) {
    val index = library.shelfList.value.indexOf(name)
    val ids = library.books.value.filter { name in it.shelves }.map { it.id }
    library.deleteShelf(name)
    Undo.show("Полка «$name» удалена") { library.restoreShelf(name, index, ids) }
}

/** Removes quotes of one book and offers to put them back. */
suspend fun removeHighlightsWithUndo(library: io.github.galis228.materialereader.data.Library, bookId: String, list: List<io.github.galis228.materialereader.data.Highlight>) {
    if (list.isEmpty()) return
    list.forEach { library.removeHighlight(bookId, it.createdAt) }
    Undo.show(if (list.size == 1) "Выделение убрано" else "Убрано выделений: ${list.size}") { list.forEach { library.putHighlight(bookId, it) } }
}
