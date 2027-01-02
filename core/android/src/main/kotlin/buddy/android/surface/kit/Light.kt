package buddy.android.surface.kit

import android.graphics.RuntimeShader
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ShaderBrush

/**
 * A program for the graphics chip, in AGSL, that says what colour each pixel is. The only line of
 * the surface that needs a phone to draw: the shots tool runs the same program through Skia, with
 * a file of this name of its own.
 */
class Light(program: String) {
    private val shader = RuntimeShader(program)

    /** A brush of it as things are now. Ask again each frame. */
    fun brush(uniforms: Map<String, FloatArray>): Brush {
        for ((name, v) in uniforms) shader.setFloatUniform(name, v)
        return ShaderBrush(shader)
    }
}
