package com.openthinking.blankassistant.storage

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.openthinking.blankassistant.reminder.Reminders
import com.openthinking.blankassistant.work.ProcessJob
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/**
 * Writes captures into the shared MediaStore, so they show up in every gallery / recorder app.
 * On Android 10+ an app can add and read back its own media this way without any storage permission.
 *
 * Layout:
 * - screenshots: `Pictures/OpenThinking Space Screenshots/Screenshot<N>.webp` (its own album; older ones are .png)
 * - voice notes: `Recordings/OTSVoiceNotes/Screenshot<N>_Note.m4a`            (`Music/` before Android 12)
 * - shared PDFs: `Documents/OTSPapers/Screenshot<N>.pdf`                     (the screenshot is page 1)
 *
 * A note or PDF belongs to the screenshot with the same `Screenshot<N>` base name; that is the pairing.
 *
 * Vaulted memories leave MediaStore and live in the app's private `files/vault/` under the same file names.
 * There the image file is what counts: a base with an image in the vault is vaulted, whatever else exists.
 */
object CaptureStore {

    const val ALBUM = "OpenThinking Space Screenshots"
    const val NOTES_DIR = "OTSVoiceNotes"
    const val PAPERS_DIR = "OTSPapers"
    private const val VAULT_DIR = "vault"

    /** How many PDF pages OCR reads. Page 1 is also the memory's picture. */
    const val PDF_OCR_PAGES = 20
    private const val PDF_WIDTH_PX = 1440
    private const val NOTE_SUFFIX = "_Note"
    private const val MAX_NAME_TRIES = 500
    private const val MAX_SHARED_PX = 4096
    private const val BUSY = "A backup or another vault move is running. Try again in a moment."

    private val SHOT_BASE = Regex("""^Screenshot(\d+)$""")

    // New memories are lossless WebP; ones saved before that stay .png and keep working.
    private val IMAGE_NAME = Regex("""^(.+)\.(?:png|webp)$""")

    // MediaStore renames on a name clash ("Screenshot1_Note (1).m4a"); still the same note.
    private val NOTE_NAME = Regex("""^(.+)$NOTE_SUFFIX(?: \(\d+\))?\.m4a$""")
    private val PAPER_NAME = Regex("""^(.+?)(?: \(\d+\))?\.pdf$""")

    /** A saved screenshot and, if there is one, its pinned voice note. */
    data class Shot(
        val uri: Uri,
        val baseName: String,
        val noteUri: Uri?,
        /** The shared PDF this memory came from, if any. */
        val pdfUri: Uri? = null,
        val caption: String = "",
        val pinned: Boolean = false,
        /** Text read from the image by OCR. Empty until the screenshot has been scanned. */
        val ocrText: String = "",
        /** What the voice note says (empty until it has been transcribed). */
        val transcript: String = "",
        /** Package and name of the app it was taken in; empty if unknown. */
        val app: String = "",
        val appLabel: String = "",
        /** Real to-dos (from the user's own words, plus suggestions they added) and which of them are ticked off. */
        val todos: List<String> = emptyList(),
        val doneTodos: Set<String> = emptySet(),
        /** To-dos only seen in the screenshot, not added or hidden yet. */
        val suggested: List<String> = emptyList(),
        /** Other people's promises, as "Sam: Send the form". Ticked in [doneTodos] too. */
        val waiting: List<String> = emptyList(),
        /** Suggestions the user added or said are not a to-do. */
        val keptTodos: Set<String> = emptySet(),
        val dismissedTodos: Set<String> = emptySet(),
        /** Pending reminder and when it was marked handled (epoch millis), 0 if none. */
        val remindAt: Long = 0L,
        val handledAt: Long = 0L,
    )

    private val imagesCollection: Uri
        get() = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    private val audioCollection: Uri
        get() = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    private val filesCollection: Uri
        get() = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    private val papersPath get() = "${Environment.DIRECTORY_DOCUMENTS}/$PAPERS_DIR"

