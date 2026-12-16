package com.notlovedbygod.scriptable.ui.docs

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notlovedbygod.scriptable.ui.theme.blackTopBarColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocsScreen(onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val sections = remember(query) {
        val q = query.trim()
        if (q.isEmpty()) {
            API_DOCS
        } else {
            API_DOCS.mapNotNull { section ->
                val entries = section.entries.filter {
                    it.signature.contains(q, ignoreCase = true) || it.description.contains(q, ignoreCase = true)
                }
                when {
                    section.title.contains(q, ignoreCase = true) -> section
                    entries.isNotEmpty() -> section.copy(entries = entries)
                    else -> null
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = blackTopBarColors(),
                title = { Text("Справка по API") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Поиск: http, widget, keychain…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            sections.forEach { section ->
                item(key = "header-${section.title}") {
                    Column {
                        Text(section.title, style = MaterialTheme.typography.headlineSmall)
                        Text(section.intro, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                items(section.entries, key = { "${section.title}-${it.signature}" }) { entry -> EntryCard(entry) }
            }
        }
    }
}

@Composable
private fun EntryCard(entry: ApiEntry) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(entry.signature, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleSmall)
            Text(entry.description, style = MaterialTheme.typography.bodyMedium)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            ) {
                SelectionContainer {
                    Text(
                        entry.example,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        softWrap = false,
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(8.dp),
                    )
                }
            }
        }
    }
}
