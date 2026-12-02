package com.gptremote.mitv.wifi

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale

/**
 * Manages the user's chosen download destination folder (default: Downloads/GptRemote, or any
 * Storage Access Framework tree URI picked by the user).
 */
object DownloadLocationManager {

    private const val PREFS = "gpt_download_location"
    private const val KEY_TREE_URI = "tree_uri"
    private const val KEY_LABEL = "display_label"
    private const val DEFAULT_LABEL = "Downloads/GptRemote"
    private const val BUF_SIZE = 2 * 1024 * 1024

    private val _locationLabel = MutableStateFlow(DEFAULT_LABEL)
    val locationLabel: StateFlow<String> = _locationLabel.asStateFlow()

    private val _treeUriString = MutableStateFlow<String?>(null)
    val treeUriString: StateFlow<String?> = _treeUriString.asStateFlow()

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val uri = prefs.getString(KEY_TREE_URI, null)?.takeIf { it.isNotBlank() }
        val label = prefs.getString(KEY_LABEL, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_LABEL
        _treeUriString.value = uri
        _locationLabel.value = if (uri != null) label else DEFAULT_LABEL
    }

    fun getDisplayLabel(context: Context): String {
        init(context)
        return _locationLabel.value
    }

    fun setCustomFolderUri(context: Context, uri: Uri): String {
        val app = context.applicationContext
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            app.contentResolver.takePersistableUriPermission(uri, flags)
        }
        val label = formatTreeUriLabel(uri)
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_TREE_URI, uri.toString())
            .putString(KEY_LABEL, label)
            .apply()
        _treeUriString.value = uri.toString()
        _locationLabel.value = label
        return label
    }

    fun resetToDefault(context: Context) {
        val app = context.applicationContext
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_TREE_URI)
            .remove(KEY_LABEL)
            .apply()
        _treeUriString.value = null
        _locationLabel.value = DEFAULT_LABEL
    }

    private fun formatTreeUriLabel(uri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull().orEmpty()
        if (docId.isNotBlank()) {
            val parts = docId.split(':', limit = 2)
            val vol = parts.getOrNull(0).orEmpty()
            val path = parts.getOrNull(1).orEmpty().trim('/')
            return when {
                vol.equals("primary", ignoreCase = true) && path.isEmpty() -> "Internal Storage"
                vol.equals("primary", ignoreCase = true) -> path
                path.isEmpty() -> vol
                else -> "$vol/$path"
            }
        }
        return uri.lastPathSegment ?: DEFAULT_LABEL
    }

    private fun guessMime(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext == "apk") return "application/vnd.android.package-archive"
        if (ext.isNotBlank()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
        }
        return "application/octet-stream"
    }

    fun saveStream(
        context: Context,
        fileName: String,
        input: InputStream,
        onProgress: (Long) -> Unit = {}
    ): Uri? {
        val app = context.applicationContext
        init(app)
        val treeStr = _treeUriString.value
        val buf = ByteArray(BUF_SIZE)
        var done = 0L

        if (!treeStr.isNullOrBlank()) {
            val treeUri = runCatching { Uri.parse(treeStr) }.getOrNull()
            if (treeUri != null) {
                val created = runCatching {
                    val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
                        treeUri,
                        DocumentsContract.getTreeDocumentId(treeUri)
                    )
                    DocumentsContract.createDocument(
                        app.contentResolver,
                        parentDocUri,
                        guessMime(fileName),
                        fileName
                    )
                }.getOrNull()
                if (created != null) {
                    app.contentResolver.openOutputStream(created)?.use { out ->
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            done += n
                            onProgress(done)
                        }
                    }
                    return created
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/GptRemote")
            }
            val resolver = app.contentResolver
            val outUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create Download entry")
            resolver.openOutputStream(outUri)?.use { out ->
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    done += n
                    onProgress(done)
                }
            }
            return outUri
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "GptRemote"
            ).apply { mkdirs() }
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { out ->
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    done += n
                    onProgress(done)
                }
            }
            return runCatching {
                FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", outFile)
            }.getOrNull()
        }
    }

    fun savePartFile(context: Context, fileName: String, partFile: File): String? {
        val app = context.applicationContext
        init(app)
        val treeStr = _treeUriString.value
        val buf = ByteArray(BUF_SIZE)

        if (!treeStr.isNullOrBlank()) {
            val treeUri = runCatching { Uri.parse(treeStr) }.getOrNull()
            if (treeUri != null) {
                val created = runCatching {
                    val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
                        treeUri,
                        DocumentsContract.getTreeDocumentId(treeUri)
                    )
                    DocumentsContract.createDocument(
                        app.contentResolver,
                        parentDocUri,
                        guessMime(fileName),
                        fileName
                    )
                }.getOrNull()
                if (created != null) {
                    partFile.inputStream().use { inp ->
                        app.contentResolver.openOutputStream(created)?.use { out ->
                            while (true) {
                                val n = inp.read(buf)
                                if (n <= 0) break
                                out.write(buf, 0, n)
                            }
                        }
                    }
                    return created.toString()
                }
            }
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/GptRemote")
            }
            val resolver = app.contentResolver
            val outUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create Download entry")
            partFile.inputStream().use { inp ->
                resolver.openOutputStream(outUri)?.use { out ->
                    while (true) {
                        val n = inp.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                    }
                }
            }
            outUri.toString()
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "GptRemote"
            ).apply { mkdirs() }
            val outFile = File(dir, fileName)
            if (!partFile.renameTo(outFile)) {
                partFile.inputStream().use { inp ->
                    FileOutputStream(outFile).use { out ->
                        while (true) {
                            val n = inp.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                        }
                    }
                }
            }
            runCatching {
                FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", outFile).toString()
            }.getOrNull()
        }
    }
}
