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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.oxycblt.auxio.linux.music.Library
import org.oxycblt.auxio.linux.music.MusicLibrary
import org.oxycblt.auxio.linux.music.Track
import org.oxycblt.auxio.linux.playback.FakePlayer
import org.oxycblt.auxio.linux.theme.Brightness
import org.oxycblt.auxio.linux.theme.ThemeMode
import org.oxycblt.auxio.linux.theme.ThemeSettings

/**
 * Renders the library at window widths around the point where the top bar and the transport bar
 * stop fitting, so the layout can be reviewed without a display server. Also asserts that the top
 * bar buttons stay inside the window at those widths.
 */
class NarrowWindowRenderTest {
    private val fixture: Path =
        Path.of(javaClass.getResource("/artwork.flac")?.toURI() ?: error("fixture missing"))

    private fun library(): MusicLibrary =
        Library.build(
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
        )

    /** Renders one frame of the app, optionally clicking through to another page first. */
    private fun render(
        width: Int,
        height: Int,
        output: Path,
        clicks: List<Offset> = emptyList(),
        theme: ThemeSettings = ThemeSettings(brightness = Brightness.DARK),
    ) {
        val player = FakePlayer()
        val library = library()
        val scene =
            ImageComposeScene(width = width, height = height) {
                AuxioApp(
                    player = player,
                    library = library,
                    roots = listOf(fixture.parent),
                    initialSeparators = "/",
                    initialTheme = theme,
                )
            }
        try {
            scene.render()
            clicks.forEach { point ->
                scene.sendPointerEvent(PointerEventType.Press, point)
                scene.sendPointerEvent(PointerEventType.Release, point)
                // Render the resulting state, or the next click is dispatched against the
                // previous screen's layout.
                scene.render()
            }
            val image = scene.render()
            val encoded =
                requireNotNull(image.encodeToData(EncodedImageFormat.PNG)) {
                    "could not encode ${output.fileName}"
                }
            Files.write(output, encoded.bytes)
        } finally {
            scene.close()
            player.close()
        }
    }

    @Test
    fun `keeps the top bar buttons inside a narrow window`() {
        val player = FakePlayer()
        val library = library()
        try {
            for (width in listOf(480, 560, 640, 660, 720)) {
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
                    scene.render()
                    for (label in listOf("Sort", "Settings")) {
                        val matching = scene.boundsOf(label)
                        assertEquals(
                            1,
                            matching.size,
                            "$label button missing in a ${width}dp window",
                        )
                        val bounds = matching.single()
                        assertTrue(
                            bounds.width >= 24f && bounds.height >= 24f,
                            "$label button collapsed in a ${width}dp window: $bounds",
                        )
                        assertTrue(
                            bounds.left >= 0f &&
                                bounds.top >= 0f &&
                                bounds.right <= width.toFloat() &&
                                bounds.bottom <= 720f,
                            "$label button is outside the ${width}dp window: $bounds",
                        )
                    }
                } finally {
                    scene.close()
                }
            }
        } finally {
            player.close()
        }
    }

    @Test
    fun `renders narrow pages`() {
        val output = Files.createTempDirectory("auxio-narrow")
        run {
            for (width in listOf(480, 560, 640, 660, 720, 900, 1100)) {
                render(width, 720, output.resolve("songs-$width.png"))
            }
            for (width in listOf(480, 560, 640, 660, 720)) {
                render(width, 720, output.resolve("playing-$width.png"), listOf(Offset(200f, 170f)))
                render(
                    width,
                    720,
                    output.resolve("album-$width.png"),
                    listOf(Offset(width * 0.3f, 121f), Offset(200f, 175f)),
                )
                render(
                    width,
                    720,
                    output.resolve("artist-$width.png"),
                    listOf(Offset(width * 0.5f, 121f), Offset(200f, 175f)),
                )
                render(
                    width,
                    2400,
                    output.resolve("settings-$width.png"),
                    listOf(Offset(width - 40f, 44f)),
                )
            }
            // The deep-customization section only exists in this mode, so the colour sliders need
            // their own frame to be reviewed at a narrow width.
            render(
                480,
                3000,
                output.resolve("settings-custom-480.png"),
                listOf(Offset(440f, 44f)),
                ThemeSettings(mode = ThemeMode.CUSTOM, brightness = Brightness.DARK),
            )
        }

        println("NARROW $output")
    }

    /** Every semantics node that carries [description], in root coordinates. */
    private fun ImageComposeScene.boundsOf(description: String): List<Rect> =
        semanticsOwners
            .flatMap { owner -> owner.rootSemanticsNode.descendants().toList() }
            .mapNotNull { node ->
                val config = node.config
                if (config.contains(SemanticsProperties.ContentDescription)) {
                    val descriptions = config[SemanticsProperties.ContentDescription]
                    if (description in descriptions) node.boundsInRoot else null
                } else {
                    null
                }
            }

    private fun SemanticsNode.descendants(): Sequence<SemanticsNode> = sequence {
        yield(this@descendants)
        for (child in children) {
            yieldAll(child.descendants())
        }
    }
}
