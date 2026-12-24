package com.andrerinas.openheadunit.moto.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotoMusicLibraryTest {

    @Test
    fun fallbackTitleRemovesExtensionAndBoundsLongNames() {
        assertEquals("Road Trip", MotoMusicLibrary.fallbackTitle("Road Trip.mp3"))
        assertEquals(".mp3", MotoMusicLibrary.fallbackTitle(".mp3"))
        assertEquals(160, MotoMusicLibrary.fallbackTitle("a".repeat(240) + ".flac").length)
    }

    @Test
    fun rejectsPlaylistExtensionsEvenWhenProviderReportsAudioMimeType() {
        listOf(
            "favorites.m3u", "radio.M3U8", "tracks.pls", "library.xspf", "album.cue",
            "windows.asx", "audio.wax", "video.wvx", "library.wpl", "stream.ram"
        )
            .forEach { name ->
                assertFalse(name, MotoMusicLibrary.isSupportedAudioMetadata(name, "audio/mpeg"))
            }
    }

    @Test
    fun rejectsPlaylistMimeTypesWithoutKnownExtensions() {
        assertFalse(MotoMusicLibrary.isSupportedAudioMetadata("favorites", "audio/x-mpegurl"))
        assertFalse(MotoMusicLibrary.isSupportedAudioMetadata("stations", "audio/x-scpls; charset=utf-8"))
        assertFalse(MotoMusicLibrary.isSupportedAudioMetadata("stream", "application/vnd.apple.mpegurl"))
        assertFalse(MotoMusicLibrary.isSupportedAudioMetadata("playlist", "application/vnd.ms-wpl"))
    }

    @Test
    fun acceptsKnownAudioExtensionsAndAudioMimeFallback() {
        assertTrue(MotoMusicLibrary.isSupportedAudioMetadata("song.MP3", "text/plain"))
        assertTrue(MotoMusicLibrary.isSupportedAudioMetadata("recording", "audio/flac"))
        assertTrue(MotoMusicLibrary.isSupportedAudioMetadata("song", "audio/mpeg; charset=binary"))
    }

    @Test
    fun rejectsMissingNamesAndNonAudioMimeTypes() {
        assertFalse(MotoMusicLibrary.isSupportedAudioMetadata(null, "audio/mpeg"))
        assertFalse(MotoMusicLibrary.isSupportedAudioMetadata("document.pdf", "application/pdf"))
        assertFalse(MotoMusicLibrary.isSupportedAudioMetadata("unknown", null))
    }
}
