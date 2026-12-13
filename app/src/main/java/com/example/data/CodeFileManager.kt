package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.example.engine.CodeLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

data class OpenedCodeFile(
    val uriString: String,
    val fileName: String,
    val language: CodeLanguage,
    val content: String
)

/**
 * Zero-permission Storage Access Framework (SAF) & Intent URI reader/writer
 * for .cpp, .java, and .py source files.
 */
object CodeFileManager {

    private val cppExtensions = setOf("cpp", "cc", "cxx", "c", "hpp", "hh", "hxx", "h")
    private val javaExtensions = setOf("java")
    private val pythonExtensions = setOf("py", "pyw")

    fun detectLanguage(fileName: String, mimeType: String? = null): CodeLanguage? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        when (ext) {
            in cppExtensions -> return CodeLanguage.CPP
            in javaExtensions -> return CodeLanguage.JAVA
            in pythonExtensions -> return CodeLanguage.PYTHON
        }
        val mime = mimeType?.lowercase().orEmpty()
        return when {
            mime.contains("c++") || mime.contains("csrc") || mime.contains("chdr") -> CodeLanguage.CPP
            mime.contains("java") -> CodeLanguage.JAVA
            mime.contains("python") -> CodeLanguage.PYTHON
            else -> null
        }
    }

    fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val colIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (colIdx >= 0) {
                        val name = cursor.getString(colIdx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        val rawSegment = uri.lastPathSegment.orEmpty()
        return rawSegment.substringAfterLast('/').substringAfterLast(':').ifBlank { "untitled.cpp" }
    }

    suspend fun readCodeFile(context: Context, uri: Uri): Result<OpenedCodeFile> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = resolveDisplayName(context, uri)
            val mimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            val language = detectLanguage(fileName, mimeType)
                ?: throw IllegalArgumentException("Unsupported file '$fileName'. Choose a .cpp, .java, or .py file.")

            // Persist access permissions when granted by Storage Access Framework
            val persistFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, persistFlags)
            }.onFailure {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }

            val rawText = context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
            } ?: throw IllegalStateException("Could not read '$fileName'.")

            // Normalize Windows/Mac line endings to \n for clean editor & parser handling
            val normalized = rawText.replace("\r\n", "\n").replace('\r', '\n')

            OpenedCodeFile(
                uriString = uri.toString(),
                fileName = fileName,
                language = language,
                content = normalized
            )
        }
    }

    suspend fun saveCodeFile(context: Context, uriString: String, content: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(uriString)
                val out = context.contentResolver.openOutputStream(uri, "wt")
                    ?: context.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("File is read-only or unavailable.")
                out.use { stream ->
                    stream.write(content.toByteArray(Charsets.UTF_8))
                    stream.flush()
                }
            }
        }

    suspend fun saveNewCodeFile(context: Context, uri: Uri, content: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val persistFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, persistFlags)
                }
                val out = context.contentResolver.openOutputStream(uri, "wt")
                    ?: context.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Could not write to selected location.")
                out.use { stream ->
                    stream.write(content.toByteArray(Charsets.UTF_8))
                    stream.flush()
                }
                resolveDisplayName(context, uri)
            }
        }
}
