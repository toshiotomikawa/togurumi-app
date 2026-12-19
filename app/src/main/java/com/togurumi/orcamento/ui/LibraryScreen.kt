package com.togurumi.orcamento.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.togurumi.orcamento.TogurumiApplication
import com.togurumi.orcamento.library.CATEGORIES
import com.togurumi.orcamento.library.Recipe
import com.togurumi.orcamento.library.RecipeDao
import com.togurumi.orcamento.library.PhotoUnavailable
import com.togurumi.orcamento.library.RecipeStore
import com.togurumi.orcamento.library.categoriesOf
import com.togurumi.orcamento.library.filterRecipes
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

@Composable
private fun rememberStore(): RecipeStore {
    val app = LocalContext.current.applicationContext as TogurumiApplication
    return remember { app.store }
}

/** The library: a list, one recipe open, or the form. Which one is shown, and the list's search, filters and scroll, survive opening a recipe and rotation. */
@Composable
fun LibraryScreen() {
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val filters = rememberSaveable(saver = ListFilters.saver) { ListFilters() }
    val scroll = rememberLazyListState()
    // The row she opened and its place in the list, to give focus back to when she returns.
    var returnTo by rememberSaveable { mutableStateOf<Long?>(null) }
    var returnIndex by rememberSaveable { mutableIntStateOf(0) }
    // A recipe just deleted, which the list may still show for a moment before the database catches up.
    var deleted by rememberSaveable { mutableStateOf<Long?>(null) }
    // Read here, so the list is already there to restore its scroll when a recipe is closed.
    val dao = rememberRecipeDao()
    val all by remember { dao.all() }.collectAsState(initial = null)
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
        open != null -> RecipeDetail(
            open,
            onBack = { openId = null },
            onEdit = { editingId = open },
            onDeleted = { deleted = open; openId = null },
        )
        else -> RecipeList(
            all, filters, scroll, returnTo, returnIndex, deleted,
            onReturned = { returnTo = null; deleted = null },
            onOpen = { id, index -> returnTo = id; returnIndex = index; openId = id },
            onAdd = { editingId = NEW },
        )
    }
}

/** What the list is narrowed to. Kept above the list so it is still there after a recipe is opened and closed. */
private class ListFilters(query: String = "", category: String? = null, favoritesOnly: Boolean = false) {
    var query by mutableStateOf(query)
    var category by mutableStateOf(category)
    var favoritesOnly by mutableStateOf(favoritesOnly)

    companion object {
        val saver: Saver<ListFilters, Any> = listSaver(
            save = { listOf(it.query, it.category, it.favoritesOnly) },
            restore = { ListFilters(it[0] as String, it[1] as String?, it[2] as Boolean) },
        )
    }
}

