package buddy.android.surface.kit

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

/** The app's `Light`, for the host: the same program, run by Skia here as Android has it run there. */
class Light(program: String) {
    private val effect = RuntimeEffect.makeForShader(program)

    fun brush(uniforms: Map<String, FloatArray>): Brush {
        if (skip) return SolidColor(Color.Transparent)
        val b = RuntimeShaderBuilder(effect)
        for ((name, v) in uniforms) when (v.size) {
            1 -> b.uniform(name, v[0])
            2 -> b.uniform(name, v[0], v[1])
            3 -> b.uniform(name, v[0], v[1], v[2])
            else -> b.uniform(name, v[0], v[1], v[2], v[3])
        }
        return ShaderBrush(b.makeShader(null))
    }

    companion object {
        /** For the frames between the ones that are kept: a program like this takes most of a second without a graphics chip. */
        var skip = false
    }
}
