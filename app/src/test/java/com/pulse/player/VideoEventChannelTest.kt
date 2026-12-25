package com.pulse.player.ui.videos.player

import com.pulse.player.ui.videos.player.engine.EngineType
import com.pulse.player.ui.videos.player.engine.VideoEngineEvent
import com.pulse.player.ui.videos.player.engine.VideoPlaybackState
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoEventChannelTest {

    @Test
    fun eventsEmittedBeforeCollectorStarts_areDeliveredInOrderExactlyOnce() = runBlocking {
        val channel = Channel<VideoEngineEvent>(Channel.UNLIMITED)
        val flow = channel.receiveAsFlow()

        // Emit more than the old extraBufferCapacity (32) before any collector attaches.
        val expected = buildList {
            repeat(40) { idx ->
                val state = if (idx % 2 == 0) VideoPlaybackState.BUFFERING else VideoPlaybackState.READY
                add(VideoEngineEvent.StateChanged(state, isPlaying = idx % 2 == 1))
            }
            add(VideoEngineEvent.Ended)
        }
        expected.forEach { event ->
            val sent = channel.trySend(event)
            assertEquals(true, sent.isSuccess)
        }
        channel.close()

        val received = flow.toList()
        assertEquals(expected, received)
    }

    @Test
    fun closingChannelTwice_isIdempotentAndRejectsLaterEvents() {
        val channel = Channel<VideoEngineEvent>(Channel.UNLIMITED)
        channel.close()
        channel.close()
        val afterClose = channel.trySend(VideoEngineEvent.Ended)
        assertEquals(true, afterClose.isClosed)
    }

    @Test
    fun distinctEngineChannels_doNotLeakEventsAcrossEngineSwitch() = runBlocking {
        val firstChannel = Channel<VideoEngineEvent>(Channel.UNLIMITED)
        val secondChannel = Channel<VideoEngineEvent>(Channel.UNLIMITED)

        firstChannel.trySend(VideoEngineEvent.Ended)
        firstChannel.close()
        secondChannel.trySend(VideoEngineEvent.StateChanged(VideoPlaybackState.READY, true))
        secondChannel.close()

        assertEquals(listOf(VideoEngineEvent.Ended), firstChannel.receiveAsFlow().toList())
        assertEquals(
            listOf(VideoEngineEvent.StateChanged(VideoPlaybackState.READY, true)),
            secondChannel.receiveAsFlow().toList()
        )
        assertEquals(EngineType.VLC, EngineType.EXO.other())
    }
}
