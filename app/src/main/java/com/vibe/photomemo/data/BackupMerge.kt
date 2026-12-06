package com.vibe.photomemo.data

/** 백업 ZIP을 현재 기록에 합친다. 같은 id는 현재 것을 유지하고 새 것만 추가한다. */
object BackupMerge {

    data class Result(val data: MemoData, val addedEntries: Int)

    fun merge(current: MemoData, backup: MemoData): Result {
        val entryIds = current.entries.map { it.id }.toSet()
        val seriesIds = current.series.map { it.id }.toSet()
        val addedEntries = backup.entries.filterNot { it.id in entryIds }
        val addedSeries = backup.series.filterNot { it.id in seriesIds }
        return Result(
            data = current.copy(
                entries = current.entries + addedEntries,
                series = current.series + addedSeries,
            ),
            addedEntries = addedEntries.size,
        )
    }
}
