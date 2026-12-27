package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultDao {
    @Query("SELECT * FROM vault_statuses ORDER BY savedAtMillis DESC")
    fun observeSavedItems(): Flow<List<VaultEntity>>

    @Query("SELECT * FROM vault_statuses WHERE sourceKey = :sourceKey LIMIT 1")
    suspend fun findBySourceKey(sourceKey: String): VaultEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: VaultEntity): Long

    @Query("UPDATE vault_statuses SET isFavourite = :isFav WHERE id = :id")
    suspend fun setFavourite(id: Long, isFav: Boolean)

    @Query("UPDATE vault_statuses SET isPermanent = 1, galleryUri = :galleryUri WHERE id = :id")
    suspend fun markPermanent(id: Long, galleryUri: String)

    @Query("DELETE FROM vault_statuses WHERE id = :id")
    suspend fun deleteById(id: Long)
}
