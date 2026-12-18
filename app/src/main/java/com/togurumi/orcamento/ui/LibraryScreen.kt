package com.togurumi.orcamento.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.togurumi.orcamento.TogurumiApplication
import com.togurumi.orcamento.library.Photos
import com.togurumi.orcamento.library.Recipe
import com.togurumi.orcamento.library.RecipeDao
import com.togurumi.orcamento.library.categoriesOf
import com.togurumi.orcamento.library.filterRecipes
import com.togurumi.orcamento.library.save
import com.togurumi.orcamento.pattern.PatternParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The id that stands for a recipe not saved yet. */
private const val NEW = 0L

@Composable
private fun rememberRecipeDao(): RecipeDao {
    val app = LocalContext.current.applicationContext as TogurumiApplication
    return remember { app.database.recipes() }
}

/** The library: a list, one recipe open, or the form. Which one is shown survives rotation. */
@Composable
fun LibraryScreen() {
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    BackHandler(enabled = openId != null || editingId != null) {
        if (editingId != null) editingId = null else openId = null
    }
    val editing = editingId
    val open = openId
    when {
        editing != null -> RecipeForm(
            id = editing,
            onSaved = { saved -> editingId = null; openId = saved },
            onCancel = { editingId = null },
        )
        open != null -> RecipeDetail(open, onBack = { openId = null }, onEdit = { editingId = open })
        else -> RecipeList(onOpen = { openId = it }, onAdd = { editingId = NEW })
    }
}

@Composable
private fun RecipeList(onOpen: (Long) -> Unit, onAdd: () -> Unit) {
    val dao = rememberRecipeDao()
    val scope = rememberCoroutineScope()
    val all by remember { dao.all() }.collectAsState(initial = null)
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    val recipes = all?.let { filterRecipes(it, query, category, favoritesOnly) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Buscar por nome ou designer") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilterChip(selected = favoritesOnly, onClick = { favoritesOnly = !favoritesOnly }, label = { Text("Favoritas") })
                    categoriesOf(all.orEmpty()).forEach { c ->
                        FilterChip(
                            selected = category == c,
                            onClick = { category = if (category == c) null else c },
                            label = { Text(c) },
                        )
                    }
                }
            }
            when {
                recipes == null -> Unit
                recipes.isEmpty() -> Text(
                    if (all.isNullOrEmpty()) "Nenhuma receita ainda" else "Nada encontrado",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(recipes, key = { it.id }) { recipe ->
                        ListItem(
                            headlineContent = { Text(recipe.name) },
                            supportingContent = recipe.category.takeIf { it.isNotBlank() }?.let { { Text(it) } },
                            leadingContent = { RecipePhoto(recipe.photo, Modifier.size(56.dp), 56.dp) },
                            trailingContent = {
                                FavoriteAction(recipe.favorite) { scope.launch { dao.setFavorite(recipe.id, !recipe.favorite) } }
                            },
                            modifier = Modifier.clickable { onOpen(recipe.id) }.padding(horizontal = 12.dp),
                        )
                    }
                }
            }
        }
        Tooltip("Nova receita", Modifier.align(Alignment.BottomEnd).padding(24.dp)) {
            FloatingActionButton(onClick = onAdd) { Icon(Icons.Filled.Add, contentDescription = "Nova receita") }
        }
    }
}