@Composable
private fun RecipeList(
    all: List<Recipe>?,
    filters: ListFilters,
    scroll: LazyListState,
    returnTo: Long?,
    returnIndex: Int,
    deleted: Long?,
    onReturned: () -> Unit,
    onOpen: (id: Long, index: Int) -> Unit,
    onAdd: () -> Unit,
) {
    val dao = rememberRecipeDao()
    val scope = rememberCoroutineScope()
    val categories = categoriesOf(all.orEmpty())
    // A category whose last recipe was deleted or renamed is no longer offered, so it no longer filters.
    LaunchedEffect(all) { if (all != null && filters.category !in categories) filters.category = null }
    val recipes = all?.let { filterRecipes(it, filters.query, filters.category, filters.favoritesOnly) }
    // Focus goes back to the row she opened or, if it was deleted, to the row now in its place.
    val focusId = recipes?.filter { it.id != deleted }?.takeIf { returnTo != null && it.isNotEmpty() }?.let { list ->
        list.firstOrNull { it.id == returnTo }?.id ?: list[returnIndex.coerceIn(0, list.lastIndex)].id
    }
    // A row far from the one on screen is not composed yet, so the list is brought to it first.
    LaunchedEffect(focusId) {
        val index = recipes?.indexOfFirst { it.id == focusId } ?: -1
        if (index >= 0 && scroll.layoutInfo.visibleItemsInfo.none { it.index == index }) scroll.scrollToItem(index)
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = filters.query,
                    onValueChange = { filters.query = it },
                    label = { Text("Buscar por nome ou designer") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilterChip(
                        selected = filters.favoritesOnly,
                        onClick = { filters.favoritesOnly = !filters.favoritesOnly },
                        label = { Text("Favoritas") },
                    )
                    categories.forEach { c ->
                        FilterChip(
                            selected = filters.category == c,
                            onClick = { filters.category = if (filters.category == c) null else c },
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
                // The end of the list leaves room for the add button, so the last row's heart can be reached.
                else -> LazyColumn(Modifier.fillMaxSize(), state = scroll, contentPadding = PaddingValues(bottom = FAB_CLEARANCE)) {
                    itemsIndexed(recipes, key = { _, it -> it.id }) { index, recipe ->
                        val focus = remember { FocusRequester() }
                        val target = recipe.id == focusId
                        LaunchedEffect(target) {
                            if (target) {
                                focus.requestFocus()
                                onReturned()
                            }
                        }
                        ListItem(
                            headlineContent = { Text(recipe.name) },
                            supportingContent = recipe.category.takeIf { it.isNotBlank() }?.let { { Text(it) } },
                            leadingContent = { RecipePhoto(recipe.photo, Modifier.size(56.dp), 56.dp) },
                            trailingContent = {
                                FavoriteAction(recipe.favorite) { scope.launch { dao.setFavorite(recipe.id, !recipe.favorite) } }
                            },
                            modifier = Modifier.focusRequester(focus).clickable { onOpen(recipe.id, index) }.padding(horizontal = 12.dp),
                        )
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(24.dp)) {
            Tooltip("Nova receita") {
                FloatingActionButton(onClick = onAdd) { Icon(Icons.Filled.Add, contentDescription = "Nova receita") }
            }
        }
    }
}

/** The add button (56) with its margin (24) and a gap (24) above it. */
private val FAB_CLEARANCE = 104.dp

@Composable
private fun RecipeDetail(id: Long, onBack: () -> Unit, onEdit: () -> Unit, onDeleted: () -> Unit) {
    val dao = rememberRecipeDao()
    val store = rememberStore()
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
            IconAction(Icons.Filled.Delete, "Apagar receita", onClick = { confirmDelete = true })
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
                // Alvo de toque de 48 dp e papel de botão, como os outros controles da tela.
                modifier = Modifier
                    .clickable(role = Role.Button) { runCatching { uriHandler.openUri(r.link) } }
                    .heightIn(min = 48.dp)
                    .wrapContentHeight(),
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
            it.parts.forEach { part -> Part(part, reading = true) }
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
                        store.delete(r)
                        onDeleted()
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
            it.id, it.uid, it.name, it.designer, it.link, it.category, it.favorite, it.materials,
            it.finalSize, it.abbreviations, it.pattern, it.assembly, it.notes, it.photo,
        )
    },
    restore = {
        Recipe(
            id = it[0] as Long, uid = it[1] as String, name = it[2] as String, designer = it[3] as String,
            link = it[4] as String, category = it[5] as String, favorite = it[6] as Boolean, materials = it[7] as String,
            finalSize = it[8] as String, abbreviations = it[9] as String, pattern = it[10] as String,
            assembly = it[11] as String, notes = it[12] as String, photo = it[13] as String?,
        )
    },
)

@Composable
private fun RecipeForm(id: Long, onSaved: (Long) -> Unit, onCancel: () -> Unit) {
    val dao = rememberRecipeDao()
    val store = rememberStore()
    val loaded by produceState<Recipe?>(null, id) { value = if (id == NEW) Recipe() else dao.byId(id).first() }
    loaded?.let { RecipeFields(it, store, onSaved, onCancel) }
}

@Composable
private fun RecipeFields(original: Recipe, store: RecipeStore, onSaved: (Long) -> Unit, onCancel: () -> Unit) {
    val scope = rememberCoroutineScope()
    var draft by rememberSaveable(stateSaver = recipeSaver) { mutableStateOf(original) }
    // Set in the same tap or callback that starts the work, so nothing can slip in before the screen redraws:
    // no second save, and no save or second pick while a picked photo is still being copied.
    var saving by remember { mutableStateOf(false) }
    var copying by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && !saving && !copying) {
            copying = true
            scope.launch {
                val added = store.addPhoto(uri)
                if (added == null) {
                    problem = "Não deu para abrir essa imagem. A foto anterior foi mantida."
                } else {
                    draft = draft.copy(photo = added)
                    problem = null
                }
                copying = false
            }
        }
    }
    // Files are never deleted here; a photo nobody saved is cleared at a later start-up.
    val cancel: () -> Unit = { if (!saving) onCancel() }
    val save: () -> Unit = save@{
        if (saving || copying || draft.name.isBlank()) return@save
        saving = true
        val snapshot = draft
        scope.launch {
            try {
                onSaved(store.save(snapshot))
            } catch (e: PhotoUnavailable) {
                draft = draft.copy(photo = store.savedPhoto(snapshot))
                problem = "A foto escolhida não está mais no aparelho. Escolha de novo, ou salve com a foto anterior."
                saving = false
            } catch (e: Exception) {
                problem = "Não foi possível salvar. Os dados continuam aqui; tente de novo."
                saving = false
            }
        }
    }
    BackHandler(onBack = cancel)

    // Salvar stays in reach while the long form scrolls under it.
    Column(Modifier.fillMaxWidth().imePadding()) {
        Row(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Icons.AutoMirrored.Filled.ArrowBack, "Cancelar", enabled = !saving, onClick = cancel)
            Spacer(Modifier.weight(1f))
            Button(enabled = draft.name.isNotBlank() && !saving && !copying, onClick = save) { Text("Salvar") }
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                RecipePhoto(draft.photo, Modifier.size(96.dp), 96.dp)
                OutlinedButton(
                    enabled = !saving && !copying,
                    onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                ) {
                    Text(if (draft.photo == null) "Escolher foto" else "Trocar foto")
                }
                if (draft.photo != null) {
                    TextButton(enabled = !saving && !copying, onClick = { draft = draft.copy(photo = null) }) {
                        Text("Remover foto")
                    }
                }
            }
            val edit = !saving
            Field("Nome da peça", draft.name, edit) { draft = draft.copy(name = it) }
            Field("Designer (nome ou @)", draft.designer, edit) { draft = draft.copy(designer = it) }
            Field("Link do post original", draft.link, edit) { draft = draft.copy(link = it) }
            CategoryChoice(draft.category.trim(), original.category.trim(), edit) { draft = draft.copy(category = it) }
            Field("Materiais", draft.materials, edit, multiline = true) { draft = draft.copy(materials = it) }
            Field("Tamanho final", draft.finalSize, edit) { draft = draft.copy(finalSize = it) }
            Field("Abreviações", draft.abbreviations, edit, multiline = true) { draft = draft.copy(abbreviations = it) }
            Field("Partes e carreiras (cole a receita)", draft.pattern, edit, multiline = true) { draft = draft.copy(pattern = it) }
            Field("Montagem", draft.assembly, edit, multiline = true) { draft = draft.copy(assembly = it) }
            Field("Observações", draft.notes, edit, multiline = true) { draft = draft.copy(notes = it) }
        }
    }
}

