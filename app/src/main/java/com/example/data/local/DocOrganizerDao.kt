package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DocOrganizerDao {
    @Query("SELECT * FROM doc_folders ORDER BY name COLLATE NOCASE ASC")
    fun observeAllFolders(): Flow<List<DocFolderEntity>>

    @Query("SELECT * FROM doc_folders ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllFoldersOnce(): List<DocFolderEntity>

    @Query("SELECT * FROM doc_folders WHERE id = :id LIMIT 1")
    suspend fun getFolderById(id: Long): DocFolderEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertFolder(folder: DocFolderEntity): Long

    @Query("UPDATE doc_folders SET name = :newName WHERE id = :id")
    suspend fun renameFolder(id: Long, newName: String)

    @Query("UPDATE doc_folders SET parentId = :newParentId WHERE id = :id")
    suspend fun moveFolder(id: Long, newParentId: Long?)

    @Query("UPDATE doc_folders SET parentId = :newParentId WHERE parentId = :oldParentId")
    suspend fun reparentChildFolders(oldParentId: Long, newParentId: Long?)

    @Query("DELETE FROM doc_folders WHERE id = :id")
    suspend fun deleteFolderById(id: Long)

    @Query("SELECT * FROM organized_docs ORDER BY importedAtMillis DESC")
    fun observeAllDocs(): Flow<List<OrganizedDocEntity>>

    @Query("SELECT * FROM organized_docs ORDER BY importedAtMillis DESC")
    suspend fun getAllDocsOnce(): List<OrganizedDocEntity>

    @Query("SELECT * FROM organized_docs WHERE id = :id LIMIT 1")
    suspend fun getDocById(id: Long): OrganizedDocEntity?

    @Query(
        "SELECT * FROM organized_docs " +
            "WHERE ((:folderId IS NULL AND folderId IS NULL) OR folderId = :folderId) " +
            "AND LOWER(displayName) = LOWER(:displayName) LIMIT 1"
    )
    suspend fun findDuplicateInFolder(folderId: Long?, displayName: String): OrganizedDocEntity?

    @Query(
        "SELECT * FROM organized_docs " +
            "WHERE ((:folderId IS NULL AND folderId IS NULL) OR folderId = :folderId) " +
            "AND LOWER(displayName) = LOWER(:displayName) AND id != :excludeId LIMIT 1"
    )
    suspend fun findDuplicateInFolderExcluding(
        folderId: Long?,
        displayName: String,
        excludeId: Long
    ): OrganizedDocEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDoc(doc: OrganizedDocEntity): Long

    @Query("UPDATE organized_docs SET displayName = :newName, updatedAtMillis = :now WHERE id = :id")
    suspend fun renameDoc(id: Long, newName: String, now: Long)

    @Query("UPDATE organized_docs SET displayName = :newName, storageUri = :storageUri, relativePath = :relativePath, updatedAtMillis = :now WHERE id = :id")
    suspend fun updateDocStorage(id: Long, newName: String, storageUri: String?, relativePath: String, now: Long)

    @Query("UPDATE organized_docs SET folderId = :folderId, relativePath = :relativePath, storageUri = :storageUri, updatedAtMillis = :now WHERE id = :id")
    suspend fun updateDocLocation(id: Long, folderId: Long?, relativePath: String, storageUri: String?, now: Long)

    @Query("UPDATE organized_docs SET folderId = :folderId, updatedAtMillis = :now WHERE id IN (:ids)")
    suspend fun moveDocs(ids: List<Long>, folderId: Long?, now: Long)

    @Query("UPDATE organized_docs SET folderId = :newFolderId WHERE folderId = :oldFolderId")
    suspend fun reparentDocs(oldFolderId: Long, newFolderId: Long?)

    @Query("UPDATE organized_docs SET isFavourite = :isFav, updatedAtMillis = :now WHERE id = :id")
    suspend fun setDocFavourite(id: Long, isFav: Boolean, now: Long)

    @Query("DELETE FROM organized_docs WHERE id IN (:ids)")
    suspend fun deleteDocsByIds(ids: List<Long>)
}
