package com.quietbit.purefiles.domain.util

import com.google.common.truth.Truth.assertThat
import com.quietbit.purefiles.domain.model.BatchRenameTemplate
import com.quietbit.purefiles.domain.model.FileCategory
import com.quietbit.purefiles.domain.model.FileItem
import com.quietbit.purefiles.domain.model.FileSortField
import com.quietbit.purefiles.domain.model.SortOrder
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

class BatchRenameAndFormattersTest {

    @Test
    fun `BatchRenameEngine applies prefix suffix find-replace numbering and preserves extensions`() {
        val items = listOf(
            sampleItem("IMG_101.jpg", size = 100L),
            sampleItem("IMG_102.jpg", size = 200L),
            sampleItem("backup_IMG.tar.gz", size = 300L)
        )
        val template = BatchRenameTemplate(
            prefix = "Trip_",
            suffix = "_HD",
            findText = "IMG",
            replaceText = "Photo",
            addNumbering = true,
            startNumber = 1,
            padWidth = 2
        )

        val renamed = BatchRenameEngine.previewRenames(items, template).map { it.second }
        assertThat(renamed).containsExactly(
            "Trip_Photo_101_HD_01.jpg",
            "Trip_Photo_102_HD_02.jpg",
            "Trip_backup_Photo_HD_03.tar.gz"
        ).inOrder()
    }

    @Test
    fun `BatchRenameEngine prevents duplicate collisions and sanitizes illegal characters`() {
        val items = listOf(
            sampleItem("a.txt"),
            sampleItem("b.txt")
        )
        val template = BatchRenameTemplate(
            prefix = "Report:2026/",
            findText = "a",
            replaceText = "b",
            addNumbering = false
        )

        val renamed = BatchRenameEngine.previewRenames(items, template).map { it.second }
        assertThat(renamed).containsExactly(
            "Report_2026_b.txt",
            "Report_2026_b_2.txt"
        ).inOrder()
    }

    @Test
    fun `FileFormatters formats byte sizes dates MIME types and categories accurately`() {
        assertThat(FileFormatters.formatFileSize(0L)).isEqualTo("0 B")
        assertThat(FileFormatters.formatFileSize(512L)).isEqualTo("512 B")
        assertThat(FileFormatters.formatFileSize(1536L)).isEqualTo("1.5 KB")
        assertThat(FileFormatters.formatFileSize(2L * 1024L * 1024L)).isEqualTo("2.0 MB")
        assertThat(FileFormatters.formatFileSize(3L * 1024L * 1024L * 1024L)).isEqualTo("3.0 GB")

        val oldTz = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            // 2026-01-15 12:30:00 UTC = 1768480200000L
            assertThat(FileFormatters.formatDateTime(1768480200000L, Locale.US))
                .isEqualTo("2026-01-15 12:30")
        } finally {
            TimeZone.setDefault(oldTz)
        }

        assertThat(FileFormatters.categorizeFileName("vacation.webp")).isEqualTo(FileCategory.IMAGES)
        assertThat(FileFormatters.categorizeFileName("clip.mkv")).isEqualTo(FileCategory.VIDEOS)
        assertThat(FileFormatters.categorizeFileName("song.flac")).isEqualTo(FileCategory.AUDIO)
        assertThat(FileFormatters.categorizeFileName("invoice.pdf")).isEqualTo(FileCategory.DOCUMENTS)
        assertThat(FileFormatters.categorizeFileName("purefiles.apk")).isEqualTo(FileCategory.APKS)
        assertThat(FileFormatters.categorizeFileName("archive.7z")).isEqualTo(FileCategory.ARCHIVES)
        assertThat(FileFormatters.detectMimeType("archive.7z")).isEqualTo("application/x-7z-compressed")
    }

    @Test
    fun `FileSorter places folders first filters hidden files and sorts by field and direction`() {
        val items = listOf(
            sampleItem("zeta.txt", size = 50L, isDir = false),
            sampleItem(".secret", size = 10L, isDir = false, isHidden = true),
            sampleItem("Docs", size = 0L, isDir = true),
            sampleItem("alpha.pdf", size = 500L, isDir = false)
        )

        val sortedByNameAsc = FileSorter.filterAndSort(
            items = items,
            sortField = FileSortField.NAME,
            sortOrder = SortOrder.ASCENDING,
            showHidden = false
        )
        assertThat(sortedByNameAsc.map { it.name })
            .containsExactly("Docs", "alpha.pdf", "zeta.txt")
            .inOrder()

        val sortedBySizeDescWithHidden = FileSorter.filterAndSort(
            items = items,
            sortField = FileSortField.SIZE,
            sortOrder = SortOrder.DESCENDING,
            showHidden = true
        )
        assertThat(sortedBySizeDescWithHidden.map { it.name })
            .containsExactly("Docs", "alpha.pdf", "zeta.txt", ".secret")
            .inOrder()
    }

    private fun sampleItem(
        name: String,
        size: Long = 100L,
        isDir: Boolean = false,
        isHidden: Boolean = false
    ) = FileItem(
        path = "/storage/emulated/0/$name",
        name = name,
        isDirectory = isDir,
        sizeBytes = size,
        lastModified = 1700000000000L,
        extension = FileFormatters.extractExtension(name),
        mimeType = FileFormatters.detectMimeType(name),
        isHidden = isHidden
    )
}
