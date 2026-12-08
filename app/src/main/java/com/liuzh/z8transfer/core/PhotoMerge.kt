package com.liuzh.z8transfer.core

val PHOTO_ORDER: Comparator<CameraPhoto> = PhotoSort.NEWEST.comparator()

/** Existing rows stay sorted; sort just the incoming batch, then merge in linear time. */
fun mergePhotoBatch(existing: List<CameraPhoto>, incoming: List<CameraPhoto>, comparator: Comparator<CameraPhoto> = PHOTO_ORDER): List<CameraPhoto> {
    if (incoming.isEmpty()) return existing
    val added=incoming.sortedWith(comparator)
    val out=ArrayList<CameraPhoto>(existing.size+added.size)
    var i=0; var j=0
    while(i<existing.size && j<added.size) {
        if(comparator.compare(existing[i],added[j])<=0) out+=existing[i++] else out+=added[j++]
    }
    while(i<existing.size) out+=existing[i++]
    while(j<added.size) out+=added[j++]
    return out
}

/** Reuse an ordered catalogue for any selected UI sort, including incremental scan updates. */
class PhotoOrderIndex {
    private var order: PhotoSort? = null
    private var previous: Map<String, CameraPhoto> = emptyMap()
    private var sorted: List<CameraPhoto> = emptyList()
    fun update(files: List<CameraPhoto>, requested: PhotoSort): List<CameraPhoto> {
        val current = files.associateBy { it.key }
        sorted = if (order != requested) requested.apply(files) else {
            val retained = sorted.filter { current[it.key] == it }
            val added = files.filter { previous[it.key] != it }
            mergePhotoBatch(retained, added, requested.comparator())
        }
        previous = current; order = requested
        return sorted
    }
}
