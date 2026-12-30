package io.github.serabin1.tydl.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import io.github.serabin1.tydl.domain.TydlDay
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.domain.obsidian.DailyNoteNames
import io.github.serabin1.tydl.domain.obsidian.DailyNoteVault
import io.github.serabin1.tydl.domain.obsidian.NoteMutations
import io.github.serabin1.tydl.domain.obsidian.ReflectionNotes
import io.github.serabin1.tydl.log.TydlLog
import java.io.FileNotFoundException
import java.time.LocalDateTime

/**
 * Reads and writes Tydl's Obsidian daily notes through the Storage Access Framework. The vault
 * folder is picked once by the user and remembered as a content URI; before that, or when the
 * vault is missing/unreadable, the guard falls back to the plain free-text prompt.
 *
 * Uses [DocumentsContract] directly (no `DocumentFile` wrapper): child document URIs are built
 * from the tree's document id so a read opens the note without listing its parent directory.
 */
class ObsidianVault(
    private val context: Context,
) : DailyNoteVault {
    private val settingsStore = TydlSettingsStore(context)
    private val settings get() = settingsStore.load()
    private val resolver get() = context.contentResolver

    override fun isConfigured(): Boolean = settings.vaultUri != null

    fun hasToday(): Boolean = todayDocumentUri()?.let { documentExists(it) } == true

    fun readToday(): String? = todayDocumentUri()?.let { readDocument(it) }

    fun writeToday(content: String): Boolean {
        val uri = todayDocumentUri() ?: return false
        return writeDocument(uri, content)
    }

    override fun writeNote(
        name: String,
        content: String,
    ): Boolean {
        val uri = documentUri(name) ?: return false
        return writeDocument(uri, content)
    }

    override fun deleteNote(name: String): Boolean {
        val uri = documentUri(name) ?: return false
        return try {
            DocumentsContract.deleteDocument(resolver, uri)
        } catch (e: FileNotFoundException) {
            false
        } catch (e: SecurityException) {
            TydlLog.w(LogTag.VAULT, "deleteNote failed: ${e.message}")
            false
        }
    }

    /** Ensures [name] exists with the template contents. Idempotent: an existing file is untouched. */
    override fun createFromTemplate(name: String): Boolean {
        val targetUri = documentUri(name)
        if (targetUri != null && documentExists(targetUri)) return true
        val templateContent =
            readTemplate() ?: run {
                TydlLog.w(LogTag.VAULT, "createFromTemplate: no template selected for $name")
                return false
            }
        val treeUri =
            treeUri() ?: run {
                TydlLog.w(LogTag.VAULT, "createFromTemplate: vault folder unavailable")
                return false
            }
        val treeDocId =
            treeDocumentId() ?: run {
                TydlLog.w(LogTag.VAULT, "createFromTemplate: vault folder unavailable")
                return false
            }
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val created =
            try {
                DocumentsContract.createDocument(resolver, parentUri, "text/markdown", name)
            } catch (e: Exception) {
                TydlLog.w(LogTag.VAULT, "createFromTemplate: SAF refused to create $name", e)
                null
            } ?: run {
                TydlLog.w(LogTag.VAULT, "createFromTemplate: SAF refused to create $name")
                return false
            }
        if (!isExpectedChild(treeDocId, created, name)) {
            TydlLog.w(LogTag.VAULT, "createFromTemplate: SAF renamed $name, deleting stray")
            runCatching { DocumentsContract.deleteDocument(resolver, created) }
            return targetUri != null && documentExists(targetUri)
        }
        val written = writeDocument(created, templateContent)
        TydlLog.i(LogTag.VAULT, "createFromTemplate: created=$name written=$written")
        return written
    }

    fun readTemplate(): String? {
        val templateUri = settings.templateUri?.toUri() ?: return null
        return readDocument(templateUri)
    }

    private fun writeDocument(
        uri: Uri,
        content: String,
    ): Boolean {
        return try {
            resolver.openOutputStream(uri, "wt")?.use { stream ->
                stream.write(content.toByteArray(Charsets.UTF_8))
            } ?: return false
            true
        } catch (e: FileNotFoundException) {
            false
        } catch (e: SecurityException) {
            TydlLog.w(LogTag.VAULT, "writeDocument failed: ${e.message}")
            false
        }
    }

    private fun readDocument(uri: Uri): String? =
        try {
            resolver.openInputStream(uri)?.use { stream ->
                String(stream.readBytes(), Charsets.UTF_8)
            }
        } catch (e: FileNotFoundException) {
            null
        } catch (e: SecurityException) {
            TydlLog.w(LogTag.VAULT, "readDocument failed: ${e.message}")
            null
        }

    /** The user-configured daily-note filename pattern, e.g. DD-MM-YYYY. */
    override fun filenameFormat(): String = settings.filenameFormat

    override fun listNoteNames(): List<String> = queryChildren().map { it.first }

    override fun readNote(name: String): String? {
        val uri = documentUri(name) ?: return null
        return readDocument(uri)
    }

    /** The content of the most recent daily note strictly before [beforeName], by date. */
    fun latestNoteBefore(beforeName: String): String? {
        val children = queryChildren()
        val latestName =
            DailyNoteNames.latestEarlierDailyNote(
                children.map { it.first },
                beforeName,
                settings.filenameFormat,
            ) ?: return null
        val uri =
            children.firstOrNull { it.first == latestName }?.second
                ?: documentUri(latestName)
        return uri?.let { readDocument(it) }
    }

    /**
     * Checks the picked task off in today's note: `- [ ]` becomes `- [x]` on that exact line, in
     * place, via the pure flip and a write-verify style overwrite.
     */
    fun completeTask(taskText: String): Boolean {
        if (!isConfigured()) return false
        val content = readToday() ?: return false
        val updated = NoteMutations.withTaskChecked(content, taskText)
        if (updated == content) return false
        return writeToday(updated)
    }

    /** Writes or removes the inline reminder token on a pending task line in today's note. */
    fun setTaskReminder(
        taskText: String,
        reminder: LocalDateTime?,
    ): Boolean {
        if (!isConfigured()) return false
        val content = readToday() ?: return false
        val updated = NoteMutations.withTaskReminder(content, taskText, reminder)
        if (updated == content) return false
        return writeToday(updated)
    }

    /** Adds a task to today's BACKLOG slot, e.g. a reason marked as a task in R&T. */
    fun addTask(text: String): Boolean {
        if (!isConfigured()) return false
        val content = readToday() ?: return false
        val updated = NoteMutations.withTaskAdded(content, text)
        if (updated == content) return false
        return writeToday(updated)
    }

    /** Appends the how-it-went reflection, below any earlier reflection, above the closing quote. */
    fun appendReflection(note: String): Boolean {
        if (!isConfigured()) return false
        val content = readToday() ?: return false
        return writeToday(ReflectionNotes.withReflection(content, note))
    }

    /** Appends the session start header `- HH:MM → reason` to today's REFLECTION slot. */
    fun appendSessionStarted(header: String): Boolean {
        if (!isConfigured()) return false
        val content = readToday() ?: return false
        return writeToday(ReflectionNotes.withSessionStarted(content, header))
    }

    /** Nests an extension bullet under its session header in today's REFLECTION slot. */
    fun appendExtension(
        header: String,
        bullet: String,
    ): Boolean {
        if (!isConfigured()) return false
        val content = readToday() ?: return false
        return writeToday(ReflectionNotes.withExtension(content, header, bullet))
    }

    /** Nests a pause bullet under its session header in today's REFLECTION slot. */
    fun appendPause(
        header: String,
        bullet: String,
    ): Boolean {
        if (!isConfigured()) return false
        val content = readToday() ?: return false
        val updated = ReflectionNotes.withPause(content, header, bullet)
        if (updated == content) return false
        return writeToday(updated)
    }

    /** Rewrites a session's start header to its start→end total and nests the done text beneath it. */
    fun appendSessionDone(
        startedHeader: String,
        endedHeader: String,
        doneBullet: String,
        rateMarker: String? = null,
    ): Boolean {
        if (!isConfigured()) return false
        val content = readToday() ?: return false
        return writeToday(
            ReflectionNotes.withSessionDone(
                content,
                startedHeader,
                endedHeader,
                doneBullet,
                rateMarker,
            ),
        )
    }

    fun todayFileName(now: LocalDateTime = LocalDateTime.now()): String {
        val current = settings
        return DailyNoteNames.dailyNoteName(
            current.filenameFormat,
            TydlDay.of(now, current.rolloverHour),
        )
    }

    override fun noteNameFor(now: LocalDateTime): String = todayFileName(now)

    private fun treeUri(): Uri? = settings.vaultUri?.toUri()

    private fun treeDocumentId(): String? {
        val uri = treeUri() ?: return null
        return try {
            DocumentsContract.getTreeDocumentId(uri)
        } catch (e: Exception) {
            null
        }
    }

    private fun documentUri(name: String): Uri? {
        val treeUri = treeUri() ?: return null
        val treeDocId = treeDocumentId() ?: return null
        val childId = childDocumentId(treeDocId, name)
        return try {
            DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
        } catch (e: Exception) {
            null
        }
    }

    private fun todayDocumentUri(): Uri? = documentUri(todayFileName())

    private fun documentExists(uri: Uri): Boolean =
        try {
            resolver
                .query(
                    uri,
                    arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                    null,
                    null,
                    null,
                )?.use { it.moveToFirst() } ?: false
        } catch (e: Exception) {
            false
        }

    /** Direct children of the vault tree as (display name, document URI), files only. */
    private fun queryChildren(): List<Pair<String, Uri>> {
        val treeUri = treeUri() ?: return emptyList()
        val treeDocId = treeDocumentId() ?: return emptyList()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        val projection =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
        return try {
            resolver
                .query(childrenUri, projection, null, null, null)
                ?.use { cursor ->
                    val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val results = mutableListOf<Pair<String, Uri>>()
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(idCol) ?: continue
                        val name = cursor.getString(nameCol) ?: continue
                        if (cursor.getString(mimeCol) == DocumentsContract.Document.MIME_TYPE_DIR) continue
                        results += name to DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                    }
                    results
                }.orEmpty()
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun childDocumentId(
        parentDocumentId: String,
        name: String,
    ): String = if (parentDocumentId.endsWith("/")) parentDocumentId + name else "$parentDocumentId/$name"

    private fun isExpectedChild(
        treeDocId: String,
        createdUri: Uri,
        name: String,
    ): Boolean =
        runCatching { DocumentsContract.getDocumentId(createdUri) }.getOrNull() ==
            childDocumentId(treeDocId, name)
}
