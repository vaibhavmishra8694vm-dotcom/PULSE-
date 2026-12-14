package com.pulse.player

import com.pulse.player.data.preferences.VideoPreferences
import com.pulse.player.data.scanner.DebouncedObserverThrottler
import com.pulse.player.data.scanner.ScanFingerprint
import com.pulse.player.data.scanner.computeIncrementalScanDiff
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.model.SortOption
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoHistoryEntry
import com.pulse.player.domain.model.VideoSortDirection
import com.pulse.player.domain.model.VideoSortField
import com.pulse.player.domain.model.VideoSortPreference
import com.pulse.player.ui.library.LibraryCatalogPipeline
import com.pulse.player.ui.videos.VideosCatalogPipeline
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for Step F3 performance pipelines:
 * - Incremental MediaStore scan diffing
 * - Cached off-main-thread music & video sort/filter/grouping pipelines
 * - ContentObserver burst debouncing & cancellation
 */
class PerformanceOptimizationTest {

    private data class FakeScanRow(
        val id: Long,
        val dateModifiedSeconds: Long,
        val sizeBytes: Long
    )

    @Test
    fun `incremental scan diff inserts all items when cache is empty`() {
        val scanned = listOf(
            FakeScanRow(1L, 1000L, 4_000L),
            FakeScanRow(2L, 2000L, 8_000L)
        )
        val diff = computeIncrementalScanDiff(
            existing = emptyMap(),
            scanned = scanned,
            idSelector = { it.id },
            dateModifiedSelector = { it.dateModifiedSeconds },
            sizeBytesSelector = { it.sizeBytes }
        )

        assertTrue(diff.hasChanges)
        assertEquals(listOf(1L, 2L), diff.toUpsert.map { it.id })
        assertTrue(diff.toDeleteIds.isEmpty())
        assertEquals(0, diff.unchangedCount)
    }

    @Test
    fun `incremental scan diff skips unchanged rows upserts new or modified and deletes removed`() {
        val existing = mapOf(
            1L to ScanFingerprint(dateModifiedSeconds = 1_000L, sizeBytes = 5_000L), // unchanged
            2L to ScanFingerprint(dateModifiedSeconds = 2_000L, sizeBytes = 6_000L), // modified timestamp
            3L to ScanFingerprint(dateModifiedSeconds = 3_000L, sizeBytes = 7_000L), // modified size
            4L to ScanFingerprint(dateModifiedSeconds = 4_000L, sizeBytes = 8_000L), // deleted from device
            5L to ScanFingerprint(dateModifiedSeconds = 0L, sizeBytes = 9_000L)      // v10->v11 backfill
        )
        val scanned = listOf(
            FakeScanRow(1L, 1_000L, 5_000L),
            FakeScanRow(2L, 2_500L, 6_000L),
            FakeScanRow(3L, 3_000L, 7_777L),
            FakeScanRow(5L, 5_000L, 9_000L),
            FakeScanRow(6L, 6_000L, 10_000L) // newly added
        )

        val diff = computeIncrementalScanDiff(
            existing = existing,
            scanned = scanned,
            idSelector = { it.id },
            dateModifiedSelector = { it.dateModifiedSeconds },
            sizeBytesSelector = { it.sizeBytes }
        )

        assertTrue(diff.hasChanges)
        assertEquals(1, diff.unchangedCount)
        assertEquals(listOf(2L, 3L, 5L, 6L), diff.toUpsert.map { it.id })
        assertEquals(listOf(4L), diff.toDeleteIds)

        // Identical follow-up scan produces zero writes
        val updatedCache = scanned.associate {
            it.id to ScanFingerprint(it.dateModifiedSeconds, it.sizeBytes)
        }
        val noOpDiff = computeIncrementalScanDiff(
            existing = updatedCache,
            scanned = scanned,
            idSelector = { it.id },
            dateModifiedSelector = { it.dateModifiedSeconds },
            sizeBytesSelector = { it.sizeBytes }
        )
        assertFalse(noOpDiff.hasChanges)
        assertEquals(scanned.size, noOpDiff.unchangedCount)
        assertTrue(noOpDiff.toUpsert.isEmpty())
        assertTrue(noOpDiff.toDeleteIds.isEmpty())
    }

