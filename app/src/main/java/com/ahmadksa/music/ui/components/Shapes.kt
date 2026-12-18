package com.ahmadksa.music.ui.components

import android.graphics.Matrix as AndroidMatrix
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath

/** A shape part-way between the two ends of [morph], optionally turned by [rotation] degrees. */
class MorphShape(
    private val morph: Morph,
    private val progress: Float,
    private val rotation: Float = 0f,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        val platform = path.asAndroidPath()
        morph.toPath(progress.coerceIn(0f, 1f), platform)
        // MaterialShapes are normalised to the unit square.
        val matrix = AndroidMatrix().apply {
            setRotate(rotation, 0.5f, 0.5f)
            postScale(size.width, size.height)
        }
        platform.transform(matrix)
        return Outline.Generic(path)
    }
}
