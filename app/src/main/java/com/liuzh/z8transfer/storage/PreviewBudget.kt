package com.liuzh.z8transfer.storage

import java.io.File

/** Reserve space for the incoming file, including an incomplete previous copy of the target. */
internal fun reservePreviewBudget(folder: File, target: File, incoming: Long, limit: Long = 512L*1024*1024, keepTarget: Boolean = false) {
    require(incoming in 1..limit) { "此原文件超过预览缓存预算，请下载原片后使用兼容软件查看" }
    if(!keepTarget && target.exists()) check(target.delete()) { "无法清理旧预览缓存" }
    val files=folder.listFiles().orEmpty().filter { it.isFile && it!=target }.sortedBy { it.lastModified() }
    var used=files.sumOf { it.length() }
    for(file in files) {
        if(used<=limit-incoming) break
        val size=file.length()
        check(file.delete()) { "无法腾出预览缓存空间" }
        used-=size
    }
    check(used<=limit-incoming) { "预览缓存空间不足" }
}