    @Test
    fun `library catalog pipeline caches albums artists sorts and alphabet index across large dataset`() {
        val songs = List(2_000) { idx ->
            val letter = ('A' + (idx % 26))
            Song(
                id = idx.toLong() + 1L,
                title = "$letter Track ${2_000 - idx}",
                artist = "Composer ${idx % 40}",
                album = "Soundtrack ${idx % 80}",
                durationMs = 120_000L + (idx * 100L),
                albumArtUri = null,
                contentUri = "content://media/external/audio/media/${idx + 1}",
                dateAddedSeconds = 1_700_000_000L + idx
            )
        }

        val pipeline = LibraryCatalogPipeline()
        val catalog1 = pipeline.computeCatalog(songs, emptySet())
        assertEquals(1, pipeline.catalogRebuildCount)
        assertEquals(80, catalog1.allAlbums.size)
        assertEquals(40, catalog1.allArtists.size)

        // Toggling liked songs must NOT rebuild albums/artists
        val catalog2 = pipeline.computeCatalog(songs, setOf(1L, 2L, 3L))
        assertEquals(1, pipeline.catalogRebuildCount)
        assertEquals(3, catalog2.likedCount)

        // First filter pass builds sorted list and alphabet index
        val filtered1 = pipeline.computeFiltered(
            catalog = catalog2,
            sortOption = SortOption.TITLE_ASC,
            rawQuery = "",
            showFavoritesOnly = false
        )
        assertEquals(1, pipeline.filterRecomputeCount)
        assertEquals(2_000, filtered1.songs.size)
        assertEquals('A', filtered1.songs.first().title.first())
        assertEquals('Z', filtered1.songs.last().title.first())
        assertEquals(0, filtered1.alphabetIndexMap['A'])
        assertTrue(filtered1.alphabetIndexMap.containsKey('Z'))

        // Repeating identical filter with different likedIds (favorites filter OFF) hits cache
        val catalog3 = pipeline.computeCatalog(songs, setOf(1L, 2L, 3L, 4L))
        val filtered2 = pipeline.computeFiltered(
            catalog = catalog3,
            sortOption = SortOption.TITLE_ASC,
            rawQuery = "   ",
            showFavoritesOnly = false
        )
        assertEquals(1, pipeline.filterRecomputeCount)
        assertEquals(4, filtered2.catalog.likedCount)

        // Enabling favorites filter narrows to liked IDs
        val favFiltered = pipeline.computeFiltered(
            catalog = catalog3,
            sortOption = SortOption.TITLE_ASC,
            rawQuery = "",
            showFavoritesOnly = true
        )
        assertEquals(2, pipeline.filterRecomputeCount)
        assertEquals(4, favFiltered.songs.size)

        // Search query filters songs, albums, and artists accurately
        val queryFiltered = pipeline.computeFiltered(
            catalog = catalog3,
            sortOption = SortOption.TITLE_ASC,
            rawQuery = "Composer 7",
            showFavoritesOnly = false
        )
        assertTrue(queryFiltered.songs.isNotEmpty())
        assertTrue(queryFiltered.songs.all { it.artist.contains("Composer 7") })
    }

