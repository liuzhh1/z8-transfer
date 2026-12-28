package com.liuzh.z8transfer.core

import java.time.Clock
import java.time.LocalDate

enum class PhotoLoadPeriod(val label: String) {
    TODAY("今天"), YESTERDAY("昨天"), LAST_WEEK("最近 7 天"), ALL("全部日期"), CUSTOM("指定日期")
}

enum class PhotoLoadKind(val label: String) {
    ALL("全部格式"), PHOTOS("照片"), RAW("RAW"), JPEG("JPEG"), VIDEOS("视频");
    fun accepts(kind: PhotoKind): Boolean = when (this) {
        ALL -> true; PHOTOS -> kind.isPhoto; RAW -> kind == PhotoKind.RAW
        JPEG -> kind == PhotoKind.JPEG; VIDEOS -> kind.isVideo
    }
}

data class PhotoLoadOptions(val period: PhotoLoadPeriod = PhotoLoadPeriod.ALL,
    val kind: PhotoLoadKind = PhotoLoadKind.ALL, val storageId: Int? = null, val name: String = "",
    val firstDay: LocalDate? = null, val lastDay: LocalDate? = null) {
    init {
        require(period != PhotoLoadPeriod.CUSTOM || firstDay != null && lastDay != null && firstDay <= lastDay) { "请输入有效的开始和结束日期" }
    }
    val label: String get() = (if (period == PhotoLoadPeriod.CUSTOM) "$firstDay 至 $lastDay" else period.label) + " · ${kind.label}"

    /** Resolve relative dates once for an entire scan, including a scan that crosses midnight. */
    fun resolve(clock: Clock = Clock.systemDefaultZone()): PhotoScanFilter {
        val today = LocalDate.now(clock)
        val (first, last) = when (period) {
            PhotoLoadPeriod.ALL -> null to null
            PhotoLoadPeriod.TODAY -> today to today
            PhotoLoadPeriod.YESTERDAY -> today.minusDays(1) to today.minusDays(1)
            PhotoLoadPeriod.LAST_WEEK -> today.minusDays(6) to today
            PhotoLoadPeriod.CUSTOM -> firstDay to lastDay
        }
        return PhotoScanFilter(first?.atStartOfDay(clock.zone)?.toInstant()?.toEpochMilli(),
            last?.plusDays(1)?.atStartOfDay(clock.zone)?.toInstant()?.toEpochMilli(), kind, storageId, name.trim())
    }
}

data class PhotoScanFilter(val from: Long? = null, val until: Long? = null,
    val kind: PhotoLoadKind = PhotoLoadKind.ALL, val storageId: Int? = null, val name: String = "") {
    fun acceptsStorage(id: Int) = storageId == null || storageId == id
    fun matches(name: String, created: Long, modified: Long): Boolean {
        val time = created.takeIf { it > 0 } ?: modified
        val fileKind = PhotoKind.fromName(name) ?: return false
        return kind.accepts(fileKind) && name.contains(this.name, true) &&
            (from == null || time >= from) && (until == null || time < until)
    }
    fun matches(photo: CameraPhoto) = acceptsStorage(photo.storageId) && matches(photo.name, photo.takenAt, photo.modifiedAt)

    // A heuristic for making recent matches available early. Never stop on an old date: handles are not chronological evidence.
    fun handles(values: IntArray): Iterable<Int> = if (from != null) values.sortedByDescending { it.toUInt() } else values.asIterable()
}
