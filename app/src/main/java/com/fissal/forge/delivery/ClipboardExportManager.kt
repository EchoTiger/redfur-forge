package com.fissal.forge.delivery

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Copies processed media files directly onto the Android clipboard via content:// URIs
 * so users can paste straight into Discord, Messages, Telegram, or Email without browsing directories.
 */
class ClipboardExportManager(private val appContext: Context) {

    private val stagingDir: File
        get() = File(appContext.cacheDir, "clipboard_staging").apply { if (!exists()) mkdirs() }

    suspend fun copyFileToClipboard(
        sourceFile: File,
        label: String = sourceFile.name,
        jobId: String? = null
    ): Uri {
        val stagedFile = withContext(Dispatchers.IO) {
            pruneOldStagedFiles(keepRecent = MAX_RECENT_STAGED_FILES)
            val safeName = sanitizeSegment(sourceFile.name)
            val prefix = jobId?.takeIf { it.isNotBlank() }?.let { "job_${sanitizeSegment(it)}_" } ?: ""
            val target = File(stagingDir, "${prefix}${System.currentTimeMillis()}_$safeName")
            sourceFile.copyTo(target, overwrite = true)
            target
        }

        val authority = "${appContext.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(appContext, authority, stagedFile)

        withContext(Dispatchers.Main) {
            val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newUri(appContext.contentResolver, label, contentUri)
            clipboard.setPrimaryClip(clip)
        }
        return contentUri
    }

    fun removeStagedFilesForJob(jobId: String?, outputFileName: String? = null): Long {
        var freed = 0L
        val safeJobPrefix = jobId?.takeIf { it.isNotBlank() }?.let { "job_${sanitizeSegment(it)}_" }
        val safeFileSuffix = outputFileName?.takeIf { it.isNotBlank() }?.let { "_${sanitizeSegment(it)}" }
        if (safeJobPrefix == null && safeFileSuffix == null) return 0L

        stagingDir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val name = file.name
            val matchesJob = safeJobPrefix != null && name.startsWith(safeJobPrefix)
            val matchesFile = safeFileSuffix != null && name.endsWith(safeFileSuffix)
            if (matchesJob || matchesFile) {
                val len = file.length()
                if (file.delete()) freed += len
            }
        }
        return freed
    }

    fun pruneOrphanedStagedFiles(
        knownJobIds: Set<String> = emptySet(),
        knownOutputFileNames: Set<String> = emptySet(),
        maxAgeMs: Long = ORPHAN_STAGING_MAX_AGE_MS
    ): Long {
        var freed = 0L
        val safeKnownJobIds = knownJobIds.map { sanitizeSegment(it) }.toSet()
        val safeKnownSuffixes = knownOutputFileNames
            .filter { it.isNotBlank() }
            .map { "_${sanitizeSegment(it)}" }
            .toSet()
        val cutoffMs = System.currentTimeMillis() - maxAgeMs

        stagingDir.listFiles()?.forEach { entry ->
            if (entry.isDirectory) {
                runCatching { entry.deleteRecursively() }
                return@forEach
            }
            val name = entry.name
            val isStale = entry.lastModified() < cutoffMs
            val isOrphanedJobFile = if (name.startsWith("job_")) {
                val remainder = name.removePrefix("job_")
                val taggedJobId = remainder.substringBefore('_')
                taggedJobId.isBlank() || taggedJobId !in safeKnownJobIds
            } else {
                safeKnownSuffixes.isEmpty() || safeKnownSuffixes.none { name.endsWith(it) }
            }
            if (isStale || isOrphanedJobFile) {
                val len = entry.length()
                if (entry.delete()) freed += len
            }
        }
        pruneOldStagedFiles(keepRecent = MAX_RECENT_STAGED_FILES)
        return freed
    }

    fun clipboardCacheSizeBytes(): Long {
        return stagingDir.listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L
    }

    fun clearClipboardStaging() {
        stagingDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun pruneOldStagedFiles(keepRecent: Int) {
        val files = stagingDir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: return
        if (files.size > keepRecent) {
            files.drop(keepRecent).forEach { it.delete() }
        }
    }

    private fun sanitizeSegment(raw: String): String {
        return raw.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
    }

    companion object {
        private const val MAX_RECENT_STAGED_FILES = 6
        private const val ORPHAN_STAGING_MAX_AGE_MS = 24L * 60L * 60L * 1000L
    }
}
