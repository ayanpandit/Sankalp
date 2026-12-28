package app.sankalp.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sankalp.R
import app.sankalp.data.Note

@Composable
fun Notes(notes: List<Note>, name: String, profile: () -> Unit, edit: (String?) -> Unit, delete: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var removing by remember { mutableStateOf<Note?>(null) }
    val matches = remember(notes, query) {
        notes.filter { it.title.contains(query, true) || it.body.contains(query, true) }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Row(Modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Notes", Modifier.weight(1f), style = title)
            Button({ query = ""; edit(null) }, contentPadding = PaddingValues(horizontal = 14.dp)) {
                Symbol(Mark.Plus, size = 18.dp)
                Spacer(Modifier.width(4.dp))
                Text("New note", style = small)
            }
            Spacer(Modifier.width(10.dp))
            ProfileButton(name, profile)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(bottom = 22.dp)) {
            if (query.isEmpty()) item {
                IllustratedCard(R.drawable.meadow, Peach) {
                    Text(when (notes.size) {
                        0 -> "Dear brain,"
                        1 -> "1 idea"
                        else -> "${notes.size} ideas"
                    }, style = heading)
                    Text(if (notes.isEmpty()) "I’ll remember it. You can relax." else "Fewer tabs in your head.", style = small)
                }
            }
            if (notes.isNotEmpty() || query.isNotEmpty()) item {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("Find a note") }, shape = Corners, leadingIcon = { Symbol(Mark.Search) })
            }
            if (notes.isEmpty()) item {
                Text("Jot down a thought, a list or that million-dollar idea before it escapes.", style = body, color = Soft)
            } else if (matches.isEmpty()) item { Text("No matching notes.", color = Soft) }
            itemsIndexed(matches, key = { _, note -> note.id }) { index, note ->
                Surface({ edit(note.id) }, Modifier.animateItem(), shape = Corners, border = Outline,
                    color = listOf(Peach, Mint, Lilac)[index % 3]) {
                    Row(Modifier.fillMaxWidth().padding(12.dp)) {
                        Column(Modifier.weight(1f).padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (note.title.isNotBlank()) Text(note.title, style = heading, maxLines = 2,
                                overflow = TextOverflow.Ellipsis)
                            if (note.body.isNotBlank()) Text(note.body, style = body, maxLines = 6,
                                overflow = TextOverflow.Ellipsis)
                        }
                        IconButton({ removing = note }) {
                            Symbol(Mark.Delete, Orange, 20.dp, "Delete note")
                        }
                    }
                }
            }
        }
    }
    removing?.let { note ->
        Confirm("Delete this note?", note.title.ifBlank { note.body }.take(100), "Delete",
            { removing = null }) { delete(note.id); removing = null }
    }
}

@Composable
fun NoteEditor(note: Note?, close: () -> Unit, save: (Note) -> Unit, delete: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(note?.title.orEmpty()) }
    var text by rememberSaveable { mutableStateOf(note?.body.orEmpty()) }
    Page {
        Header(if (note == null) "New note" else "Edit note", close, note?.let { { delete(it.id) } })
        Field(name, "Title") { name = it.take(180) }
        Field(text, "Write a note", 8) { text = it }
        Primary("Save note", name.isNotBlank() || text.isNotBlank(), Mark.Tick) {
            save(note?.copy(title = name, body = text) ?: Note(name, text))
        }
    }
}
