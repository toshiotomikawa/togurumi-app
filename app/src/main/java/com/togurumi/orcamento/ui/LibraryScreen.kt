package com.togurumi.orcamento.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import com.togurumi.orcamento.TogurumiApplication
import com.togurumi.orcamento.library.CATEGORIES
import com.togurumi.orcamento.library.Recipe
import com.togurumi.orcamento.library.RecipeDao
import com.togurumi.orcamento.library.PhotoUnavailable
import com.togurumi.orcamento.library.RecipeStore
import com.togurumi.orcamento.library.categoriesOf
import com.togurumi.orcamento.library.filterRecipes
import com.togurumi.orcamento.pattern.PatternParser
import com.togurumi.orcamento.ui.theme.LocalMotion
import com.togurumi.orcamento.ui.theme.Palette
import com.togurumi.orcamento.ui.theme.Shape
import com.togurumi.orcamento.ui.theme.Size
import com.togurumi.orcamento.ui.theme.Space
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
    val level = when {
        editing != null -> Level.Form(editing)
        open != null -> Level.Detail(open)
        else -> Level.List
    }
    val motion = LocalMotion.current
    // Going deeper slides in from the end; going back slides in from the start.
    Swap(
        target = level,
        key = { it.key },
        label = "library",
        transition = {
            val forward = targetState.depth > initialState.depth
            val from = { width: Int -> if (forward) width / 8 else -width / 8 }
            (fadeIn(motion.standard()) + slideInHorizontally(motion.standard(), from)) togetherWith
                (fadeOut(motion.quick()) + slideOutHorizontally(motion.quick()) { -from(it) })
        },
    ) { shown, settled ->
        when (shown) {
            is Level.Form -> RecipeForm(
                id = shown.id,
                onSaved = { saved -> editingId = null; openId = saved },
                onCancel = { editingId = null },
            )
            is Level.Detail -> RecipeDetail(
                shown.id,
                onBack = { openId = null },
                onEdit = { editingId = shown.id },
                onDeleted = { deleted = shown.id; openId = null },
            )
            Level.List -> RecipeList(
                all, filters, scroll, returnTo, returnIndex, deleted,
                // Focus goes back to a row only once the list has finished sliding in.
                settled = settled,
                onReturned = { returnTo = null; deleted = null },
                onOpen = { id, index -> returnTo = id; returnIndex = index; openId = id },
                onAdd = { editingId = NEW },
            )
        }
    }
}

/** The three levels of the library, from the list down to the form. */
private sealed class Level(val depth: Int, val key: String) {
    data object List : Level(0, "list")
    data class Detail(val id: Long) : Level(1, "detail-$id")
    data class Form(val id: Long) : Level(2, "form-$id")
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
    settled: Boolean,
    onReturned: () -> Unit,
    onOpen: (id: Long, index: Int) -> Unit,
    onAdd: () -> Unit,
) {
    val dao = rememberRecipeDao()
    val scope = rememberCoroutineScope()
    val motion = LocalMotion.current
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
                Modifier.padding(top = Space.m),
                verticalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                TogurumiField(
                    label = "Buscar por nome ou designer",
                    value = filters.query,
                    onChange = { filters.query = it },
                    // decorative: the field's label says what it searches.
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.m),
                )
                // The chips run to the screen's edge, so a half-shown chip reads as "more this way".
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Space.m),
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    Chip(
                        "Favoritas",
                        selected = filters.favoritesOnly,
                        onClick = { filters.favoritesOnly = !filters.favoritesOnly },
                        // decorative: the chip's label says it.
                        leading = { Icon(Icons.Filled.Favorite, contentDescription = null, tint = Palette.brick, modifier = Modifier.size(Size.iconSmall)) },
                    )
                    categories.forEach { c ->
                        Chip(
                            c,
                            selected = filters.category == c,
                            onClick = { filters.category = if (filters.category == c) null else c },
                            leading = { Text(categoryEmoji(c)) },
                        )
                    }
                }
            }
            when {
                recipes == null -> Unit
                recipes.isEmpty() -> if (all.isNullOrEmpty()) {
                    EmptyState(BunnyWithYarn, "Coelhinho de crochê sentado ao lado de um novelo", "Nenhuma receita ainda")
                } else {
                    EmptyState(PeekingCat, "Gatinho espiando atrás de um novelo", "Nada encontrado")
                }
                // The end of the list leaves room for the add button, so the last row's heart can be reached.
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    state = scroll,
                    contentPadding = PaddingValues(top = Space.xs, bottom = Size.fabClearance),
                ) {
                    itemsIndexed(recipes, key = { _, it -> it.id }) { index, recipe ->
                        val focus = remember { FocusRequester() }
                        val target = recipe.id == focusId && settled
                        LaunchedEffect(target) {
                            if (target) {
                                focus.requestFocus()
                                onReturned()
                            }
                        }
                        ListItem(
                            headlineContent = { Text(recipe.name, fontWeight = FontWeight.SemiBold) },
                            supportingContent = recipe.category.takeIf { it.isNotBlank() }?.let {
                                { Text("${categoryEmoji(it)}\u00A0${it.trim()}", color = Palette.body) }
                            },
                            // decorative: the recipe's name is right beside it.
                            leadingContent = { RecipePhoto(recipe.photo, null, Modifier.size(Size.thumb), Size.thumb) },
                            trailingContent = {
                                FavoriteAction(recipe.favorite) { scope.launch { dao.setFavorite(recipe.id, !recipe.favorite) } }
                            },
                            colors = ListItemDefaults.colors(containerColor = Palette.none, headlineColor = Palette.choc),
                            modifier = Modifier
                                .animateItem(
                                    fadeInSpec = motion.standard(),
                                    placementSpec = motion.placement(),
                                    fadeOutSpec = motion.quick(),
                                )
                                .focusRequester(focus)
                                .clickable { onOpen(recipe.id, index) }
                                .padding(horizontal = Space.xs),
                        )
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(Space.m)) {
            Tooltip("Nova receita") {
                val press = remember { MutableInteractionSource() }
                FloatingActionButton(
                    onClick = onAdd,
                    containerColor = Palette.olive,
                    contentColor = Palette.onOlive,
                    shape = Shape.medium,
                    elevation = FloatingActionButtonDefaults.loweredElevation(),
                    interactionSource = press,
                    modifier = Modifier.pressScale(press),
                ) { Icon(Icons.Filled.Add, contentDescription = "Nova receita") }
            }
        }
    }
}

