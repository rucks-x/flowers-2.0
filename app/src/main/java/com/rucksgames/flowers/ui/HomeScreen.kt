package com.rucksgames.flowers.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.border
import com.rucksgames.flowers.R
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rucksgames.flowers.core.TimeFormat
import com.rucksgames.flowers.core.model.AspectRatio
import com.rucksgames.flowers.core.model.MediaType
import com.rucksgames.flowers.renderer.ThumbnailCache
import com.rucksgames.flowers.storage.ProjectRepository
import com.rucksgames.flowers.storage.ProjectSummary
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    recoverProjectId: String?,
    onDismissRecover: () -> Unit,
    onOpenProject: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val repo = remember { ProjectRepository.get(context) }
    val projectsFlow = remember(repo) { repo.observeSummaries() }
    val projects by projectsFlow.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<ProjectSummary?>(null) }
    var deleting by remember { mutableStateOf<ProjectSummary?>(null) }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                TitleBanner(onOpenSettings)
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                NewProjectCard { creating = true }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 8.dp)) {
                    Image(painterResource(R.drawable.divider), null, Modifier.fillMaxWidth(0.7f).height(18.dp), contentScale = ContentScale.Fit)
                    Text(
                        if (projects.isEmpty()) "Nenhum projeto ainda" else "Projetos recentes",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            items(projects, key = { it.id }) { p ->
                ProjectCard(
                    p,
                    onOpen = { onOpenProject(p.id) },
                    onRename = { renaming = p },
                    onDuplicate = { scope.launch { repo.duplicate(p.id) } },
                    onDelete = { deleting = p },
                )
            }
        }
    }

    if (creating) {
        NewProjectDialog(
            defaultName = "Projeto ${projects.size + 1}",
            onDismiss = { creating = false },
            onCreate = { name, aspect ->
                creating = false
                scope.launch { onOpenProject(repo.create(name, aspect).id) }
            },
        )
    }
    renaming?.let { p ->
        var name by remember(p.id) { mutableStateOf(p.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Renomear") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { scope.launch { repo.rename(p.id, name) }; renaming = null }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancelar") } },
        )
    }
    deleting?.let { p ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Excluir \"${p.name}\"?") },
            text = { Text("O projeto será removido. Os arquivos de mídia originais não são apagados.") },
            confirmButton = {
                TextButton(onClick = { scope.launch { repo.delete(p.id) }; deleting = null }) { Text("Excluir") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } },
        )
    }
    if (recoverProjectId != null) {
        val name = projects.firstOrNull { it.id == recoverProjectId }?.name
        if (name != null) {
            AlertDialog(
                onDismissRequest = onDismissRecover,
                title = { Text("Recuperar projeto?") },
                text = { Text("O app foi encerrado enquanto \"$name\" estava aberto. As alterações foram salvas automaticamente.") },
                confirmButton = { TextButton(onClick = { onOpenProject(recoverProjectId) }) { Text("Abrir") } },
                dismissButton = { TextButton(onClick = onDismissRecover) { Text("Agora não") } },
            )
        }
    }
}

@Composable
private fun TitleBanner(onOpenSettings: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
        Image(
            painterResource(R.drawable.banner_title),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        Box(Modifier.size(width = 190.dp, height = 34.dp).background(Color(0xFF2A060B), RoundedCornerShape(4.dp)))
        Text("Flowers", style = MaterialTheme.typography.headlineLarge, color = Color(0xFFF5F2ED))
        IconButton(onClick = onOpenSettings, modifier = Modifier.align(Alignment.TopEnd)) {
            Icon(Icons.Default.Settings, "Configurações", tint = Color(0xFFF5F2ED))
        }
    }
}

@Composable
private fun NewProjectCard(onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(124.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF8B0D1A), Color(0xFF2A060B), Color(0xFF0B0B0B))))
            .border(1.dp, Color(0x55C41E2E), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painterResource(R.drawable.halftone),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(0.35f),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.logo_flowers), null, Modifier.size(64.dp))
            Spacer(Modifier.size(10.dp))
            Column {
                Text("Novo projeto", color = Color(0xFFF5F2ED), style = MaterialTheme.typography.titleLarge)
                Text("Toque para começar a editar", color = Color(0xCCF5F2ED), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun ProjectCard(
    p: ProjectSummary,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val cover by produceState<Bitmap?>(null, p.coverUri, p.coverTimeUs) {
        val uri = p.coverUri ?: return@produceState
        value = ThumbnailCache.get(context, uri, MediaType.VIDEO, p.coverTimeUs, 240)
            ?: ThumbnailCache.get(context, uri, MediaType.IMAGE, 0, 240)
    }
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f).background(Color(0xFF22222C))) {
            val b = cover
            if (b != null) {
                Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Icon(Icons.Default.Movie, null, Modifier.align(Alignment.Center).size(40.dp), tint = Color.Gray)
            }
            Text(
                TimeFormat.clock(p.durationUs),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                    .background(Color(0x99000000), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
            )
        }
        Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text(
                    "${p.aspect} • ${DateFormat.getDateInstance(DateFormat.SHORT).format(Date(p.updatedAt))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Opções") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Renomear") }, onClick = { menu = false; onRename() })
                    DropdownMenuItem(text = { Text("Duplicar") }, onClick = { menu = false; onDuplicate() })
                    DropdownMenuItem(text = { Text("Excluir") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun NewProjectDialog(defaultName: String, onDismiss: () -> Unit, onCreate: (String, AspectRatio) -> Unit) {
    var name by remember { mutableStateOf(defaultName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Novo projeto") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("Nome") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                Text("A proporção (9:16, 16:9, 1:1...) é escolhida dentro do editor.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name.ifBlank { defaultName }, AspectRatio.R9_16) }) { Text("Criar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
