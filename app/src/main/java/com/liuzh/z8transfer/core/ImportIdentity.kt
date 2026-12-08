package com.liuzh.z8transfer.core

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

val CameraPhoto.hasReliableIdentity: Boolean get() = size > 0 && (takenAt > 0 || modifiedAt > 0)

/** Exact migration of old epoch-based keys. Never deduplicate on filename/size alone. */
fun CameraPhoto.legacyImportKeys(): Sequence<String> = sequence {
    if (identityTakenAt == null || identityModifiedAt == null) return@sequence
    fun date(raw: String, zone: ZoneId): Long = runCatching {
        LocalDateTime.parse(raw.take(15), DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
            .atZone(zone).toInstant().toEpochMilli()
    }.getOrDefault(0)
    val seen = HashSet<Pair<Long, Long>>()
    for (zone in sequenceOf(ZoneId.systemDefault()) + legacyZones.asSequence()) {
        val times = date(identityTakenAt, zone) to date(identityModifiedAt, zone)
        if (seen.add(times)) yield(copy(takenAt=times.first, modifiedAt=times.second,
            identityTakenAt=null, identityModifiedAt=null).importKey)
    }
}
private val legacyZones by lazy { ZoneId.getAvailableZoneIds().map(ZoneId::of) }
