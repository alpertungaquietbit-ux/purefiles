package com.quietbit.purefiles.domain.util

import com.quietbit.purefiles.domain.model.BatchRenameTemplate
import com.quietbit.purefiles.domain.model.FileItem
import java.util.Locale

object BatchRenameEngine {

    fun previewRenames(
        items: List<FileItem>,
        template: BatchRenameTemplate
    ): List<Pair<FileItem, String>> {
        val usedNames = mutableSetOf<String>()
        return items.mapIndexed { index, item ->
            val (baseName, extWithDot) = splitBaseAndExtension(item.name, item.isDirectory)
            val replacedBase = if (template.findText.isNotEmpty()) {
                baseName.replace(template.findText, template.replaceText)
            } else {
                baseName
            }

            val numberToken = if (template.addNumbering) {
                val seq = (template.startNumber + index).coerceAtLeast(0)
                val width = template.padWidth.coerceIn(1, 6)
                "_" + seq.toString().padStart(width, '0')
            } else {
                ""
            }

            var candidateBase = sanitizeFileName("${template.prefix}${replacedBase}${template.suffix}${numberToken}")
            if (candidateBase.isBlank()) {
                candidateBase = "file_${index + 1}"
            }

            var candidateFull = "$candidateBase$extWithDot"
            var collisionCounter = 2
            while (!usedNames.add(candidateFull.lowercase(Locale.ROOT))) {
                candidateFull = "${candidateBase}_$collisionCounter$extWithDot"
                collisionCounter++
            }
            item to candidateFull
        }
    }

    private fun splitBaseAndExtension(name: String, isDirectory: Boolean): Pair<String, String> {
        if (isDirectory) return name to ""
        if (name.lowercase(Locale.ROOT).endsWith(".tar.gz") && name.length > 7) {
            return name.dropLast(7) to name.takeLast(7)
        }
        val dotIndex = name.lastIndexOf('.')
        return if (dotIndex <= 0 || dotIndex == name.lastIndex) {
            name to ""
        } else {
            name.substring(0, dotIndex) to name.substring(dotIndex)
        }
    }

    fun sanitizeFileName(raw: String): String {
        return raw
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .trim()
    }
}
