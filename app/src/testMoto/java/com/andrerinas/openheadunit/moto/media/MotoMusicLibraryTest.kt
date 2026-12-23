package com.andrerinas.openheadunit.moto.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotoMusicLibraryTest {

    @Test
    fun rejectsPlaylistExtensionsEvenWhenProviderReportsAudioMimeType() {
        listOf("favorites.m3u", "radio.M3U8", "tracks.pls", "library.xspf", "album.cue")
            .forEach { name ->
                assertFalse(
                    name,
                    MotoMusicLibrary.isSupportedAudioMetadata(name, "audio/mpeg")
                )
            }
    }

    @Test
    fun rejectsPlaylistMimeTypesWithoutKnownExtensions() {
        assertFalse(
            MotoMusicLibrary.isSupportedAudioMetadata("favorites", "audio/x-mpegurl")
        )
        assertFalse(
            MotoMusicLibrary.isSupportedAudioMetadata("stations", "audio/x-scpls; charset=utf-8")
        )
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
