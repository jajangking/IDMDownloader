package com.idm.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

enum class DownloadStatus {
    QUEUED, RUNNING, PAUSED, COMPLETED, FAILED, CANCELLED
}

class Converters {
    @TypeConverter
    fun statusToString(value: DownloadStatus): String = value.name

    @TypeConverter
    fun stringToStatus(value: String): DownloadStatus =
        runCatching { DownloadStatus.valueOf(value) }.getOrDefault(DownloadStatus.QUEUED)
}

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "url")
    val url: String,

    @ColumnInfo(name = "file_name")
    val fileName: String,

    @ColumnInfo(name = "file_path")
    val filePath: String,

    /** URI file hasil ekspor di folder publik (content:// MediaStore atau file:// legacy). */
    @ColumnInfo(name = "public_uri")
    val publicUri: String? = null,

    @ColumnInfo(name = "total_bytes")
    val totalBytes: Long = -1L,

    @ColumnInfo(name = "downloaded_bytes")
    val downloadedBytes: Long = 0L,

    @ColumnInfo(name = "status")
    val status: DownloadStatus = DownloadStatus.QUEUED,

    /** Prioritas lebih besar = lebih dulu diproses. */
    @ColumnInfo(name = "priority")
    val priority: Int = 5,

    @ColumnInfo(name = "segment_count")
    val segmentCount: Int = 1,

    @ColumnInfo(name = "supports_ranges")
    val supportsRanges: Boolean = true,

    @ColumnInfo(name = "mime_type")
    val mimeType: String? = null,

    @ColumnInfo(name = "speed_bps")
    val speedBps: Long = 0L,

    @ColumnInfo(name = "error")
    val error: String? = null,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "completed_at")
    val completedAt: Long? = null
)

@Entity(
    tableName = "segments",
    foreignKeys = [
        ForeignKey(
            entity = DownloadEntity::class,
            parentColumns = ["id"],
            childColumns = ["download_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("download_id")]
)
data class SegmentEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "download_id")
    val downloadId: Long,

    @ColumnInfo(name = "segment_index")
    val index: Int,

    /** Offset awal di file (inklusif). */
    @ColumnInfo(name = "start_byte")
    val start: Long,

    /** Offset akhir di file (inklusif), -1 jika unknown. */
    @ColumnInfo(name = "end_byte")
    val end: Long,

    /** Jumlah byte yang sudah ditulis pada segmen ini. */
    @ColumnInfo(name = "downloaded")
    val downloaded: Long = 0L
)
