package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "vault_statuses",
    indices = [Index(value = ["sourceKey"], unique = true)]
)
data class VaultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceKey: String,
    val displayName: String,
    val mimeType: String,
    val isVideo: Boolean,
    val sourceApp: String,
    val sizeBytes: Long,
    val localFilePath: String?,
    val galleryUri: String?,
    val savedAtMillis: Long,
    val expiresAtMillis: Long,
    val isFavourite: Boolean = false,
    val isPermanent: Boolean = false,
    val isExpiredRemoved: Boolean = false,
    val lastNotifiedAtMillis: Long = 0L
)
