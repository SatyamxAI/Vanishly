package com.example.data.scanner

import android.os.Environment
import android.os.StatFs

data class DeviceStorageInfo(
    val totalBytes: Long,
    val availableBytes: Long
)

object DeviceStorageHelper {
    fun getDeviceStorage(): DeviceStorageInfo {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val total = stat.blockCountLong * stat.blockSizeLong
            val available = stat.availableBlocksLong * stat.blockSizeLong
            DeviceStorageInfo(totalBytes = total, availableBytes = available)
        } catch (_: Throwable) {
            DeviceStorageInfo(totalBytes = 0L, availableBytes = 0L)
        }
    }
}