@Composable
private fun RecipeDetail(id: Long, onBack: () -> Unit, onEdit: () -> Unit) {
    val dao = rememberRecipeDao()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val recipe by remember(id) { dao.byId(id) }.collectAsState(initial = null)
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val r = recipe ?: return
    val pattern = remember(r.pattern) { if (r.pattern.isBlank()) null else PatternParser.parse(r.pattern) }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconAction(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", onBack)
            Spacer(Modifier.weight(1f))
            IconAction(Icons.Filled.Edit, "Editar receita", onEdit)
            IconAction(Icons.Filled.Delete, "Apagar receita") { confirmDelete = true }
        }
        // The reading order of the maker's standard format.
        if (r.photo != null) RecipePhoto(r.photo, Modifier.fillMaxWidth().height(240.dp), 480.dp)
        Text(r.name, style = MaterialTheme.typography.headlineSmall)
        if (r.designer.isNotBlank()) Text("Designer: ${r.designer}")
        if (r.link.isNotBlank()) {
            Text(
                "Post original",
                color = MaterialTheme.colorScheme.primary,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier.clickable { runCatching { uriHandler.openUri(r.link) } },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(r.category.ifBlank { "Sem categoria" }, Modifier.weight(1f))
            FavoriteAction(r.favorite) { scope.launch { dao.setFavorite(r.id, !r.favorite) } }
        }
        Section("Materiais", r.materials)
        Section("Tamanho final", r.finalSize)
        Section("Abreviações", r.abbreviations)
        pattern?.let {
            Text("Partes e carreiras", style = MaterialTheme.typography.titleMedium)
            Summary(it)
            it.parts.forEach { part -> Part(part) }
        }
        Section("Montagem", r.assembly)
        Section("Observações", r.notes)
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Apagar receita?") },
            text = { Text("\"${r.name}\" sai da biblioteca, com a foto.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        dao.delete(r)
                        Photos.delete(context, r.photo)
                        onBack()
                    }
                }) { Text("Apagar") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun Section(title: String, body: String) {
    if (body.isBlank()) return
    Text(title, style = MaterialTheme.typography.titleMedium)
    Text(body)
}

/** Keeps the form across rotation. */
private val recipeSaver: Saver<Recipe, Any> = listSaver<Recipe, Any?>(
    save = {
        listOf(
            it.id, it.name, it.designer, it.link, it.category, it.favorite, it.materials,
            it.finalSize, it.abbreviations, it.pattern, it.assembly, it.notes, it.photo,
        )
    },
    restore = {
        Recipe(
            id = it[0] as Long, name = it[1] as String, designer = it[2] as String, link = it[3] as String,
            category = it[4] as String, favorite = it[5] as Boolean, materials = it[6] as String,
            finalSize = it[7] as String, abbreviations = it[8] as String, pattern = it[9] as String,
            assembly = it[10] as String, notes = it[11] as String, photo = it[12] as String?,
        )
    },
)

@Composable
private fun RecipeForm(id: Long, onSaved: (Long) -> Unit, onCancel: () -> Unit) {
    val dao = rememberRecipeDao()
    val loaded by produceState<Recipe?>(null, id) { value = if (id == NEW) Recipe() else dao.byId(id).first() }
    loaded?.let { RecipeFields(it, dao, onSaved, onCancel) }
}

@Composable
private fun RecipeFields(original: Recipe, dao: RecipeDao, onSaved: (Long) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by rememberSaveable(stateSaver = recipeSaver) { mutableStateOf(original) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val copied = Photos.copy(context, uri) ?: return@launch
                // A photo picked earlier in this form and replaced now is not kept.
                if (draft.photo != original.photo) Photos.delete(context, draft.photo)
                draft = draft.copy(photo = copied)
            }
        }
    }
    val cancel = {
        if (draft.photo != original.photo) Photos.delete(context, draft.photo)
        onCancel()
    }
    BackHandler(onBack = cancel)

    // Salvar stays in reach while the long form scrolls under it.
    Column(Modifier.fillMaxWidth().imePadding()) {
        Row(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Icons.AutoMirrored.Filled.ArrowBack, "Cancelar", cancel)
            Spacer(Modifier.weight(1f))
            Button(
                enabled = draft.name.isNotBlank(),
                onClick = {
                    scope.launch {
                        val saved = dao.save(draft)
                        if (original.photo != draft.photo) Photos.delete(context, original.photo)
                        onSaved(saved)
                    }
                },
            ) { Text("Salvar") }
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                RecipePhoto(draft.photo, Modifier.size(96.dp), 96.dp)
                OutlinedButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Text(if (draft.photo == null) "Escolher foto" else "Trocar foto")
                }
                if (draft.photo != null) {
                    TextButton(onClick = {
                        if (draft.photo != original.photo) Photos.delete(context, draft.photo)
                        draft = draft.copy(photo = null)
                    }) { Text("Remover foto") }
                }
            }
            Field("Nome da peça", draft.name) { draft = draft.copy(name = it) }
            Field("Designer (nome ou @)", draft.designer) { draft = draft.copy(designer = it) }
            Field("Link do post original", draft.link) { draft = draft.copy(link = it) }
            Field("Categoria", draft.category) { draft = draft.copy(category = it) }
            Field("Materiais", draft.materials, multiline = true) { draft = draft.copy(materials = it) }
            Field("Tamanho final", draft.finalSize) { draft = draft.copy(finalSize = it) }
            Field("Abreviações", draft.abbreviations, multiline = true) { draft = draft.copy(abbreviations = it) }
            Field("Partes e carreiras (cole a receita)", draft.pattern, multiline = true) { draft = draft.copy(pattern = it) }
            Field("Montagem", draft.assembly, multiline = true) { draft = draft.copy(assembly = it) }
            Field("Observações", draft.notes, multiline = true) { draft = draft.copy(notes = it) }
        }
    }
}

@Composable
private fun Field(label: String, value: String, multiline: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = !multiline,
        minLines = if (multiline) 3 else 1,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun FavoriteAction(favorite: Boolean, onToggle: () -> Unit) {
    IconAction(
        if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
        if (favorite) "Tirar das favoritas" else "Marcar como favorita",
        onToggle,
    )
}

/** An icon button with its name for screen readers and as a tooltip. */
@Composable
internal fun IconAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Tooltip(label) { IconButton(onClick = onClick) { Icon(icon, contentDescription = label) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Tooltip(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
        modifier = modifier,
        content = content,
    )
}

/** The piece's photo, decoded at about [target] wide, or a placeholder when there is none. */
@Composable
private fun RecipePhoto(name: String?, modifier: Modifier, target: Dp) {
    val context = LocalContext.current
    val targetPx = with(androidx.compose.ui.platform.LocalDensity.current) { target.roundToPx() }
    val bitmap by produceState<ImageBitmap?>(null, name) {
        value = name?.let { withContext(Dispatchers.IO) { decodeSampled(Photos.file(context, it), targetPx) } }
    }
    val shape = RoundedCornerShape(12.dp)
    val image = bitmap
    if (image != null) {
        Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier.clip(shape))
    } else {
        Box(modifier, contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Face, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun decodeSampled(file: File, targetPx: Int): ImageBitmap? {
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= targetPx && bounds.outHeight / (sample * 2) >= targetPx) sample *= 2
    return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}
