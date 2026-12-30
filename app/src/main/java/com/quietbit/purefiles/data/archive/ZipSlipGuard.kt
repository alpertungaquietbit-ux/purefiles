package com.quietbit.purefiles.data.archive

import com.quietbit.purefiles.domain.model.ZipSlipException
import java.io.File

object ZipSlipGuard {

    /**
     * Resolves [entryName] safely inside [destinationDir] using canonical path validation.
     * Throws [ZipSlipException] if the archive entry attempts path traversal (e.g. "../", absolute path, or symlink escape).
     */
    fun resolveSafeDestination(destinationDir: File, entryName: String): File {
        if (entryName.isBlank() || entryName.contains('\u0000')) {
            throw ZipSlipException(entryName)
        }
        val sanitizedRelative = entryName.replace('\\', '/').trimStart('/')
        if (sanitizedRelative.isBlank()) {
            throw ZipSlipException(entryName)
        }
        // Reject explicit traversal segments immediately even before canonical resolution
        val segments = sanitizedRelative.split('/')
        if (segments.any { it == ".." }) {
            throw ZipSlipException(entryName)
        }

        val canonicalBase = destinationDir.canonicalFile
        val candidate = File(canonicalBase, sanitizedRelative).canonicalFile
        val basePath = canonicalBase.path
        val candidatePath = candidate.path

        val isInsideBase = candidatePath == basePath ||
            candidatePath.startsWith(basePath + File.separator)

        if (!isInsideBase) {
            throw ZipSlipException(entryName)
        }
        return candidate
    }

    fun normalizeArchiveEntryPath(rawPath: String): String {
        return rawPath.replace('\\', '/').trim('/')
    }
}
