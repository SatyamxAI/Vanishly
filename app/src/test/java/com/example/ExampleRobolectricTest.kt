package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.VaultEntity
import com.example.data.local.WACleanDatabase
import com.example.data.repository.VaultRepository
import com.example.util.Formatters
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: WACleanDatabase
    private lateinit var repo: VaultRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, WACleanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = VaultRepository(context, db.vaultDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun appName_matchesVanishly() {
        assertEquals("Vanishly", context.getString(R.string.app_name))
    }

    @Test
    fun purgeExpiredTempCopies_keepsFavouritesAndPermanentItems() = runBlocking {
        val now = System.currentTimeMillis()
        val vaultDir = File(context.filesDir, "vault").apply { mkdirs() }
        val expiredFile = File(vaultDir, "expired.jpg").apply { writeText("old-data") }
        val favFile = File(vaultDir, "fav.jpg").apply { writeText("keep-fav") }
        val permFile = File(vaultDir, "perm.jpg").apply { writeText("keep-perm") }

        val dao = db.vaultDao()
        dao.insert(
            VaultEntity(
                sourceKey = "k_expired",
                displayName = "expired.jpg",
                mimeType = "image/jpeg",
                isVideo = false,
                sourceApp = "WhatsApp",
                sizeBytes = expiredFile.length(),
                localFilePath = expiredFile.absolutePath,
                galleryUri = null,
                savedAtMillis = now - 8 * Formatters.DAY_MILLIS,
                expiresAtMillis = now - Formatters.HOUR_MILLIS,
                isFavourite = false,
                isPermanent = false
            )
        )
        dao.insert(
            VaultEntity(
                sourceKey = "k_fav",
                displayName = "fav.jpg",
                mimeType = "image/jpeg",
                isVideo = false,
                sourceApp = "WhatsApp",
                sizeBytes = favFile.length(),
                localFilePath = favFile.absolutePath,
                galleryUri = null,
                savedAtMillis = now - 8 * Formatters.DAY_MILLIS,
                expiresAtMillis = now - Formatters.HOUR_MILLIS,
                isFavourite = true,
                isPermanent = false
            )
        )
        dao.insert(
            VaultEntity(
                sourceKey = "k_perm",
                displayName = "perm.jpg",
                mimeType = "image/jpeg",
                isVideo = false,
                sourceApp = "WhatsApp",
                sizeBytes = permFile.length(),
                localFilePath = permFile.absolutePath,
                galleryUri = "content://media/external/images/media/1",
                savedAtMillis = now - 8 * Formatters.DAY_MILLIS,
                expiresAtMillis = now - Formatters.HOUR_MILLIS,
                isFavourite = false,
                isPermanent = true
            )
        )

        val result = repo.purgeExpiredTempCopies(now)
        assertEquals(1, result.removedCount)
        assertFalse(expiredFile.exists())
        assertTrue(favFile.exists())
        assertTrue(permFile.exists())

        val active = repo.activeItems.first()
        assertEquals(2, active.size)
        assertTrue(active.any { it.sourceKey == "k_fav" })
        assertTrue(active.any { it.sourceKey == "k_perm" })
    }
}
