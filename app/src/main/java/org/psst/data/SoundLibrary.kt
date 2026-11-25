package org.psst.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.psst.domain.SoundKind
import org.psst.domain.SoundSpec
import org.psst.domain.StorageMode
import java.io.File
import java.util.UUID

class SoundLibrary(private val context: Context) {
    private val soundDirectory: File
        get() = File(context.filesDir, "alarm-sounds").apply { mkdirs() }

    fun persist(uri: Uri, flags: Int) {
        val readPermission = flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
        val persistable = flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
        if (readPermission != 0 && persistable != 0) {
            context.contentResolver.takePersistableUriPermission(uri, readPermission)
        }
    }

    fun displayName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index)
            }
        }
        return uri.lastPathSegment ?: "Selected audio"
    }

    fun size(uri: Uri): Long {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index >= 0 && !cursor.isNull(index)) return cursor.getLong(index)
            }
        }
        return 0
    }

    suspend fun import(uri: Uri, label: String, copy: Boolean): SoundSpec = withContext(Dispatchers.IO) {
        if (!copy) {
            return@withContext SoundSpec(
                kind = SoundKind.USER_FILE,
                ref = uri.toString(),
                label = label,
                storageMode = StorageMode.LINK,
                sourceUri = uri.toString(),
            )
        }
        val extension = label.substringAfterLast('.', "audio").take(8)
        val file = File(soundDirectory, "${UUID.randomUUID()}.$extension")
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Cannot read selected audio")
        SoundSpec(
            kind = SoundKind.USER_FILE,
            ref = file.name,
            label = label,
            storageMode = StorageMode.COPY,
            sourceUri = uri.toString(),
        )
    }

    fun uriFor(spec: SoundSpec): Uri? = when (spec.kind) {
        SoundKind.BUNDLED -> {
            val resourceId = context.resources.getIdentifier(spec.ref, "raw", context.packageName)
            if (resourceId == 0) null else Uri.parse("android.resource://${context.packageName}/$resourceId")
        }
        SoundKind.SYSTEM -> Uri.parse(spec.ref)
        SoundKind.USER_FILE -> when (spec.storageMode) {
            StorageMode.COPY -> Uri.fromFile(File(soundDirectory, spec.ref))
            StorageMode.LINK -> Uri.parse(spec.ref)
        }
        SoundKind.SPOKEN -> null
    }

    fun isAvailable(spec: SoundSpec): Boolean = when (spec.kind) {
        SoundKind.BUNDLED -> context.resources.getIdentifier(spec.ref, "raw", context.packageName) != 0
        SoundKind.SYSTEM -> spec.ref.isNotBlank()
        SoundKind.USER_FILE -> when (spec.storageMode) {
            StorageMode.COPY -> File(soundDirectory, spec.ref).exists()
            StorageMode.LINK -> {
                val uri = Uri.parse(spec.ref)
                context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
            }
        }
        SoundKind.SPOKEN -> true
    }

    suspend fun deleteUnused(activeSpecs: List<SoundSpec>) = withContext(Dispatchers.IO) {
        val active = activeSpecs.filter { it.kind == SoundKind.USER_FILE && it.storageMode == StorageMode.COPY }.map { it.ref }.toSet()
        soundDirectory.listFiles()?.forEach { file ->
            if (file.name !in active) file.delete()
        }
    }
}
