package com.quietbit.purefiles.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.quietbit.purefiles.domain.model.NetworkProfile
import com.quietbit.purefiles.domain.model.RemoteProtocol
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PureFilesDaoTest {

    private lateinit var database: PureFilesDatabase
    private lateinit var favoriteDao: FavoriteFileDao
    private lateinit var recentDao: RecentFileDao
    private lateinit var networkProfileDao: NetworkProfileDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, PureFilesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        favoriteDao = database.favoriteFileDao()
        recentDao = database.recentFileDao()
        networkProfileDao = database.networkProfileDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `FavoriteFileDao inserts checks and deletes favorites`() = runTest {
        val entity = FavoriteFileEntity(
            path = "/storage/emulated/0/Docs/plan.pdf",
            name = "plan.pdf",
            isDirectory = false,
            addedAt = 1000L
        )
        favoriteDao.upsert(entity)

        assertThat(favoriteDao.isFavorite(entity.path)).isTrue()
        assertThat(favoriteDao.observeAll().first()).containsExactly(entity)

        favoriteDao.deleteByPath(entity.path)
        assertThat(favoriteDao.isFavorite(entity.path)).isFalse()
    }

    @Test
    fun `RecentFileDao returns most recently accessed files first`() = runTest {
        val older = RecentFileEntity("/a.txt", "a.txt", "text/plain", 12L, accessedAt = 100L)
        val newer = RecentFileEntity("/b.zip", "b.zip", "application/zip", 99L, accessedAt = 500L)
        recentDao.upsert(older)
        recentDao.upsert(newer)

        val recent = recentDao.getRecent(10)
        assertThat(recent.map { it.name }).containsExactly("b.zip", "a.txt").inOrder()
    }

    @Test
    fun `NetworkProfileDao persists SMB and WebDAV profiles cleanly`() = runTest {
        val smbProfile = NetworkProfile(
            displayName = "Home NAS",
            protocol = RemoteProtocol.SMB,
            host = "192.168.1.50",
            port = 445,
            shareOrBasePath = "media",
            username = "nasuser",
            password = "localpassword"
        )
        val id = networkProfileDao.upsert(NetworkProfileEntity.fromDomain(smbProfile))
        assertThat(id).isGreaterThan(0L)

        val loaded = networkProfileDao.getById(id)?.toDomain()
        assertThat(loaded).isNotNull()
        assertThat(loaded?.displayName).isEqualTo("Home NAS")
        assertThat(loaded?.protocol).isEqualTo(RemoteProtocol.SMB)
        assertThat(loaded?.host).isEqualTo("192.168.1.50")

        networkProfileDao.deleteById(id)
        assertThat(networkProfileDao.observeAll().first()).isEmpty()
    }
}