    @Test
    fun `videos catalog pipeline avoids re-sorting and re-grouping on search or favorite updates`() {
        val nowSeconds = 1_700_500_000L
        val videos = List(500) { idx ->
            val folder = "Folder_${idx % 10}"
            Video(
                id = idx.toLong() + 1L,
                title = "Clip %04d".format(500 - idx),
                displayName = "clip_%04d.mp4".format(500 - idx),
                durationMs = 60_000L + idx * 1_000L,
                sizeBytes = 10_000_000L + idx * 1_000L,
                width = 1920,
                height = 1080,
                folderName = folder,
                folderPath = "/Movies/$folder",
                dateAddedSeconds = nowSeconds - (idx * 3_600L),
                contentUri = "content://media/external/video/media/${idx + 1}"
            )
        }

        val pipeline = VideosCatalogPipeline(nowEpochSecondsProvider = { nowSeconds })
        val prefs = VideoPreferences(
            sortPreference = VideoSortPreference(VideoSortField.NAME, VideoSortDirection.ASC),
            hiddenFolderKeys = setOf("/movies/folder_9")
        )

        val result1 = pipeline.compute(
            rawVideos = videos,
            prefs = prefs,
            favoriteIdsOrdered = listOf(1L, 2L),
            historyEntries = listOf(VideoHistoryEntry(videoId = 1L, lastPlayedAtMs = 9_999L)),
            networkStreams = emptyList(),
            debouncedSearchQuery = ""
        )
        assertEquals(1, pipeline.sortRecomputeCount)
        assertEquals(1, pipeline.folderRecomputeCount)
        assertEquals(450, result1.visibleVideos.size) // 50 hidden from Folder_9
        assertEquals(9, result1.folders.size)
        assertEquals(1, result1.hiddenFolders.size)
        assertEquals("Clip 0002", result1.visibleVideos.first().title)
        assertEquals(listOf(1L, 2L), result1.favoriteVideos.map { it.id })
        assertEquals(listOf(1L), result1.recentPlayedVideos.map { it.video.id })

        // Updating search query and favorites does NOT re-sort or re-group folders
        val result2 = pipeline.compute(
            rawVideos = videos,
            prefs = prefs,
            favoriteIdsOrdered = listOf(2L, 3L, 4L),
            historyEntries = listOf(VideoHistoryEntry(videoId = 1L, lastPlayedAtMs = 9_999L)),
            networkStreams = emptyList(),
            debouncedSearchQuery = "Clip 004"
        )
        assertEquals(1, pipeline.sortRecomputeCount)
        assertEquals(1, pipeline.folderRecomputeCount)
        assertTrue(result2.searchResults.isNotEmpty())
        assertTrue(result2.searchResults.all { it.title.contains("Clip 004") })
        assertEquals(listOf(2L, 3L, 4L), result2.favoriteVideos.map { it.id })

        // Changing sort direction triggers re-sort & folder update
        val result3 = pipeline.compute(
            rawVideos = videos,
            prefs = prefs.copy(
                sortPreference = VideoSortPreference(VideoSortField.NAME, VideoSortDirection.DESC)
            ),
            favoriteIdsOrdered = listOf(2L, 3L, 4L),
            historyEntries = emptyList(),
            networkStreams = emptyList(),
            debouncedSearchQuery = ""
        )
        assertEquals(2, pipeline.sortRecomputeCount)
        assertEquals(2, pipeline.folderRecomputeCount)
        assertEquals("Clip 0500", result3.visibleVideos.first().title)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `debounced observer throttler collapses rapid bursts into a single flush and cancels cleanly`() = runTest {
        var flushCount = 0
        val throttler = DebouncedObserverThrottler(
            scope = this,
            debounceMs = 1_000L,
            onFlush = { flushCount++ }
        )

        // Rapid burst of 20 observer events separated by 100ms
        repeat(20) {
            throttler.notifyChange()
            testScheduler.advanceTimeBy(100L)
        }
        assertEquals(0, flushCount)
        assertEquals(20, throttler.bufferedEventsCount)

        // Still inside debounce window after last event (100ms elapsed + 899ms = 999ms)
        testScheduler.advanceTimeBy(899L)
        assertEquals(0, flushCount)

        // Crosses 1_000ms quiet window -> exactly 1 flush
        testScheduler.advanceTimeBy(2L)
        assertEquals(1, flushCount)
        assertEquals(0, throttler.bufferedEventsCount)

        // Pending burst cancelled before quiet window expires -> no extra flush
        throttler.notifyChange()
        throttler.notifyChange()
        testScheduler.advanceTimeBy(500L)
        throttler.cancel()
        testScheduler.advanceTimeBy(2_000L)
        assertEquals(1, flushCount)
        assertEquals(0, throttler.bufferedEventsCount)
    }
}