/** A filter chip on paper-white, olive when chosen, with no outline. */
@Composable
internal fun Chip(label: String, selected: Boolean, onClick: () -> Unit, enabled: Boolean = true, leading: @Composable () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label) },
        leadingIcon = leading,
        shape = Shape.pill,
        border = null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Palette.card,
            labelColor = Palette.choc2,
            selectedContainerColor = Palette.olive,
            selectedLabelColor = Palette.onOlive,
            selectedLeadingIconColor = Palette.onOlive,
            disabledContainerColor = Palette.cream2,
        ),
    )
}

@Composable
private fun RecipeDetail(id: Long, onBack: () -> Unit, onEdit: () -> Unit, onDeleted: () -> Unit) {
    val dao = rememberRecipeDao()
    val store = rememberStore()
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val toast = LocalToast.current
    val recipe by remember(id) { dao.byId(id) }.collectAsState(initial = null)
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val r = recipe ?: return
    val pattern = remember(r.pattern) { if (r.pattern.isBlank()) null else PatternParser.parse(r.pattern) }

    // Back, edit and delete stay in reach while the recipe scrolls under them.
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = Space.m, end = Space.m, top = Space.m), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", onBack)
            Spacer(Modifier.weight(1f))
            IconAction(Icons.Filled.Edit, "Editar receita", onEdit)
            IconAction(Icons.Filled.Delete, "Apagar receita", onClick = { confirmDelete = true })
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            // The reading order of the maker's standard format.
            if (r.photo != null) {
                RecipePhoto(r.photo, "Foto da peça", Modifier.fillMaxWidth().height(Size.photo), Size.photoDecode, Shape.large)
            }
            Text(r.name, style = MaterialTheme.typography.headlineSmall, color = Palette.choc)
            if (r.designer.isNotBlank()) Text("Designer: ${r.designer}", color = Palette.body)
            if (r.link.isNotBlank()) {
                Text(
                    "Post original",
                    color = Palette.olive,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = TextDecoration.Underline,
                    // Alvo de toque de 48 dp e papel de botão, como os outros controles da tela.
                    modifier = Modifier
                        .clickable(role = Role.Button) { runCatching { uriHandler.openUri(r.link) } }
                        .heightIn(min = Size.touch)
                        .wrapContentHeight(),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(categoryEmoji(r.category))
                Text(r.category.ifBlank { "Sem categoria" }, Modifier.weight(1f), color = Palette.choc2)
                FavoriteAction(r.favorite) { scope.launch { dao.setFavorite(r.id, !r.favorite) } }
            }
            StitchRow()
            Section("Materiais", r.materials)
            Section("Tamanho final", r.finalSize)
            Section("Abreviações", r.abbreviations)
            pattern?.let {
                SectionTitle("Partes e carreiras")
                Summary(it)
                it.parts.forEach { part -> Part(part, reading = true) }
            }
            Section("Montagem", r.assembly)
            Section("Observações", r.notes)
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Palette.card,
            titleContentColor = Palette.choc,
            textContentColor = Palette.body,
            shape = Shape.large,
            title = { Text("Apagar receita?") },
            text = { Text("\"${r.name}\" sai da biblioteca, com a foto.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        scope.launch {
                            store.delete(r)
                            onDeleted()
                            toast("Receita apagada 🍂")
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.error),
                ) { Text("Apagar") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun Section(title: String, body: String) {
    if (body.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        SectionTitle(title)
        Text(body, color = Palette.body)
    }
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
    val toast = LocalToast.current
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
                toast("Receita salva 🧶")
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
        Row(Modifier.padding(start = Space.m, end = Space.m, top = Space.m), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Icons.AutoMirrored.Filled.ArrowBack, "Cancelar", enabled = !saving, onClick = cancel)
            Spacer(Modifier.weight(1f))
            val press = remember { MutableInteractionSource() }
            Button(
                enabled = draft.name.isNotBlank() && !saving && !copying,
                onClick = save,
                colors = ButtonDefaults.buttonColors(containerColor = Palette.olive, contentColor = Palette.onOlive),
                interactionSource = press,
                modifier = Modifier.pressScale(press),
            ) { Text("Salvar") }
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            problem?.let {
                Paper(color = Palette.errorSoft, contentColor = Palette.error, padding = Space.s) { Text(it, fontWeight = FontWeight.SemiBold) }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                RecipePhoto(draft.photo, "Foto da peça", Modifier.size(Size.photoPick), Size.photoPick)
                FilledTonalButton(
                    enabled = !saving && !copying,
                    onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = Palette.oliveSoft, contentColor = Palette.oliveDark),
                ) {
                    Text(if (draft.photo == null) "Escolher foto" else "Trocar foto")
                }
                if (draft.photo != null) {
                    TextButton(
                        enabled = !saving && !copying,
                        onClick = { draft = draft.copy(photo = null) },
                        colors = ButtonDefaults.textButtonColors(contentColor = Palette.choc2),
                    ) {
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
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        SectionTitle("Categoria")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            (CATEGORIES + saved).filter { it.isNotEmpty() }.distinct().forEach { c ->
                Chip(
                    c,
                    selected = selected == c,
                    onClick = { onChange(if (selected == c) "" else c) },
                    enabled = enabled,
                    leading = { Text(categoryEmoji(c)) },
                )
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String, enabled: Boolean, multiline: Boolean = false, onChange: (String) -> Unit) {
    TogurumiField(label, value, onChange, Modifier.fillMaxWidth(), enabled = enabled, multiline = multiline)
}

/** The heart: brick when chosen, and it gives a little hop when tapped. */
@Composable
private fun FavoriteAction(favorite: Boolean, onToggle: () -> Unit) {
    val motion = LocalMotion.current
    val pop = remember { Animatable(1f) }
    var seen by remember { mutableStateOf(favorite) }
    LaunchedEffect(favorite) {
        if (favorite != seen) {
            seen = favorite
            if (favorite) {
                pop.animateTo(motion.popScale, motion.quick())
                pop.animateTo(1f, motion.quick())
            }
        }
    }
    IconAction(
        if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
        if (favorite) "Tirar das favoritas" else "Marcar como favorita",
        onToggle,
        tint = if (favorite) Palette.brick else Palette.body,
        modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value },
    )
}

/** An icon button with its name for screen readers and as a tooltip. */
@Composable
internal fun IconAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color = Palette.choc2,
    modifier: Modifier = Modifier,
) {
    Tooltip(label) {
        IconButton(onClick = onClick, enabled = enabled, colors = IconButtonDefaults.iconButtonColors(contentColor = tint)) {
            Icon(icon, contentDescription = label, modifier = modifier)
        }
    }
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

/** The piece's photo, decoded at about [target] wide, or a little bear when there is none. */
@Composable
private fun RecipePhoto(
    name: String?,
    description: String?,
    modifier: Modifier,
    target: Dp,
    shape: androidx.compose.ui.graphics.Shape = Shape.medium,
) {
    val store = rememberStore()
    val targetPx = with(androidx.compose.ui.platform.LocalDensity.current) { target.roundToPx() }
    val bitmap by produceState<ImageBitmap?>(null, name) {
        value = name?.let { withContext(Dispatchers.IO) { decodeSampled(store.photoFile(it), targetPx) } }
    }
    val image = bitmap
    if (image != null) {
        Image(image, contentDescription = description, contentScale = ContentScale.Crop, modifier = modifier.clip(shape))
    } else {
        Image(
            BearFace,
            contentDescription = description?.let { "Sem foto" },
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape),
        )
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