/** One of the maker's categories, or none. A category [saved] before the list was fixed is offered too, so editing never loses it. */
@Composable
private fun CategoryChoice(selected: String, saved: String, enabled: Boolean, onChange: (String) -> Unit) {
    Column {
        Text("Categoria", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            (CATEGORIES + saved).filter { it.isNotEmpty() }.distinct().forEach { c ->
                FilterChip(
                    selected = selected == c,
                    onClick = { onChange(if (selected == c) "" else c) },
                    enabled = enabled,
                    label = { Text(c) },
                )
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String, enabled: Boolean, multiline: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        enabled = enabled,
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
internal fun IconAction(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    Tooltip(label) { IconButton(onClick = onClick, enabled = enabled) { Icon(icon, contentDescription = label) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Tooltip(label: String, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
        content = content,
    )
}

/** The piece's photo, decoded at about [target] wide, or a placeholder when there is none. */
@Composable
private fun RecipePhoto(name: String?, modifier: Modifier, target: Dp) {
    val store = rememberStore()
    val targetPx = with(androidx.compose.ui.platform.LocalDensity.current) { target.roundToPx() }
    val bitmap by produceState<ImageBitmap?>(null, name) {
        value = name?.let { withContext(Dispatchers.IO) { decodeSampled(store.photoFile(it), targetPx) } }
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

internal fun decodeSampled(file: File, targetPx: Int): ImageBitmap? {
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= targetPx && bounds.outHeight / (sample * 2) >= targetPx) sample *= 2
    val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    return upright(bitmap, file).asImageBitmap()
}

/** A câmera grava a rotação da foto no EXIF e o BitmapFactory a ignora; sem isto a foto aparece deitada. */
private fun upright(bitmap: Bitmap, file: File): Bitmap {
    val orientation = runCatching {
        file.inputStream().buffered().use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> matrix.apply { postRotate(90f); postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_TRANSVERSE -> matrix.apply { postRotate(270f); postScale(-1f, 1f) }
        else -> return bitmap
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}
