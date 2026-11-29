/*
 * Copyright (c) 2026 Auxio Project
 * NewPlaylistDialogRenderTest.kt is part of Auxio.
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

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.ImageComposeScene
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/**
 * The new playlist dialog used to ignore the window's theme because it is a platform dialog with
 * its own composition. Render it without an outer theme, as it is in production, and make sure the
 * dark scheme reaches the dialog itself.
 */
class NewPlaylistDialogRenderTest {
    private fun brightness(color: Int): Int {
        val pixel = java.awt.Color(color)
        return pixel.red + pixel.green + pixel.blue
    }

    private fun averageBrightness(
        image: java.awt.image.BufferedImage,
        centerX: Int,
        centerY: Int,
        radius: Int,
    ): Int {
        var total = 0
        var count = 0
        for (y in (centerY - radius)..(centerY + radius)) {
            for (x in (centerX - radius)..(centerX + radius)) {
                total += brightness(image.getRGB(x, y))
                count++
            }
        }
        return total / count
    }

    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    @Test
    fun `renders the new playlist dialog dark`() {
        val scheme = darkColorScheme()
        val output = Files.createTempDirectory("auxio-new-playlist").resolve("dark.png")
        val scene =
            ImageComposeScene(width = 800, height = 600) {
                // No outer MaterialTheme: this mirrors how AuxioApp opens the dialog before its
                // main theme, and catches the dialog falling back to the light default.
                NewPlaylistDialog(
                    name = "",
                    scheme = scheme,
                    onName = {},
                    onCreate = {},
                    onDismiss = {},
                )
            }
        try {
            scene.render()
            val image = scene.render()
            val encoded = requireNotNull(image.encodeToData(EncodedImageFormat.PNG))
            Files.write(output, encoded.bytes)

            val bitmap = javax.imageio.ImageIO.read(output.toFile())
            val background = averageBrightness(bitmap, 10, 10, 5)
            val dialog = averageBrightness(bitmap, bitmap.width / 2, bitmap.height / 2, 10)

            println("NEW_PLAYLIST_DIALOG $output")
            assertTrue(
                dialog < 130,
                "the new playlist dialog used a light surface ($dialog brightness)",
            )
            assertTrue(
                dialog > background + 5,
                "the new playlist dialog was not visible (dialog $dialog, background $background)",
            )
        } finally {
            scene.close()
        }
    }
}
