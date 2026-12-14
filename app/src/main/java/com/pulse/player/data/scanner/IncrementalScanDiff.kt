package com.pulse.player.data.scanner

/**
 * Lightweight fingerprint of a cached media row used to detect new, modified, or deleted items
 * during incremental MediaStore syncs without re-writing unchanged Room rows.
 */
data class ScanFingerprint(
    val dateModifiedSeconds: Long,
    val sizeBytes: Long
)

data class IncrementalDiffResult<T>(
    val toUpsert: List<T>,
    val toDeleteIds: List<Long>,
    val unchangedCount: Int
) {
    val hasChanges: Boolean
        get() = toUpsert.isNotEmpty() || toDeleteIds.isNotEmpty()
}

/**
 * Compares currently cached rows ([existing]) against a fresh MediaStore snapshot ([scanned]).
 * - New IDs are included in [IncrementalDiffResult.toUpsert].
 * - Modified rows (changed `dateModifiedSeconds` or `sizeBytes`) are included in [IncrementalDiffResult.toUpsert].
 * - Unchanged rows are skipped so Room observers and downstream UI flows avoid redundant churn.
 * - Cached IDs absent from [scanned] are returned in [IncrementalDiffResult.toDeleteIds].
 */
fun <T> computeIncrementalScanDiff(
    existing: Map<Long, ScanFingerprint>,
    scanned: List<T>,
    idSelector: (T) -> Long,
    dateModifiedSelector: (T) -> Long,
    sizeBytesSelector: (T) -> Long
): IncrementalDiffResult<T> {
    if (existing.isEmpty()) {
        return IncrementalDiffResult(
            toUpsert = scanned,
            toDeleteIds = emptyList(),
            unchangedCount = 0
        )
    }

    val toUpsert = ArrayList<T>()
    val seenIds = HashSet<Long>(scanned.size * 2)
    var unchangedCount = 0

    for (item in scanned) {
        val id = idSelector(item)
        if (!seenIds.add(id)) continue
        val cached = existing[id]
        val incomingModified = dateModifiedSelector(item)
        val incomingSize = sizeBytesSelector(item)

        if (cached == null) {
            toUpsert.add(item)
        } else {
            val modifiedChanged = when {
                cached.dateModifiedSeconds == 0L && incomingModified > 0L -> true
                cached.dateModifiedSeconds > 0L && incomingModified > 0L &&
                    cached.dateModifiedSeconds != incomingModified -> true
                else -> false
            }
            val sizeChanged = cached.sizeBytes != incomingSize
            if (modifiedChanged || sizeChanged) {
                toUpsert.add(item)
            } else {
                unchangedCount++
            }
        }
    }

    val toDeleteIds = ArrayList<Long>()
    for (cachedId in existing.keys) {
        if (cachedId !in seenIds) {
            toDeleteIds.add(cachedId)
        }
    }

    return IncrementalDiffResult(
        toUpsert = toUpsert,
        toDeleteIds = toDeleteIds,
        unchangedCount = unchangedCount
    )
}
