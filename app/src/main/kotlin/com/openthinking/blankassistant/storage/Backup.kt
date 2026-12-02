package com.openthinking.blankassistant.storage

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class BackupException(message: String, cause: Throwable? = null) : GeneralSecurityException(message, cause)

/**
 * Backup encryption, plain JVM so it can be unit tested.
 *
 * Format v2: magic `TSBK`, version (1 byte), salt (16), nonce prefix (8), then chunks.
 * The plaintext is cut into [CHUNK] byte pieces and each is sealed on its own with AES-256-GCM,
 * so memory stays flat on Android (Conscrypt's GCM holds everything until doFinal otherwise).
 * Chunk nonce = prefix + 4-byte big-endian counter. The AAD is one byte, 1 on the last chunk and
 * 0 on the rest, so a file cut at a chunk boundary fails too. Every chunk but the last is exactly
 * CHUNK + 16 bytes on disk.
 */
object BackupCrypto {
    val MAGIC = byteArrayOf(0x54, 0x53, 0x42, 0x4B) // TSBK
    const val VERSION: Byte = 2
    const val SALT_BYTES = 16
    const val PREFIX_BYTES = 8
    const val HEADER_BYTES = 4 + 1 + SALT_BYTES + PREFIX_BYTES
    const val CHUNK = 64 * 1024
    const val TAG_BYTES = 16
    const val ITERATIONS = 120_000
    const val BAD = "Wrong password or not a Thinking Space backup"

