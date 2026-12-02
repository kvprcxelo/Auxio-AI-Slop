/*
 * Copyright (c) 2026 Auxio Project
 * NarrowWindowRenderTest.kt is part of Auxio.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
 
package org.oxycblt.auxio.linux.ui

import androidx.compose.ui.ImageComposeScene
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import org.jetbrains.skia.EncodedImageFormat
import org.oxycblt.auxio.linux.music.Library
import org.oxycblt.auxio.linux.music.Track
import org.oxycblt.auxio.linux.playback.FakePlayer
import org.oxycblt.auxio.linux.theme.Brightness
import org.oxycblt.auxio.linux.theme.ThemeSettings

/**
 * Renders the library at window widths around the point where the top bar and the transport bar
 * stop fitting, so the layout can be reviewed without a display server.
 */
class NarrowWindowRenderTest {
    private fun tracks(fixture: Path): List<Track> =
        List(88) { index ->
            Track(
                path = fixture,
                title = "Track ${index + 1}",
                artist = if (index % 2 == 0) "2Pac" else "Test Artist",
                album = "Album ${index % 27 + 1}",
                trackNumber = index + 1,
                durationSeconds = 180.0,
            )
        }

    @Test
    fun `renders narrow windows`() {
        val fixture =
            Path.of(javaClass.getResource("/artwork.flac")?.toURI() ?: error("fixture missing"))
        val library = Library.build(tracks(fixture))
        val player = FakePlayer()
        val output = Files.createTempDirectory("auxio-narrow")
        try {
            for (width in listOf(480, 560, 640, 660, 720, 900, 1100)) {
                val scene =
                    ImageComposeScene(width = width, height = 720) {
                        AuxioApp(
                            player = player,
                            library = library,
                            roots = listOf(fixture.parent),
                            initialSeparators = "/",
                            initialTheme = ThemeSettings(brightness = Brightness.DARK),
                        )
                    }
                try {
                    scene.render()
                    val image = scene.render()
                    val encoded = requireNotNull(image.encodeToData(EncodedImageFormat.PNG))
                    Files.write(output.resolve("songs-$width.png"), encoded.bytes)
                } finally {
                    scene.close()
                }
            }
        } finally {
            player.close()
        }

        println("NARROW $output")
    }
}
