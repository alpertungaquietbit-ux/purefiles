package com.quietbit.purefiles.domain.util

import com.quietbit.purefiles.domain.model.FileItem
import com.quietbit.purefiles.domain.model.FileSortField
import com.quietbit.purefiles.domain.model.SortOrder
import java.util.Locale

object FileSorter {

    fun filterAndSort(
        items: List<FileItem>,
        sortField: FileSortField,
        sortOrder: SortOrder,
        showHidden: Boolean,
        searchQuery: String = ""
    ): List<FileItem> {
        val trimmedQuery = searchQuery.trim().lowercase(Locale.ROOT)

        val filtered = items.asSequence()
            .filter { showHidden || !it.isHidden }
            .filter { trimmedQuery.isEmpty() || it.name.lowercase(Locale.ROOT).contains(trimmedQuery) }
            .toList()

        val fieldComparator = when (sortField) {
            FileSortField.NAME -> compareBy<FileItem> { it.name.lowercase(Locale.ROOT) }
            FileSortField.DATE -> compareBy<FileItem> { it.lastModified }
                .thenBy { it.name.lowercase(Locale.ROOT) }
            FileSortField.SIZE -> compareBy<FileItem> { it.sizeBytes }
                .thenBy { it.name.lowercase(Locale.ROOT) }
            FileSortField.TYPE -> compareBy<FileItem> { it.extension.lowercase(Locale.ROOT) }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        }

        val directedComparator = if (sortOrder == SortOrder.ASCENDING) {
            fieldComparator
        } else {
            fieldComparator.reversed()
        }

        // Directories always appear before regular files
        val combinedComparator = compareByDescending<FileItem> { it.isDirectory }
            .then(directedComparator)

        return filtered.sortedWith(combinedComparator)
    }
}
