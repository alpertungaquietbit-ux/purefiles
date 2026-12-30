package com.quietbit.purefiles.data.archive

import com.google.common.truth.Truth.assertThat
import com.quietbit.purefiles.domain.model.ArchiveCreateRequest
import com.quietbit.purefiles.domain.model.ArchiveFormat
import com.quietbit.purefiles.domain.model.ArchivePasswordRequiredException
import com.quietbit.purefiles.domain.model.CompressionLevel
import com.quietbit.purefiles.domain.model.InvalidArchivePasswordException
import com.quietbit.purefiles.domain.model.ZipSlipException
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArchiveEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val repository = ArchiveRepositoryImpl()

    @Test
    fun `create and extract standard ZIP archive including single file extraction`() = runTest {
        val srcDir = tempFolder.newFolder("source_docs")
        val noteFile = File(srcDir, "readme.txt").apply { writeText("Hello PureFiles ZIP!") }
        val subDir = File(srcDir, "nested").apply { mkdirs() }
        File(subDir, "config.json").writeText("""{"ads":false,"trackers":0}""")

        val zipFile = File(tempFolder.root, "bundle.zip")
        val createProgress = repository.createArchive(
            ArchiveCreateRequest(
                sourcePaths = listOf(srcDir.absolutePath),
                destinationArchivePath = zipFile.absolutePath,
                format = ArchiveFormat.ZIP,
                compressionLevel = CompressionLevel.NORMAL
            )
        ).last()

        assertThat(createProgress.isCompleted).isTrue()
        assertThat(zipFile.exists()).isTrue()

        val entries = repository.listArchiveEntries(zipFile.absolutePath).getOrThrow()
        assertThat(entries.map { it.name }).containsAtLeast("source_docs", "readme.txt", "nested", "config.json")

        // Single-file extraction without extracting the rest
        val singleOut = tempFolder.newFolder("single_out")
        val configEntryPath = entries.first { it.name == "config.json" }.entryPath
        repository.extractArchive(
            archivePath = zipFile.absolutePath,
            destinationDirPath = singleOut.absolutePath,
            selectedEntryPaths = setOf(configEntryPath)
        ).collect()

        val extractedConfig = File(singleOut, configEntryPath)
        val untouchedReadme = File(singleOut, entries.first { it.name == "readme.txt" }.entryPath)
        assertThat(extractedConfig.exists()).isTrue()
        assertThat(extractedConfig.readText()).contains("\"ads\":false")
        assertThat(untouchedReadme.exists()).isFalse()

        // Full extraction
        val fullOut = tempFolder.newFolder("full_out")
        repository.extractArchive(
            archivePath = zipFile.absolutePath,
            destinationDirPath = fullOut.absolutePath
        ).collect()
        assertThat(File(fullOut, "source_docs/readme.txt").readText()).isEqualTo(noteFile.readText())
    }

    @Test
    fun `create and extract AES-256 encrypted ZIP enforces password`() = runTest {
        val secretFile = tempFolder.newFile("vault.txt").apply {
            writeText("Strictly offline confidential notes")
        }
        val encryptedZip = File(tempFolder.root, "vault_aes256.zip")

        repository.createArchive(
            ArchiveCreateRequest(
                sourcePaths = listOf(secretFile.absolutePath),
                destinationArchivePath = encryptedZip.absolutePath,
                format = ArchiveFormat.ZIP,
                compressionLevel = CompressionLevel.FAST,
                password = "CorrectHorseBatteryStaple!"
            )
        ).collect()

        val entries = repository.listArchiveEntries(encryptedZip.absolutePath).getOrThrow()
        assertThat(entries).hasSize(1)
        assertThat(entries.first().isEncrypted).isTrue()

        val outDir = tempFolder.newFolder("decrypted_out")

        // 1. Missing password must fail with ArchivePasswordRequiredException
        val noPwdError = runCatching {
            repository.extractArchive(
                archivePath = encryptedZip.absolutePath,
                destinationDirPath = outDir.absolutePath,
                password = null
            ).collect()
        }.exceptionOrNull()
        assertThat(noPwdError).isInstanceOf(ArchivePasswordRequiredException::class.java)

        // 2. Wrong password must fail with InvalidArchivePasswordException
        val wrongPwdError = runCatching {
            repository.extractArchive(
                archivePath = encryptedZip.absolutePath,
                destinationDirPath = outDir.absolutePath,
                password = "WrongPassword123"
            ).collect()
        }.exceptionOrNull()
        assertThat(wrongPwdError).isInstanceOf(InvalidArchivePasswordException::class.java)

        // 3. Correct password succeeds
        repository.extractArchive(
            archivePath = encryptedZip.absolutePath,
            destinationDirPath = outDir.absolutePath,
            password = "CorrectHorseBatteryStaple!"
        ).collect()

        assertThat(File(outDir, "vault.txt").readText()).isEqualTo("Strictly offline confidential notes")
    }

    @Test
    fun `create and extract 7z archive preserves hierarchy and content`() = runTest {
        val folder = tempFolder.newFolder("sevenz_src")
        File(folder, "alpha.txt").writeText("7z LZMA2 compression test payload")
        val sub = File(folder, "sub").apply { mkdirs() }
        File(sub, "beta.csv").writeText("id,name\n1,PureFiles")

        val sevenZFile = File(tempFolder.root, "backup.7z")
        repository.createArchive(
            ArchiveCreateRequest(
                sourcePaths = listOf(folder.absolutePath),
                destinationArchivePath = sevenZFile.absolutePath,
                format = ArchiveFormat.SEVEN_Z,
                compressionLevel = CompressionLevel.NORMAL
            )
        ).collect()

        assertThat(sevenZFile.exists()).isTrue()
        val listed = repository.listArchiveEntries(sevenZFile.absolutePath).getOrThrow()
        assertThat(listed.map { it.name }).containsAtLeast("alpha.txt", "beta.csv")

        val extractDir = tempFolder.newFolder("sevenz_out")
        repository.extractArchive(
            archivePath = sevenZFile.absolutePath,
            destinationDirPath = extractDir.absolutePath
        ).collect()

        assertThat(File(extractDir, "sevenz_src/alpha.txt").readText())
            .isEqualTo("7z LZMA2 compression test payload")
        assertThat(File(extractDir, "sevenz_src/sub/beta.csv").readText())
            .isEqualTo("id,name\n1,PureFiles")
    }

    @Test
    fun `create and extract TAR_GZ archive`() = runTest {
        val file = tempFolder.newFile("log.txt").apply { writeText("tar.gz content line") }
        val tarGz = File(tempFolder.root, "logs.tar.gz")

        repository.createArchive(
            ArchiveCreateRequest(
                sourcePaths = listOf(file.absolutePath),
                destinationArchivePath = tarGz.absolutePath,
                format = ArchiveFormat.TAR_GZ
            )
        ).collect()

        val outDir = tempFolder.newFolder("targz_out")
        repository.extractArchive(tarGz.absolutePath, outDir.absolutePath).collect()
        assertThat(File(outDir, "log.txt").readText()).isEqualTo("tar.gz content line")
    }

    @Test
    fun `ZipSlipGuard and ArchiveRepository block malicious path traversal entries`() = runTest {
        val safeTargetDir = tempFolder.newFolder("safe_extract_zone")
        val outsideVictimFile = File(tempFolder.root, "pwned.txt")

        // Direct guard assertions
        val directTraversal = runCatching {
            ZipSlipGuard.resolveSafeDestination(safeTargetDir, "../../pwned.txt")
        }.exceptionOrNull()
        assertThat(directTraversal).isInstanceOf(ZipSlipException::class.java)

        val backslashTraversal = runCatching {
            ZipSlipGuard.resolveSafeDestination(safeTargetDir, "..\\..\\evil.sh")
        }.exceptionOrNull()
        assertThat(backslashTraversal).isInstanceOf(ZipSlipException::class.java)

        // End-to-end crafted malicious ZIP extraction attempt
        val maliciousZip = File(tempFolder.root, "malicious.zip")
        ZipOutputStream(FileOutputStream(maliciousZip)).use { zos ->
            zos.putNextEntry(ZipEntry("good.txt"))
            zos.write("safe".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("../pwned.txt"))
            zos.write("malicious".toByteArray())
            zos.closeEntry()
        }

        val extractError = runCatching {
            repository.extractArchive(
                archivePath = maliciousZip.absolutePath,
                destinationDirPath = safeTargetDir.absolutePath
            ).collect()
        }.exceptionOrNull()

        assertThat(extractError).isInstanceOf(ZipSlipException::class.java)
        assertThat(outsideVictimFile.exists()).isFalse()
        // Pre-validation guarantees atomic safety: even prior entries are not written when archive is malicious
        assertThat(File(safeTargetDir, "good.txt").exists()).isFalse()
    }
}
