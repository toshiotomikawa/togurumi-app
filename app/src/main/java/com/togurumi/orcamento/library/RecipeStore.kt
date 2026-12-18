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
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

/** The photo a draft names is gone or is not an image; nothing was saved. */
class PhotoUnavailable : Exception()

/**
 * The one owner of recipe rows and their photo files.
 *
 * A photo is stored once under the hash of its bytes, so adding the same image twice writes nothing new.
 * Nothing is deleted while the app runs: a draft can always come back to its picture.
 * [cleanUp], at start-up, deletes only files no row names that are older than a week.
 */
class RecipeStore(context: Context, private val db: RecipeDatabase) {
    private val dao = db.recipes()
    private val photos = File(context.filesDir, "photos")
    private val resolver = context.contentResolver
    private val lock = Mutex()

    fun photoFile(name: String) = File(photos, name)

    /** Copies a picked image into the app and returns its name, or null when it cannot be read or is not an image. */
    suspend fun addPhoto(uri: Uri): String? = withContext(NonCancellable + Dispatchers.IO) {
        photos.mkdirs()
        val partial = File(photos, "${UUID.randomUUID()}.part")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val input = resolver.openInputStream(uri) ?: return@withContext null
            DigestInputStream(input, digest).use { source -> partial.outputStream().use { source.copyTo(it) } }
            if (!isImage(partial)) return@withContext null
            val name = digest.digest().joinToString("") { "%02x".format(it) }
            val target = photoFile(name)
            lock.withLock {
                // A file picked again is fresh again, so the next start-up clean keeps it for another week.
                if (isImage(target)) target.setLastModified(System.currentTimeMillis())
                else if (!partial.renameTo(target)) {
                    target.deleteRecursively()
                    if (!partial.renameTo(target)) return@withContext null
                }
            }
            name
        } catch (e: Exception) {
            null
        } finally {
            partial.delete()
        }
    }

    /**
     * Saves [draft] as one snapshot and returns its row id. The row is found by id or by its uid, so a second tap or
     * a save repeated after rotation updates the same row. If the photo the draft names is no longer a readable image,
     * nothing is saved and [PhotoUnavailable] is thrown; the row keeps the photo it had.
     */
    suspend fun save(draft: Recipe): Long = withContext(NonCancellable + Dispatchers.IO) {
        lock.withLock {
            db.withTransaction {
                val existing = if (draft.id != 0L) draft.id else dao.idOf(draft.uid)
                val kept = existing?.let { dao.photoOf(it) }
                if (draft.photo != null && draft.photo != kept && !isImage(photoFile(draft.photo))) throw PhotoUnavailable()
                if (existing == null) dao.insert(draft.copy(id = 0)) else existing.also { dao.update(draft.copy(id = it)) }
            }
        }
    }

    /** The photo the saved row for [draft] names now, found by id or uid. */
    suspend fun savedPhoto(draft: Recipe): String? = withContext(Dispatchers.IO) {
        (if (draft.id != 0L) draft.id else dao.idOf(draft.uid))?.let { dao.photoOf(it) }
    }

    suspend fun delete(recipe: Recipe) = withContext(NonCancellable + Dispatchers.IO) {
        lock.withLock { dao.delete(recipe) }
    }

    /** Run at start-up: deletes photo files no row names and older than [keepFor]. One bad file never stops the rest. */
    suspend fun cleanUp(now: Long = System.currentTimeMillis(), keepFor: Long = TimeUnit.DAYS.toMillis(7)) =
        withContext(NonCancellable + Dispatchers.IO) {
            lock.withLock {
                val used = dao.photos().toSet()
                photos.listFiles().orEmpty().forEach { file ->
                    runCatching { if (file.name !in used && now - file.lastModified() > keepFor) file.deleteRecursively() }
                }
            }
        }

    /** True when the whole file decodes, read at a reduced size so a large photo stays cheap to check. */
    private fun isImage(file: File): Boolean {
        if (!file.isFile) return false
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= CHECK_SIZE) sample *= 2
        val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return false
        bitmap.recycle()
        return true
    }

    private companion object {
        /** The longest side, in pixels, a photo is decoded at to check it. */
        const val CHECK_SIZE = 256
    }
}
