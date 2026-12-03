package com.tecymisut.lite

import com.tecymisut.lite.data.LiteInnerTube
import com.tecymisut.lite.data.LiteLyrics
import com.tecymisut.lite.data.LiteStore
import com.tecymisut.lite.data.LiteUpdater
import com.tecymisut.lite.model.LiteLibrary
import com.tecymisut.lite.model.Track
import com.tecymisut.lite.model.UserPlaylist
import com.tecymisut.lite.player.LitePlayerController
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiteCoreTest {

    @Test
    fun innerTube_picksItag18ProgressiveMp4_andParsesSuggestions() {
        val player = JSONObject(
            """
            {
              "streamingData": {
                "formats": [
                  { "itag": 22, "mimeType": "video/mp4; codecs=\"avc1, mp4a\"", "height": 720, "url": "https://cdn/720.mp4" },
                  { "itag": 18, "mimeType": "video/mp4; codecs=\"avc1, mp4a\"", "height": 360, "url": "https://cdn/18.mp4" }
                ]
              }
            }
            """.trimIndent()
        )
        assertEquals("https://cdn/18.mp4", LiteInnerTube.parseProgressiveMp4Url(player))
        assertEquals(260, LiteInnerTube.parseClockSeconds("4:20"))
        assertEquals(
            listOf("mck chim sau", "b ray"),
            LiteInnerTube.parseSuggestResponse("""window.google.ac.h(["mck",[["mck chim sau",0],["b ray",0]]])"""),
        )
    }

    @Test
    fun lyrics_parsesLrcAndFindsActiveLine() {
        val lines = LiteLyrics.parseLrc(
            """
            [00:10.50] Dòng một
            [00:20.00] Dòng hai
            """.trimIndent()
        )
        assertEquals(2, lines.size)
        assertEquals(10_500L, lines[0].timeMs)
        assertEquals(0, LiteLyrics.activeLineIndex(lines, 15_000L))
        assertEquals(1, LiteLyrics.activeLineIndex(lines, 21_000L))
    }

    @Test
    fun store_encodesDecodesAndRemovesTrackSafely() {
        val t1 = Track("abc12345678", "Bài 1", "MCK", 200)
        val t2 = Track("def12345678", "Bài 2", "B Ray", 180)
        val lib = LiteLibrary(
            liked = listOf(t1),
            playlists = listOf(UserPlaylist("pl1", "Chill", listOf(t1, t2))),
            smoothEndFade = false,
            lowDataMode = true,
        )
        val roundTrip = LiteStore.decode(LiteStore.encode(lib))
        assertEquals(1, roundTrip.liked.size)
        assertEquals(2, roundTrip.playlists.first().tracks.size)
        assertEquals(false, roundTrip.smoothEndFade)
        assertEquals(true, roundTrip.lowDataMode)

        val afterRemove = LiteStore.removeTrackFromPlaylistState(roundTrip, "pl1", t1.id)
        assertEquals(listOf(t2.id), afterRemove.playlists.first().tracks.map { it.id })
        assertEquals(1, afterRemove.liked.size)
    }

    @Test
    fun playerAndUpdater_lockPlaylistQueueFadeCurveAndVersionRollover() {
        assertEquals(0, LitePlayerController.pickNextIndex(2, 3, shuffle = false))
        assertEquals(2, LitePlayerController.pickNextIndex(1, 3, shuffle = false))
        val shuf = LitePlayerController.pickNextIndex(2, 3, shuffle = true)
        assertTrue(shuf == 0 || shuf == 1)
        assertEquals(1f, LitePlayerController.computeEndFadeVolume(6_000L), 0.001f)
        assertEquals(0.04f, LitePlayerController.computeEndFadeVolume(300L), 0.001f)

        assertEquals("1.0.35", LiteUpdater.versionNameForBuild(35))
        assertEquals("1.2.0", LiteUpdater.versionNameForBuild(36))
        assertEquals("1.2.35", LiteUpdater.versionNameForBuild(71))
        assertEquals("1.3.0", LiteUpdater.versionNameForBuild(72))
    }
}
