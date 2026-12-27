package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.VaultEntity
import com.example.data.local.WACleanDatabase
import com.example.data.repository.VaultRepository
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
    fun savedStatuses_toggleFavouriteAndBulkDelete() = runBlocking {
        val now = System.currentTimeMillis()
        val vaultDir = File(context.filesDir, "vault").apply { mkdirs() }
        val fileA = File(vaultDir, "a.jpg").apply { writeText("img-a") }
        val fileB = File(vaultDir, "b.jpg").apply { writeText("img-b") }

        val idA = db.vaultDao().insert(
            VaultEntity(
                sourceKey = "k_a",
                displayName = "a.jpg",
                mimeType = "image/jpeg",
                isVideo = false,
                sourceApp = "WhatsApp",
                sizeBytes = fileA.length(),
                localFilePath = fileA.absolutePath,
                galleryUri = null,
                savedAtMillis = now,
                expiresAtMillis = Long.MAX_VALUE
            )
        )
        db.vaultDao().insert(
            VaultEntity(
                sourceKey = "k_b",
                displayName = "b.jpg",
                mimeType = "image/jpeg",
                isVideo = false,
                sourceApp = "WhatsApp",
                sizeBytes = fileB.length(),
                localFilePath = fileB.absolutePath,
                galleryUri = null,
                savedAtMillis = now,
                expiresAtMillis = Long.MAX_VALUE
            )
        )

        val before = repo.savedItems.first()
        assertEquals(2, before.size)

        val itemA = before.first { it.id == idA }
        repo.toggleFavourite(itemA)
        assertTrue(repo.savedItems.first().first { it.id == idA }.isFavourite)

        repo.deleteSavedCopies(listOf(itemA))
        assertFalse(fileA.exists())
        assertTrue(fileB.exists())
        assertEquals(1, repo.savedItems.first().size)
    }
}
