package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "doc_folders",
    indices = [Index(value = ["parentId"])]
)
data class DocFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val parentId: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "organized_docs",
    indices = [
        Index(value = ["folderId"]),
        Index(value = ["importedAtMillis"]),
        Index(value = ["displayName"])
    ]
)
data class OrganizedDocEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val displayName: String,
    val storedFileName: String,
    val mimeType: String,
    val docType: String,
    val sizeBytes: Long,
    val folderId: Long? = null,
    val isFavourite: Boolean = false,
    val importedAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val sourceLabel: String = "Imported",
    val storageUri: String? = null,
    val relativePath: String = ""
)
