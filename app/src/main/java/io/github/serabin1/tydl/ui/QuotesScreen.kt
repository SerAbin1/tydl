package io.github.serabin1.tydl.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.serabin1.tydl.data.QuoteStore

@Composable
fun QuotesScreen(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val store = remember { QuoteStore(context) }
    var quotes by remember { mutableStateOf(store.load()) }
    var input by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Quotes", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            OutlinedTextField(value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f), label = { Text("New quote") })
            Button(onClick = { if (input.isNotBlank()) { store.add(input.trim()); quotes = store.load(); input = "" } }) { Text("Add") }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn {
            items(quotes) { q ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(q, modifier = Modifier.weight(1f))
                    TextButton(onClick = { store.remove(q); quotes = store.load() }) { Text("Remove") }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onBack) { Text("Back") }
    }
}