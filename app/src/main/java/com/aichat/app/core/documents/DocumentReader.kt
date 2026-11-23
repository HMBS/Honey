package com.aichat.app.core.documents

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.aichat.app.domain.model.ChatAttachment
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Raised when the picked file cannot be turned into text the model can read. */
class UnsupportedDocumentException(message: String) : Exception(message)

/**
 * Turns a user-picked document into plain text. Text files are read directly;
 * PDFs are parsed with PdfBox. Scanned PDFs without a text layer are reported
 * as unsupported rather than sent as empty context.
 */
class DocumentReader(private val context: Context) {

    private val resourceLoaderReady = lazy {
        PDFBoxResourceLoader.init(context.applicationContext)
    }

    suspend fun read(uri: Uri): Result<ChatAttachment> = withContext(Dispatchers.IO) {
        try {
            Result.success(readInternal(uri))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            Result.failure(failure)
        }
    }

    private fun readInternal(uri: Uri): ChatAttachment {
        val resolver = context.contentResolver
        val name = displayName(resolver, uri)
        val size = sizeBytes(resolver, uri)
        if (size > MAX_BYTES) {
            throw UnsupportedDocumentException(
                "\"$name\" is too large. Attach a document smaller than ${MAX_BYTES / 1_048_576} MB.",
            )
        }
        val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() } ?: guessMimeType(name)
        val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)

        val text = when {
            mime == MIME_PDF || extension == "pdf" -> readPdf(resolver, uri)
            isTextLike(mime, extension) -> readText(resolver, uri)
            else -> throw UnsupportedDocumentException(
                "\"$name\" is not a supported document. Attach a PDF or a text-based file.",
            )
        }.trim()

        if (text.isBlank()) {
            throw UnsupportedDocumentException(
                "No readable text was found in \"$name\". Scanned PDFs are not supported.",
            )
        }

        val truncated = text.length > MAX_CHARACTERS
        return ChatAttachment(
            name = name,
            mimeType = mime,
            sizeBytes = size,
            text = if (truncated) text.take(MAX_CHARACTERS) else text,
            truncated = truncated,
        )
    }

    private fun readPdf(resolver: ContentResolver, uri: Uri): String {
        resourceLoaderReady.value
        return resolver.openInputStream(uri)?.use { input ->
            PDDocument.load(input).use { document ->
                if (document.isEncrypted) {
                    throw UnsupportedDocumentException("Password-protected PDFs are not supported.")
                }
                PDFTextStripper().apply { sortByPosition = true }.getText(document)
            }
        } ?: throw IOException("The document could not be opened.")
    }

    private fun readText(resolver: ContentResolver, uri: Uri): String =
        resolver.openInputStream(uri)?.use(::readAtMost) ?: throw IOException("The document could not be opened.")

    /** Reads a bounded prefix so a huge file cannot exhaust memory. */
    private fun readAtMost(input: InputStream): String {
        val reader = input.bufferedReader()
        val buffer = CharArray(8_192)
        val builder = StringBuilder()
        while (builder.length <= MAX_CHARACTERS) {
            val read = reader.read(buffer)
            if (read < 0) break
            builder.append(buffer, 0, read)
        }
        return builder.toString().removePrefix("\uFEFF")
    }

    private fun displayName(resolver: ContentResolver, uri: Uri): String {
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) {
                        cursor.getString(index)?.takeIf { it.isNotBlank() }?.let { return it }
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "Document"
    }

    private fun sizeBytes(resolver: ContentResolver, uri: Uri): Long {
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (index >= 0 && !cursor.isNull(index)) return cursor.getLong(index)
                }
            }
        }
        return 0L
    }

    private fun isTextLike(mime: String, extension: String): Boolean =
        mime.startsWith("text/") ||
            mime in TextMimeTypes ||
            extension in TextExtensions

    private fun guessMimeType(name: String): String = when (name.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "pdf" -> MIME_PDF
        "json" -> "application/json"
        "xml" -> "application/xml"
        "yaml", "yml" -> "application/yaml"
        "csv" -> "text/csv"
        "md", "markdown" -> "text/markdown"
        "html", "htm" -> "text/html"
        else -> "text/plain"
    }

    companion object {
        /** Roughly 8K tokens, small enough to fit a single message in most contexts. */
        const val MAX_CHARACTERS = 30_000

        private const val MAX_BYTES = 25L * 1_048_576L

        private const val MIME_PDF = "application/pdf"

        private val TextMimeTypes = setOf(
            "application/json",
            "application/xml",
            "application/yaml",
            "application/x-yaml",
            "application/javascript",
            "application/x-javascript",
            "application/sql",
        )

        private val TextExtensions = setOf(
            "txt", "text", "md", "markdown", "csv", "tsv", "json", "jsonl", "xml", "yaml", "yml",
            "html", "htm", "log", "ini", "toml", "properties", "conf", "cfg", "sql", "graphql",
            "kt", "kts", "java", "py", "js", "jsx", "ts", "tsx", "c", "h", "cpp", "hpp", "cc",
            "cs", "go", "rs", "rb", "php", "swift", "sh", "bash", "zsh", "gradle", "tex", "r",
            "dart", "lua", "pl", "scala", "vue", "svelte",
        )
    }
}

/** Compact, locale-stable size label for the attachment chip. */
fun formatDocumentSize(bytes: Long): String = when {
    bytes <= 0L -> "Document"
    bytes < 1_024L -> "$bytes B"
    bytes < 1_048_576L -> String.format(Locale.US, "%.0f KB", bytes / 1_024.0)
    else -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
}
