package com.togurumi.orcamento.library

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * The one owner of recipe rows and their photo files, so a file is never lost or deleted while a row needs it.
 *
 * A picked photo is first staged. It moves to the committed photos only after the row naming it is saved.
 * A file is deleted only when no saved row names it. [reconcile] repairs what an interruption left half done.
 */
class RecipeStore(context: Context, private val db: RecipeDatabase) {
    private val dao = db.recipes()
    private val committed = File(context.filesDir, "photos")
    private val staged = File(context.filesDir, "photos-staged")
    private val resolver = context.contentResolver
    private val lock = Mutex()

    /** Where the photo [name] is now: committed, or still staged by a form. */
    fun photoFile(name: String): File = File(committed, name).takeIf { it.exists() } ?: File(staged, name)

    /** Copies a picked image into staging and returns its name, or null when it cannot be read or is not an image. */
    suspend fun stage(uri: Uri): String? = withContext(Dispatchers.IO) {
        staged.mkdirs()
        val name = UUID.randomUUID().toString()
        val partial = File(staged, "$name.part")
        val ok = runCatching {
            val input = resolver.openInputStream(uri) ?: return@runCatching false
            input.use { source -> partial.outputStream().use { source.copyTo(it) } }
            isImage(partial) && partial.renameTo(File(staged, name))
        }.getOrDefault(false)
        partial.delete()
        if (ok) name else null
    }

    /**
     * Saves [draft] as one snapshot and returns its row id. Saving the same draft again updates the same row,
     * found by its [Recipe.uid], so a second tap or a save repeated after rotation never makes a copy.
     * It finishes even if the screen that asked goes away.
     */
    suspend fun save(draft: Recipe, original: Recipe): Long = withContext(NonCancellable + Dispatchers.IO) {
        lock.withLock {
            val id = db.withTransaction {
                val existing = if (draft.id != 0L) draft.id else dao.idOf(draft.uid)
                if (existing == null) dao.insert(draft.copy(id = 0)) else existing.also { dao.update(draft.copy(id = it)) }
            }
            draft.photo?.let(::promote)
            if (original.photo != draft.photo) deleteIfUnused(original.photo)
            id
        }
    }

    /** Lets go of a photo a form no longer shows. It is deleted only if no saved row names it. */
    suspend fun release(photo: String?) = withContext(NonCancellable + Dispatchers.IO) {
        lock.withLock { deleteIfUnused(photo) }
    }

    suspend fun delete(recipe: Recipe) = withContext(NonCancellable + Dispatchers.IO) {
        lock.withLock {
            dao.delete(recipe)
            deleteIfUnused(recipe.photo)
        }
    }

    /**
     * Run at start-up. Finishes moving photos whose row was saved, deletes committed files no row names,
     * and deletes staged files older than [stagedFor]: a younger one may belong to a form restored after the app was closed.
     */
    suspend fun reconcile(now: Long = System.currentTimeMillis(), stagedFor: Long = TimeUnit.DAYS.toMillis(1)) =
        withContext(NonCancellable + Dispatchers.IO) {
            lock.withLock {
                val used = dao.photos().toSet()
                used.forEach(::promote)
                committed.listFiles()?.filter { it.name !in used }?.forEach { it.delete() }
                staged.listFiles()?.filter { now - it.lastModified() > stagedFor }?.forEach { it.delete() }
            }
        }

    private fun promote(name: String) {
        val from = File(staged, name)
        if (!from.exists()) return
        committed.mkdirs()
        if (!from.renameTo(File(committed, name))) from.copyTo(File(committed, name), overwrite = true).also { from.delete() }
    }

    private suspend fun deleteIfUnused(name: String?) {
        if (name == null || dao.photoUses(name) > 0) return
        File(committed, name).delete()
        File(staged, name).delete()
    }

    private fun isImage(file: File): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        return bounds.outWidth > 0 && bounds.outHeight > 0
    }
}
