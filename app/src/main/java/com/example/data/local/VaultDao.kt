package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultDao {
    @Query("SELECT * FROM vault_statuses WHERE isExpiredRemoved = 0 ORDER BY savedAtMillis DESC")
    fun observeActiveVaultItems(): Flow<List<VaultEntity>>

    @Query("SELECT * FROM vault_statuses ORDER BY savedAtMillis DESC")
    fun observeAllHistory(): Flow<List<VaultEntity>>

    @Query("SELECT * FROM vault_statuses WHERE isExpiredRemoved = 0")
    suspend fun getActiveVaultItemsOnce(): List<VaultEntity>

    @Query("SELECT * FROM vault_statuses WHERE sourceKey = :sourceKey LIMIT 1")
    suspend fun findBySourceKey(sourceKey: String): VaultEntity?

    @Query("SELECT * FROM vault_statuses WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): VaultEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: VaultEntity): Long

    @Update
    suspend fun update(entity: VaultEntity)

    @Query("UPDATE vault_statuses SET isFavourite = :isFav WHERE id = :id")
    suspend fun setFavourite(id: Long, isFav: Boolean)

    @Query("UPDATE vault_statuses SET expiresAtMillis = :newExpiry WHERE id = :id")
    suspend fun updateExpiry(id: Long, newExpiry: Long)

    @Query("UPDATE vault_statuses SET isPermanent = 1, galleryUri = :galleryUri WHERE id = :id")
    suspend fun markPermanent(id: Long, galleryUri: String)

    @Query("UPDATE vault_statuses SET isExpiredRemoved = 1, localFilePath = NULL WHERE id = :id")
    suspend fun markExpiredRemoved(id: Long)

    @Query("UPDATE vault_statuses SET lastNotifiedAtMillis = :timestamp WHERE id IN (:ids)")
    suspend fun markNotified(ids: List<Long>, timestamp: Long)

    @Query("DELETE FROM vault_statuses WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM vault_statuses WHERE isExpiredRemoved = 1")
    suspend fun clearExpiredHistory()
}