    private val albumPath get() = "${Environment.DIRECTORY_PICTURES}/$ALBUM"

    // "Recordings" exists as a top-level audio directory from Android 12; before that, Music is
    // the closest allowed home.
    private val notesPath: String
        get() {
            val top = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Environment.DIRECTORY_RECORDINGS
            } else {
                Environment.DIRECTORY_MUSIC
            }
            return "$top/$NOTES_DIR"
        }

    /**
     * Saves [bitmap] as the next `Screenshot<N>.webp` (lossless) in the album. Returns the Uri and the base name
     * (`Screenshot<N>`) to use for the voice note, or null on failure.
     */
    fun saveScreenshot(context: Context, bitmap: Bitmap): Pair<Uri, String>? {
        val webp = java.io.ByteArrayOutputStream().also {
            // Lossless either way; for WebP lossless the number is effort, and 100 is slow on a big screenshot.
            check(bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 75, it)) { "WebP compression failed" }
        }.toByteArray()
        return saveShot(context, null, "webp") { it.write(webp) }
    }

    /**
     * Restores [source] as `<preferredBase>.<ext>` ([ext] is "png" or "webp"), or as the next free
     * `Screenshot<N>` if a memory already uses that base name.
     */
    fun saveScreenshotFile(context: Context, source: File, preferredBase: String, ext: String): Pair<Uri, String>? =
        saveShot(context, preferredBase, ext) { out -> source.inputStream().use { it.copyTo(out) } }

    /** The memory base name of an album image (`Screenshot3.webp` -> `Screenshot3`), or null if it isn't one. */
    fun baseOf(displayName: String): String? = IMAGE_NAME.find(displayName)?.groupValues?.get(1)

    private fun saveShot(context: Context, preferredBase: String?, ext: String, write: (java.io.OutputStream) -> Unit): Pair<Uri, String>? {
        // Bases, not file names: Screenshot3.png must block Screenshot3.webp, or two memories would share notes.
        val taken = takenBases(context)
        var n = nextNumber(taken)
        var base = preferredBase?.takeIf { it !in taken } ?: "Screenshot${n++}"
        repeat(MAX_NAME_TRIES) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "$base.$ext")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/$ext")
                put(MediaStore.MediaColumns.RELATIVE_PATH, albumPath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = insert(context, imagesCollection, values, write) ?: return null
            if (displayName(context, uri) == "$base.$ext") return uri to base
            // The name is taken (maybe by a file from an earlier install we can't see), so
            // MediaStore renamed ours. Take the next number instead of keeping "Screenshot1 (2)".
            context.contentResolver.delete(uri, null, null)
            base = "Screenshot${n++}"
        }
        return null
    }

    /** Saves a typed or shared note or link as a text card; the raw text becomes its caption. */
    fun saveText(context: Context, text: String): Uri? {
        val clean = text.trim().take(100_000) // keeps one database row well under Android's 2 MB cursor limit
        if (clean.isEmpty()) return null
        val (uri, base) = saveScreenshot(context, CardRenderer.text(context, clean)) ?: return null
        MemoryMeta(context).apply {
            setCaption(base, clean)
            setOcr(base, clean) // the text is already known, so the gallery need not read the card
        }
        return uri
    }

    /** Saves a voice memo as a card with the recording pinned to it. The caller still owns (and should delete) [source]. */
    fun saveMemo(context: Context, source: File, durationMs: Long): Uri? {
        val (uri, base) = saveScreenshot(context, CardRenderer.memo(context, durationMs)) ?: return null
        MemoryMeta(context).setOcr(base, "")
        if (saveVoiceNote(context, source, base) == null) {
            context.contentResolver.delete(uri, null, null)
            MemoryMeta(context).forget(base)
            return null
        }
        return uri
    }

    /**
     * Saves audio shared from another app (a chat voice message, say) as a voice memo.
     * ponytail: stored under an .m4a name whatever the format; players and the decoder sniff the content.
     */
    fun saveAudio(context: Context, source: Uri): Uri? {
        val temp = File.createTempFile("shared-", ".m4a", context.cacheDir)
        try {
            context.contentResolver.openInputStream(source)?.use { input -> temp.outputStream().use { input.copyTo(it) } }
                ?: return null
            val retriever = android.media.MediaMetadataRetriever()
            val duration = try {
                retriever.setDataSource(temp.path)
                retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } catch (e: RuntimeException) {
                return null // not audio we can read
            } finally {
                retriever.release()
            }
            return saveMemo(context, temp, duration)
        } finally {
            temp.delete()
        }
    }

    /** Copies an image shared from another app into the album. Large photos are scaled down on decode. */
    fun saveImage(context: Context, source: Uri): Uri? {
        val bitmap = runCatching {
            android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(context.contentResolver, source)) { decoder, info, _ ->
                decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > MAX_SHARED_PX) decoder.setTargetSampleSize((longest + MAX_SHARED_PX - 1) / MAX_SHARED_PX)
            }
        }.onFailure { Timber.e(it, "Could not read shared image $source") }.getOrNull() ?: return null
        return saveScreenshot(context, bitmap)?.first.also { bitmap.recycle() }
    }

    /**
     * Saves a shared PDF as one memory, whatever its page count: page 1 becomes the picture and the PDF
     * itself goes to `Documents/OTSPapers/<base>.pdf`. Null if it can't be read (broken or password-protected).
     */
    fun savePdf(context: Context, source: Uri): Uri? {
        var saved: Pair<Uri, String>? = null
        renderPdf(context, source, 1) { saved = saveScreenshot(context, it) }
        val (uri, base) = saved ?: return null
        val pdf = insertPdf(context, base) { out ->
            context.contentResolver.openInputStream(source)?.use { it.copyTo(out) } ?: throw IOException("Can't reopen $source")
        }
        if (pdf == null) {
            context.contentResolver.delete(uri, null, null)
            MemoryMeta(context).forget(base)
        } else {
            MemoryMeta(context).setOcr(base, null) // the job may have read only page 1 before the PDF landed
        }
        return pdf?.let { uri }
    }

    /** Restores [source] as `<baseName>.pdf`, the PDF of memory [baseName]. Returns its Uri, or null on failure. */
    fun savePdfFile(context: Context, source: File, baseName: String): Uri? =
        insertPdf(context, baseName) { out -> source.inputStream().use { it.copyTo(out) } }

    private fun insertPdf(context: Context, baseName: String, write: (java.io.OutputStream) -> Unit): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$baseName.pdf")
            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH, papersPath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        return insert(context, filesCollection, values, write)
    }

    /**
     * Renders up to [pages] pages of the PDF at [pdf], [PDF_WIDTH_PX] wide on white, handing each to [each]
     * and recycling it afterwards. False if the PDF can't be opened (broken or password-protected).
     */
    fun renderPdf(context: Context, pdf: Uri, pages: Int, each: (Bitmap) -> Unit): Boolean = try {
        context.contentResolver.openFileDescriptor(pdf, "r")?.use { fd ->
            android.graphics.pdf.PdfRenderer(fd).use { renderer ->
                for (i in 0 until minOf(pages, renderer.pageCount)) {
                    renderer.openPage(i).use { page ->
                        // Very tall pages are capped so one page can't eat all the memory.
                        val scale = minOf(PDF_WIDTH_PX.toFloat() / page.width, MAX_SHARED_PX.toFloat() / page.height)
                        val bitmap = Bitmap.createBitmap(
                            (page.width * scale).toInt().coerceAtLeast(1),
                            (page.height * scale).toInt().coerceAtLeast(1),
                            Bitmap.Config.ARGB_8888,
                        )
                        bitmap.eraseColor(android.graphics.Color.WHITE)
                        page.render(bitmap, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) // null = fit the bitmap
                        try { each(bitmap) } finally { bitmap.recycle() }
                    }
                }
            }
            true
        } ?: false
    } catch (e: Exception) { // SecurityException for a password, IOException for a broken file, and so on
        Timber.w(e, "Could not render PDF $pdf")
        false
    }

    /** Copies [source] (an .m4a) in as `<baseName>_Note.m4a`. Returns its Uri, or null on failure. */
    fun saveVoiceNote(context: Context, source: File, baseName: String): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$baseName$NOTE_SUFFIX.m4a")
            put(MediaStore.MediaColumns.MIME_TYPE, "audio/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, notesPath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        return insert(context, audioCollection, values) { out ->
            source.inputStream().use { it.copyTo(out) }
        }
    }

    /** Album screenshots by base name (see [baseOf]), with their Uri and size in bytes. */
    fun existingImages(context: Context): Map<String, Pair<Uri, Long>> {
        val images = HashMap<String, Pair<Uri, Long>>()
        context.contentResolver.query(
            imagesCollection,
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE),
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
            arrayOf("$albumPath%"),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val base = baseOf(c.getString(1) ?: continue) ?: continue
                images[base] = ContentUris.withAppendedId(imagesCollection, c.getLong(0)) to c.getLong(2)
            }
        }
        return images
    }

    /** Base names that already have a voice note. */
    fun noteBaseNames(context: Context): Set<String> = notesByBaseName(context).keys

    /** Base names that already have a PDF. */
    fun pdfBaseNames(context: Context): Set<String> = pdfsByBaseName(context).keys

    /** Newest first. Vaulted memories are left out, even if a public copy is still around. */
    fun listShots(context: Context): List<Shot> {
        val vaulted = vaultFiles(context).keys
        val notes = notesByBaseName(context)
        val pdfs = pdfsByBaseName(context)
        val shots = mutableListOf<Shot>()
        context.contentResolver.query(
            imagesCollection,
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
            arrayOf("$albumPath%"),
            "${MediaStore.MediaColumns.DATE_ADDED} DESC, ${MediaStore.MediaColumns._ID} DESC",
        )?.use { c ->
            while (c.moveToNext()) {
                val base = baseOf(c.getString(1) ?: continue) ?: continue
                if (base in vaulted) continue
                shots += Shot(ContentUris.withAppendedId(imagesCollection, c.getLong(0)), base, notes[base], pdfs[base])
            }
        }
        return shots
    }

    /** The voice note pinned to the screenshot at [imageUri], if any. */
    fun findNote(context: Context, imageUri: Uri): Uri? {
        val base = displayName(context, imageUri)?.let(::baseOf) ?: return null
        return notesByBaseName(context)[base]
    }

    /** The PDF the memory [baseName] was made from, if any. */
    fun findPdf(context: Context, baseName: String): Uri? = pdfsByBaseName(context)[baseName]

    fun displayName(context: Context, uri: Uri): String? = context.contentResolver.query(
        uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null,
    )?.use { if (it.moveToFirst()) it.getString(0) else null }

    /** Deletes just the voice note; the screenshot stays. */
    fun deleteNote(context: Context, noteUri: Uri) {
        context.contentResolver.delete(noteUri, null, null)
    }

    /** Deletes the screenshot, its note and its PDF. For a vaulted one ([vaultShots]) this also forgets its metadata. */
    fun delete(context: Context, imageUri: Uri) {
        if (imageUri.authority == vaultAuthority(context)) {
            val base = imageUri.lastPathSegment?.let(::baseOf) ?: return
            vaultFiles(context)[base]?.asReversed()?.forEach { it.delete() } // image last, so nothing is left half visible
            MemoryMeta(context).forget(base)
            return
        }
        findNote(context, imageUri)?.let { context.contentResolver.delete(it, null, null) }
        displayName(context, imageUri)?.let(::baseOf)?.let { findPdf(context, it) }?.let { context.contentResolver.delete(it, null, null) }
        context.contentResolver.delete(imageUri, null, null)
    }

    private fun notesByBaseName(context: Context) = pairedByBaseName(context, audioCollection, NOTES_DIR, NOTE_NAME)

    private fun pdfsByBaseName(context: Context) = pairedByBaseName(context, filesCollection, PAPERS_DIR, PAPER_NAME)

    /** Files in [dir] whose name, matched by [name], points back at a screenshot base name. */
    private fun pairedByBaseName(context: Context, collection: Uri, dir: String, name: Regex): Map<String, Uri> {
        val map = HashMap<String, Uri>()
        context.contentResolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
            arrayOf("%/$dir%"),
            "${MediaStore.MediaColumns.DATE_ADDED} ASC, ${MediaStore.MediaColumns._ID} ASC", // newest wins
        )?.use { c ->
            while (c.moveToNext()) {
                val base = name.find(c.getString(1) ?: continue)?.groupValues?.get(1) ?: continue
                map[base] = ContentUris.withAppendedId(collection, c.getLong(0))
            }
        }
        return map
    }

    /** Vaulted memories in [Shot] form, newest number first. Uris go through the app's FileProvider. */
    fun vaultShots(context: Context): List<Shot> {
        fun uri(f: File) = vaultShotUri(context, f)
        return vaultFiles(context).entries
            .sortedByDescending { (base, _) -> SHOT_BASE.find(base)?.groupValues?.get(1)?.toIntOrNull() ?: 0 }
            .map { (base, files) ->
                Shot(uri(files[0]), base, files.find { it.extension == "m4a" }?.let(::uri), files.find { it.extension == "pdf" }?.let(::uri))
            }
    }

    /** Vault files by base name, image first. Only bases that have an image; half written `.part` files never match. */
    internal fun vaultFiles(context: Context): Map<String, List<File>> = groupVault(vaultDirFiles(context))

    private fun vaultDirFiles(context: Context): List<File> = File(context.filesDir, VAULT_DIR).listFiles().orEmpty().asList()

    /** The base name of any vault file (image, note or PDF), or null for anything else, like a `.part` file. */
    internal fun vaultBaseOf(name: String): String? =
        (IMAGE_NAME.find(name) ?: NOTE_NAME.find(name) ?: PAPER_NAME.find(name))?.groupValues?.get(1)

    internal fun groupVault(files: List<File>): Map<String, List<File>> =
        files.groupBy { vaultBaseOf(it.name) }
            .mapNotNull { (base, files) ->
                val image = files.firstOrNull { baseOf(it.name) != null } ?: return@mapNotNull null
                base!! to listOf(image) + (files - image)
            }
            .toMap()

    /**
     * Moves memory [base] (image, voice note, PDF) into the private vault. Every file is copied and checked
     * before any public one is deleted; on a failed copy the copies made so far are removed and nothing else
     * changes. Returns null when done, otherwise why not.
     */
    fun toVault(context: Context, base: String): String? = Backup.exclusive({ BUSY }) { moveIn(context, base) }

    /**
     * Finishes moves into the vault that were cut short (process death, or a public file that would not delete):
     * every base that is both in the vault and public goes the rest of the way in. Skipped while a backup,
     * restore or move runs; the next call picks it up.
     */
    fun healVault(context: Context) = Backup.exclusive({}) {
        for (base in vaultFiles(context).keys intersect existingImages(context).keys) {
            moveIn(context, base)?.let { Timber.w("Vault heal of $base: $it") }
        }
    }

    /** [toVault] without the lock, for callers that already hold it. */
    private fun moveIn(context: Context, base: String): String? {
        val image = existingImages(context)[base]?.first ?: return "Memory not found"
        // Image last: once its copy lands the memory counts as vaulted.
        val sources = listOfNotNull(notesByBaseName(context)[base], pdfsByBaseName(context)[base], image)
        val dir = File(context.filesDir, VAULT_DIR)
        val created = mutableListOf<File>()
        fun fail(why: String): String = why.also { created.forEach(File::delete) }
        lateinit var target: File // ends on the image, the last source
        for (uri in sources) {
            val (name, size) = nameAndSize(context, uri) ?: return fail("Couldn't read one of this memory's files")
            target = File(dir, name)
            val had = target.exists()
            // Same bytes: copied by an earlier try that was cut short. Different: a stale leftover, so the new copy replaces it.
            if (had && sameContent(context, target, uri, size)) continue
            val copy = writeVault(context, name, size, replace = true) { out ->
                context.contentResolver.openInputStream(uri)?.use { it.copyTo(out) } ?: throw IOException("Can't open $uri")
            } ?: return fail("Couldn't copy $name into the vault")
            if (!had) created += copy // a replaced leftover keeps the new, checked copy
        }
        MemoryMeta(context).setVault(base, true)
        rebook(context, base, image, vaultShotUri(context, target))
        // Every copy is checked, so the public files can go. One that won't delete just stays public (healVault retries).
        val stuck = sources.count { runCatching { context.contentResolver.delete(it, null, null) }.getOrDefault(0) == 0 }
        return if (stuck == 0) null else "Moved to the vault, but $stuck file(s) are still in your gallery. The app will try again later."
    }

    /** Alarms carry the image Uri, so after a move the reminder is booked again on the new one, repeat rule kept. */
    private fun rebook(context: Context, base: String, old: Uri, new: Uri) {
        val meta = MemoryMeta(context)
        val at = meta.reminderAt(base)
        if (at <= 0L) return
        val rule = meta.repeat(base)
        val from = meta.repeatFrom(base) ?: 0L
        Reminders.cancel(context, old, base) // this also clears the repeat rule, hence the save and restore
        Reminders.schedule(context, new, base, at)
        meta.setRepeat(base, rule, from)
    }

    /**
     * Puts vaulted memory [base] back into MediaStore under its old file names. If one of those names is taken
     * there, the files put back so far are removed and the vault keeps everything. Returns null when done,
     * otherwise why not.
     */
    fun fromVault(context: Context, base: String): String? = Backup.exclusive({ BUSY }) {
        // A move in (or out) cut short left public copies, and they would block every name below. Finish it first.
        if (base in existingImages(context)) moveIn(context, base)?.let { return@exclusive it }
        val files = vaultFiles(context)[base] ?: return@exclusive "Not in the vault"
        val inserted = mutableListOf<Uri>()
        fun fail(why: String): String = why.also { inserted.forEach { context.contentResolver.delete(it, null, null) } }
        for (f in files) {
            val (collection, mime, path) = when (f.extension) {
                "m4a" -> Triple(audioCollection, "audio/mp4", notesPath)
                "pdf" -> Triple(filesCollection, "application/pdf", papersPath)
                else -> Triple(imagesCollection, "image/${f.extension}", albumPath)
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, f.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, path)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            var copied = -1L
            val uri = insert(context, collection, values) { out -> copied = f.inputStream().use { it.copyTo(out) } }
                ?: return@exclusive fail("Couldn't move ${f.name} out of the vault")
            inserted += uri
            // MediaStore renames instead of overwriting, so a different name means ours was taken.
            if (displayName(context, uri) != f.name) return@exclusive fail("A file named ${f.name} is already on your phone, so nothing was moved")
            if (copied != f.length()) return@exclusive fail("Couldn't move ${f.name} out of the vault")
        }
        MemoryMeta(context).setVault(base, false)
        val old = vaultShotUri(context, files[0])
        files.forEach { it.delete() } // image first: from then on it shows in the gallery again
        rebook(context, base, old, inserted[0])
        null
    }

    /** Copies [source] into the vault as [name]. False if that name is already there or the copy fails. */
    internal fun saveVaultFile(context: Context, source: File, name: String): Boolean =
        writeVault(context, name, source.length()) { out -> source.inputStream().use { it.copyTo(out) } } != null

    /** [preferred] if no memory, public or vaulted, uses that base name; otherwise the next free `Screenshot<N>`. */
    internal fun freeBase(context: Context, preferred: String): String {
        val taken = takenBases(context)
        return if (preferred !in taken) preferred else "Screenshot${nextNumber(taken)}"
    }

    /**
     * Writes vault/[name] through a synced `.part` file and renames it only once it holds [size] bytes, so a
     * file under its real name is always whole. Overwrites only with [replace] (the rename swaps it in at once).
     * Returns the file, or null on failure.
     */
    private fun writeVault(context: Context, name: String, size: Long, replace: Boolean = false, write: (java.io.OutputStream) -> Unit): File? {
        val dir = File(context.filesDir, VAULT_DIR).apply { mkdirs() }
        val target = File(dir, name)
        val part = File(dir, "$name.part")
        return try {
            if (!replace && target.exists()) throw IOException("$name exists")
            FileOutputStream(part).use { out ->
                write(out)
                out.flush()
                out.fd.sync()
            }
            if (part.length() != size) throw IOException("$name: ${part.length()} of $size bytes")
            if (!part.renameTo(target)) throw IOException("Could not rename $part")
            target
        } catch (e: Exception) { // IOException, or SecurityException from the source
            Timber.e(e, "Vault write failed")
            part.delete()
            null
        }
    }

    /** Whether [file] holds the same bytes as the [size] byte file at [uri]. False if [uri] can't be read. */
    internal fun sameContent(context: Context, file: File, uri: Uri, size: Long): Boolean {
        if (file.length() != size) return false
        val other = runCatching { context.contentResolver.openInputStream(uri)?.use(::sha256) }.getOrNull() ?: return false
        return file.inputStream().use(::sha256).contentEquals(other)
    }

    private fun sha256(input: InputStream): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        while (true) {
            val r = input.read(buf)
            if (r == -1) break
            md.update(buf, 0, r)
        }
        return md.digest()
    }

    private fun nameAndSize(context: Context, uri: Uri): Pair<String, Long>? = context.contentResolver.query(
        uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE), null, null, null,
    )?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getString(0) to c.getLong(1) else null }

    internal fun vaultShotUri(context: Context, file: File): Uri = FileProvider.getUriForFile(context, vaultAuthority(context), file)

    private fun vaultAuthority(context: Context) = "${context.packageName}.files"

    /**
     * Base names in use, public and vaulted, so no new memory takes a vaulted one's number (and its metadata).
     * Any vault file counts, even a note or PDF left without its image, so a new memory never pairs with it.
     */
    private fun takenBases(context: Context): Set<String> =
        existingImages(context).keys + vaultDirFiles(context).mapNotNull { vaultBaseOf(it.name) }

    // ponytail: the highest number among the album's bases (.png and .webp both count, so none is reused).
    // Files from a previous install are invisible to a scoped-storage query (MediaStore then renames
    // on collision); fine until that matters.
    internal fun nextNumber(bases: Set<String>): Int =
        (bases.mapNotNull { SHOT_BASE.find(it)?.groupValues?.get(1)?.toIntOrNull() }.maxOrNull() ?: 0) + 1

    /** Inserts a pending row, streams the bytes in, then publishes it; rolls the row back on any failure. */
    private fun insert(
        context: Context,
        collection: Uri,
        values: ContentValues,
        write: (java.io.OutputStream) -> Unit,
    ): Uri? {
        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values) ?: return null
        val saved = try {
            val out = resolver.openOutputStream(uri) ?: throw IOException("No output stream for $uri")
            out.use(write)
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null,
            )
            uri
        } catch (e: IOException) {
            Timber.e(e, "Failed to write $uri")
            resolver.delete(uri, null, null)
            null
        } catch (e: IllegalStateException) {
            Timber.e(e, "Failed to write $uri")
            resolver.delete(uri, null, null)
            null
        }
        // Outside the try: a JobScheduler error must never delete the file that was just saved.
        if (saved != null) runCatching { ProcessJob.schedule(context) } // reads its text or voice note a few seconds from now
        return saved
    }
}