    private fun deriveKey(password: CharArray, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
        try {
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(raw, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun crypt(cipher: Cipher, mode: Int, key: SecretKey, prefix: ByteArray, counter: Long, last: Boolean, data: ByteArray, len: Int): ByteArray {
        check(counter < (1L shl 32)) { "Backup too large" } // never reuse a nonce
        val nonce = ByteBuffer.allocate(12).put(prefix).putInt(counter.toInt()).array()
        cipher.init(mode, key, GCMParameterSpec(TAG_BYTES * 8, nonce))
        cipher.updateAAD(byteArrayOf(if (last) 1 else 0))
        return cipher.doFinal(data, 0, len)
    }

    /** Writes the header to [output] and returns a stream that encrypts into it. Close it to seal the last chunk. */
    fun encrypting(output: OutputStream, password: CharArray): OutputStream {
        val salt = ByteArray(SALT_BYTES)
        val prefix = ByteArray(PREFIX_BYTES)
        SecureRandom().apply { nextBytes(salt); nextBytes(prefix) }
        val key = deriveKey(password, salt)
        output.write(MAGIC)
        output.write(VERSION.toInt())
        output.write(salt)
        output.write(prefix)
        return SealingStream(output, key, prefix)
    }

    /** Reads the header from [input] and returns a stream of verified plaintext. Throws [BackupException] on any mismatch. */
    fun decrypting(input: InputStream, password: CharArray): InputStream {
        val header = ByteArray(HEADER_BYTES)
        if (input.readNBytesCompat(header) < HEADER_BYTES ||
            !header.copyOfRange(0, 4).contentEquals(MAGIC) ||
            header[4] != VERSION
        ) throw BackupException(BAD)
        val salt = header.copyOfRange(5, 5 + SALT_BYTES)
        val prefix = header.copyOfRange(5 + SALT_BYTES, HEADER_BYTES)
        return OpeningStream(input, deriveKey(password, salt), prefix)
    }

    /** Fills [buf] as far as the stream allows; returns how many bytes were read. */
    private fun InputStream.readNBytesCompat(buf: ByteArray, from: Int = 0): Int {
        var n = from
        while (n < buf.size) {
            val r = read(buf, n, buf.size - n)
            if (r == -1) break
            n += r
        }
        return n
    }

    private class SealingStream(val out: OutputStream, val key: SecretKey, val prefix: ByteArray) : OutputStream() {
        private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        private val buf = ByteArray(CHUNK)
        private var len = 0
        private var counter = 0L
        private var closed = false

        // A full chunk is only sealed once more data arrives, so we know it is not the last.
        private fun seal(last: Boolean) {
            out.write(crypt(cipher, Cipher.ENCRYPT_MODE, key, prefix, counter++, last, buf, len))
            len = 0
        }

        override fun write(b: Int) {
            if (len == CHUNK) seal(last = false)
            buf[len++] = b.toByte()
        }

        override fun write(b: ByteArray, off: Int, n: Int) {
            var o = off
            var left = n
            while (left > 0) {
                if (len == CHUNK) seal(last = false)
                val k = minOf(left, CHUNK - len)
                System.arraycopy(b, o, buf, len, k)
                len += k
                o += k
                left -= k
            }
        }

        override fun flush() = out.flush()

        override fun close() {
            if (closed) return
            closed = true
            out.use { seal(last = true) }
        }
    }

    private class OpeningStream(val input: InputStream, val key: SecretKey, val prefix: ByteArray) : InputStream() {
        private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        // One extra byte to peek: if it exists, the chunk just read is not the last.
        private val enc = ByteArray(CHUNK + TAG_BYTES + 1)
        private var carried = 0
        private var plain = ByteArray(0)
        private var pos = 0
        private var counter = 0L
        private var done = false

        /** Makes sure there is plaintext to hand out; false at the verified end. */
        private fun fill(): Boolean {
            while (pos == plain.size) {
                if (done) return false
                val n = input.readNBytesCompat(enc, carried)
                val last = n < enc.size
                val len = if (last) n else n - 1
                if (len < TAG_BYTES) throw BackupException(BAD)
                // doFinal only returns plaintext once the tag checks out.
                plain = try {
                    crypt(cipher, Cipher.DECRYPT_MODE, key, prefix, counter++, last, enc, len)
                } catch (e: GeneralSecurityException) {
                    throw BackupException(BAD, e)
                }
                pos = 0
                if (last) {
                    done = true
                } else {
                    enc[0] = enc[n - 1]
                    carried = 1
                }
            }
            return true
        }

        override fun read(): Int = if (fill()) plain[pos++].toInt() and 0xFF else -1

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (!fill()) return -1
            val k = minOf(len, plain.size - pos)
            System.arraycopy(plain, pos, b, off, k)
            pos += k
            return k
        }

        override fun close() = input.close()
    }
}

/**
 * Streams all memories into an encrypted zip and back.
 * Zip layout: `meta.json`, then per memory `images/<base>.webp` (or `.png` for older memories) followed by
 * `notes/<base>_Note.m4a` and `papers/<base>.pdf`. Older backups have no `papers/` entries and older apps skip them.
 * Vaulted memories go the same way under `vault/` (`vault/<base>.webp`, `vault/<base>_Note.m4a`, `vault/<base>.pdf`),
 * since they exist nowhere else; their metadata carries `vlt:`. Older apps skip both.
 */
object Backup {
    const val KEY_LAST_BACKUP = "last_backup"

    data class RestoreReport(val restored: Int, val skipped: Int)

    // One backup or restore at a time, even across activity recreation.
    private val busy = AtomicBoolean(false)

    private fun <T> exclusive(block: () -> T): T {
        if (!busy.compareAndSet(false, true)) throw IllegalStateException("A backup or restore is already running")
        try {
            return block()
        } finally {
            busy.set(false)
        }
    }

    fun backup(
        context: Context,
        outputUri: Uri,
        password: CharArray,
        onProgress: (String) -> Unit = {},
    ): Result<Int> = runCatching {
        exclusive {
            onProgress("Reading memories...")
            // Vaulted ones last, each with the folder its files go under.
            val shots = CaptureStore.listShots(context).map { it to false } + CaptureStore.vaultShots(context).map { it to true }
            val resolver = context.contentResolver
            var saved = 0

            val outStream = resolver.openOutputStream(outputUri) ?: throw IOException("Could not open destination file")
            outStream.use { raw -> ZipOutputStream(BufferedOutputStream(BackupCrypto.encrypting(raw, password))).use { zip ->
                onProgress("Backing up metadata...")
                zip.putNextEntry(ZipEntry("meta.json"))
                zip.write(buildMetaJson(context).toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                shots.forEachIndexed { i, (shot, vaulted) ->
                    onProgress("Backing up ${i + 1} of ${shots.size}...")
                    // Open first, so an unreadable file is skipped instead of leaving an empty entry.
                    val img = runCatching { resolver.openInputStream(shot.uri) }.getOrNull()
                    if (img == null) {
                        Timber.w("Skipping unreadable image ${shot.uri}")
                        return@forEachIndexed
                    }
                    // Under its real extension: a .webp stored as .png would restore with the wrong type.
                    val ext = if (resolver.getType(shot.uri) == "image/webp") "webp" else "png"
                    zip.putNextEntry(ZipEntry("${if (vaulted) "vault" else "images"}/${shot.baseName}.$ext"))
                    img.use { it.copyTo(zip) }
                    zip.closeEntry()
                    saved++

                    val note = shot.noteUri?.let { runCatching { resolver.openInputStream(it) }.getOrNull() }
                    if (shot.noteUri != null && note == null) Timber.w("Skipping unreadable note ${shot.noteUri}")
                    if (note != null) {
                        zip.putNextEntry(ZipEntry("${if (vaulted) "vault" else "notes"}/${shot.baseName}_Note.m4a"))
                        note.use { it.copyTo(zip) }
                        zip.closeEntry()
                    }

                    val pdf = shot.pdfUri?.let { runCatching { resolver.openInputStream(it) }.getOrNull() }
                    if (shot.pdfUri != null && pdf == null) Timber.w("Skipping unreadable PDF ${shot.pdfUri}")
                    if (pdf != null) {
                        zip.putNextEntry(ZipEntry("${if (vaulted) "vault" else "papers"}/${shot.baseName}.pdf"))
                        pdf.use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            } }

            AppSettings.prefs(context).edit().putLong(KEY_LAST_BACKUP, System.currentTimeMillis()).apply()
            saved
        }
    }.onFailure {
        // Don't leave a half written file that looks like a backup.
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, outputUri) }
    }

    fun restore(
        context: Context,
        inputUri: Uri,
        password: CharArray,
        onProgress: (String) -> Unit = {},
    ): Result<RestoreReport> = runCatching {
        exclusive {
            com.openthinking.blankassistant.work.ProcessJob.paused = true
            try {
                onProgress("Opening backup...")
                val inStream = context.contentResolver.openInputStream(inputUri) ?: throw IOException("Could not open backup file")

                var restoredCount = 0
                var skippedCount = 0
                // Snapshots from before the restore. Only these count as already present.
                val vaultBefore = CaptureStore.vaultFiles(context)
                // A memory vaulted here counts as present too, so a backup from before can't make it public again.
                val existing = CaptureStore.existingImages(context) +
                    vaultBefore.mapValues { (_, files) -> CaptureStore.vaultShotUri(context, files[0]) to files[0].length() }
                val notesBefore = CaptureStore.noteBaseNames(context)
                val pdfsBefore = CaptureStore.pdfBaseNames(context)
                fun vaultHas(base: String, ext: String) = vaultBefore[base].orEmpty().any { it.extension == ext }
                // Local base names whose files belong in the vault: already vaulted here, or restored into it.
                val vaultTargets = vaultBefore.keys.toMutableSet()
                // Backup base name -> local base name, only for images that made it in (or were already here).
                val baseRemap = mutableMapOf<String, String>()
                var metaJson: String? = null

                try {
                    ZipInputStream(BufferedInputStream(BackupCrypto.decrypting(inStream, password))).use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            val name = entry.name
                            when {
                                name == "meta.json" -> {
                                    onProgress("Reading metadata...")
                                    metaJson = zip.readBytes().toString(Charsets.UTF_8)
                                }
                                (name.startsWith("images/") || name.startsWith("vault/")) && name.count { it == '/' } == 1 && CaptureStore.baseOf(name) != null -> {
                                    val toVault = name.startsWith("vault/")
                                    val fileName = name.substringAfter('/')
                                    val oldBase = CaptureStore.baseOf(fileName)!!
                                    withTemp(context, zip) { temp ->
                                        val local = existing[oldBase]
                                        if (local != null && sameContent(context, temp, local.first, local.second)) {
                                            skippedCount++
                                            baseRemap[oldBase] = oldBase
                                            onProgress("Skipping $fileName (already present)...")
                                        } else {
                                            onProgress("Restoring $fileName...")
                                            val ext = fileName.substringAfterLast('.')
                                            val saved = if (toVault) {
                                                CaptureStore.freeBase(context, oldBase).takeIf { CaptureStore.saveVaultFile(context, temp, "$it.$ext") }
                                            } else {
                                                CaptureStore.saveScreenshotFile(context, temp, oldBase, ext)?.second
                                            }
                                            if (saved != null) {
                                                baseRemap[oldBase] = saved
                                                if (toVault) vaultTargets += saved
                                                restoredCount++
                                            } else {
                                                Timber.w("Could not restore $fileName")
                                            }
                                        }
                                    }
                                }
                                (name.startsWith("notes/") || name.startsWith("vault/")) && name.endsWith("_Note.m4a") -> {
                                    val oldBase = name.substringAfter('/').removeSuffix("_Note.m4a")
                                    val target = baseRemap[oldBase]
                                    // Notes follow their image in the zip, so a missing remap means the image failed.
                                    // A vaulted memory's note goes to the vault, whichever folder the backup had it in.
                                    if (target in vaultTargets) {
                                        if (!vaultHas(target!!, "m4a")) withTemp(context, zip) { temp ->
                                            if (!CaptureStore.saveVaultFile(context, temp, "${target}_Note.m4a")) Timber.w("Could not restore note for $target")
                                        }
                                    } else if (target != null && target !in notesBefore) {
                                        onProgress("Restoring voice note for $target...")
                                        withTemp(context, zip) { temp ->
                                            if (CaptureStore.saveVoiceNote(context, temp, target) == null) {
                                                Timber.w("Could not restore note for $target")
                                            }
                                        }
                                    }
                                }
                                (name.startsWith("papers/") || name.startsWith("vault/")) && name.endsWith(".pdf") -> {
                                    val oldBase = name.substringAfter('/').removeSuffix(".pdf")
                                    val target = baseRemap[oldBase]
                                    // Same as notes: the PDF follows its image, and one already here is kept.
                                    if (target in vaultTargets) {
                                        if (!vaultHas(target!!, "pdf")) withTemp(context, zip) { temp ->
                                            if (!CaptureStore.saveVaultFile(context, temp, "$target.pdf")) Timber.w("Could not restore PDF for $target")
                                        }
                                    } else if (target != null && target !in pdfsBefore) {
                                        onProgress("Restoring PDF for $target...")
                                        withTemp(context, zip) { temp ->
                                            if (CaptureStore.savePdfFile(context, temp, target) == null) {
                                                Timber.w("Could not restore PDF for $target")
                                            }
                                        }
                                    }
                                }
                            }
                            zip.closeEntry()
                            entry = zip.nextEntry
                        }
                    }
                } catch (e: ZipException) {
                    throw BackupException(BackupCrypto.BAD, e)
                }

                metaJson?.let {
                    onProgress("Applying metadata...")
                    restoreMeta(context, it, baseRemap, vaultTargets)
                }

                onProgress("Rearming reminders...")
                runCatching { com.openthinking.blankassistant.reminder.Reminders.rearm(context) }
                    .onFailure { Timber.e(it, "Could not rearm reminders") }

                RestoreReport(restored = restoredCount, skipped = skippedCount)
            } finally {
                com.openthinking.blankassistant.work.ProcessJob.paused = false
                runCatching { com.openthinking.blankassistant.work.ProcessJob.schedule(context) } // whatever the backup had no text for
            }
        }
    }

    /** Copies the current zip entry to a temp file, runs [block] on it, then deletes it. */
    private fun withTemp(context: Context, input: InputStream, block: (File) -> Unit) {
        val temp = File.createTempFile("restore-", ".tmp", context.cacheDir)
        try {
            temp.outputStream().use { input.copyTo(it) }
            block(temp)
        } finally {
            temp.delete()
        }
    }

    private fun sameContent(context: Context, temp: File, uri: Uri, size: Long): Boolean {
        if (temp.length() != size) return false
        val local = runCatching { context.contentResolver.openInputStream(uri)?.use(::sha256) }.getOrNull() ?: return false
        return temp.inputStream().use(::sha256).contentEquals(local)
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

    private fun buildMetaJson(context: Context): String {
        fun mapToJson(map: Map<String, *>): JSONObject {
            val obj = JSONObject()
            for ((k, v) in map) {
                val item = JSONObject()
                when (v) {
                    is Boolean -> { item.put("t", "boolean"); item.put("v", v) }
                    is Int -> { item.put("t", "int"); item.put("v", v) }
                    is Long -> { item.put("t", "long"); item.put("v", v) }
                    is Float -> { item.put("t", "float"); item.put("v", v.toDouble()) }
                    is String -> { item.put("t", "string"); item.put("v", v) }
                    is Set<*> -> {
                        item.put("t", "string_set")
                        item.put("v", JSONArray().apply { v.forEach { if (it is String) put(it) } })
                    }
                }
                obj.put(k, item)
            }
            return obj
        }

        return JSONObject()
            .put("version", 1)
            .put("memory_meta", mapToJson(MemoryMeta(context).exportLegacyMap()))
            .put("app", mapToJson(AppSettings.prefs(context).all))
            .toString()
    }

    private fun restoreMeta(context: Context, metaJson: String, baseRemap: Map<String, String>, vaultTargets: Set<String>) {
        val root = JSONObject(metaJson)

        root.optJSONObject("memory_meta")?.let { obj ->
            // Backups keep the old "<prefix>:<base>" prefs keys. Decode them, then merge into the db.
            val legacy = HashMap<String, Any?>()
            for (rawKey in obj.keys()) {
                val entry = obj.optJSONObject(rawKey) ?: continue
                val colon = rawKey.indexOf(':')
                if (colon == -1) continue
                // Only metadata for memories that are actually here now.
                val base = baseRemap[rawKey.substring(colon + 1)] ?: continue
                // The vault flag follows where the files landed: a backup's vaulted memory that matched a public one here stays public.
                if (rawKey.startsWith("vlt:") && base !in vaultTargets) continue
                legacy[rawKey.substring(0, colon + 1) + base] = when (entry.optString("t")) {
                    "boolean" -> entry.optBoolean("v")
                    "long" -> entry.optLong("v")
                    "string" -> entry.optString("v")
                    "string_set" -> entry.optJSONArray("v")?.let { arr -> (0 until arr.length()).mapTo(mutableSetOf()) { arr.getString(it) } }
                    else -> continue
                }
            }
            MemoryMeta(context).mergeLegacy(legacy)
        }

        root.optJSONObject("app")?.let { obj ->
            val prefs = AppSettings.prefs(context)
            val editor = prefs.edit()
            for (key in obj.keys()) {
                if (key == KEY_LAST_BACKUP) continue
                mergePrefEntry(prefs, editor, key, obj.optJSONObject(key) ?: continue)
            }
            editor.apply()
        }
    }

    /** Local values win. String sets (ticked to-dos) are merged instead. */
    private fun mergePrefEntry(prefs: SharedPreferences, editor: SharedPreferences.Editor, key: String, entry: JSONObject) {
        val type = entry.optString("t")
        if (type == "string_set") {
            val arr = entry.optJSONArray("v") ?: return
            val set = (0 until arr.length()).mapTo(mutableSetOf()) { arr.getString(it) }
            prefs.getStringSet(key, null)?.let { set.addAll(it) }
            editor.putStringSet(key, set)
            return
        }
        if (prefs.contains(key)) return
        when (type) {
            "boolean" -> editor.putBoolean(key, entry.optBoolean("v"))
            "int" -> editor.putInt(key, entry.optInt("v"))
            "long" -> editor.putLong(key, entry.optLong("v"))
            "float" -> editor.putFloat(key, entry.optDouble("v").toFloat())
            "string" -> editor.putString(key, entry.optString("v"))
        }
    }
}
