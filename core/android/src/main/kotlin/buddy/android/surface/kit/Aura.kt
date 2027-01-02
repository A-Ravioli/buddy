package buddy.android.surface.kit

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

/**
 * His light round the edge of the phone while he has it in his hands: a bright line along the
 * glass, a glow falling off inwards, and slow folds of it drifting along the sides. At the foot it
 * wells up [foot] deep through [ground], and that is where the controls are.
 *
 * It takes no touches.
 *
 * @param colors five, round the edge in order and back to the first.
 * @param corner the radius of the glass's own corners.
 * @param spread 0 to 1, how far it has come on, from the foot up.
 * @param energy how fast it moves and how far in it reaches; 1 is him getting on with it.
 * @param flare 0 to 1, a flash that dies away: he has just touched something.
 * @param still hold one picture of it, for someone who has turned animations off.
 */
@Composable
fun Aura(
    colors: List<Color>,
    ground: Color,
    corner: Dp,
    foot: Dp,
    modifier: Modifier = Modifier,
    spread: () -> Float = { 1f },
    energy: Float = 1f,
    flare: () -> Float = { 0f },
    still: Boolean = false,
) {
    var t by remember { mutableFloatStateOf(0f) }
    val pace by rememberUpdatedState(energy)
    LaunchedEffect(still) {
        var last = -1L
        while (!still) withFrameMillis { now ->
            if (last >= 0L) t += (now - last).coerceAtMost(100L) / 1000f * pace
            last = now
        }
    }
    val light = remember { Light(AURA) }
    Canvas(modifier) {
        val on = spread().coerceIn(0f, 1f)
        if (on <= 0f) return@Canvas
        val glass = floatArrayOf(size.width, size.height)
        fun Color.rgb() = floatArrayOf(red, green, blue)
        drawRect(
            light.brush(
                buildMap {
                    put("size", glass)
                    put("dp", floatArrayOf(density))
                    put("corner", floatArrayOf(corner.toPx()))
                    put("foot", floatArrayOf(foot.toPx()))
                    put("t", floatArrayOf(t))
                    put("on", floatArrayOf(on))
                    put("lit", floatArrayOf(flare().coerceIn(0f, 1f)))
                    put("reach", floatArrayOf(0.7f + 0.3f * energy))
                    put("ground", ground.rgb())
                    for (i in 0 until 5) put("c$i", colors[i % colors.size].rgb())
                },
            ),
        )
    }
}

/**
 * All in pixels, with the origin at the top left. `d` is how far in from the glass's edge, `s` how
 * far round it. Distances are given in dp and scaled.
 */
private const val AURA = """
uniform float2 size;
uniform float dp;
uniform float corner;
uniform float foot;
uniform float t;
uniform float on;
uniform float lit;
uniform float reach;
uniform float3 ground;
uniform float3 c0;
uniform float3 c1;
uniform float3 c2;
uniform float3 c3;
uniform float3 c4;

const float TAU = 6.2831853;

// Once round the five colours for every 1.
float3 around(float at) {
    float f = fract(at) * 5.0;
    float3 c = mix(c0, c1, smoothstep(0.0, 1.0, f));
    c = mix(c, c2, smoothstep(1.0, 2.0, f));
    c = mix(c, c3, smoothstep(2.0, 3.0, f));
    c = mix(c, c4, smoothstep(3.0, 4.0, f));
    return mix(c, c0, smoothstep(4.0, 5.0, f));
}

// A fold hanging off one side: brightest along its own edge, soft inside, gone a little past it.
float fold(float across, float y, float k) {
    // Long and slender, and never the same pair of waves for two of them.
    float a = 0.5 + 0.5 * sin(y * (1.15 + 0.2 * k) + t * (0.35 + 0.07 * k) + k * 2.4);
    float b = 0.5 + 0.5 * sin(y * (2.3 - 0.25 * k) - t * (0.27 + 0.05 * k) + k * 4.1);
    float edge = (6.0 + 34.0 * a * b) * dp * reach;
    float in01 = clamp(across / edge, 0.0, 1.0);
    float body = in01 * in01 * (1.0 - smoothstep(edge * 0.94, edge * 1.1 + 2.0 * dp, across));
    return body * smoothstep(0.05, 0.6, a * b);
}

half4 main(float2 p) {
    float2 h = size * 0.5;
    float2 q = abs(p - h) - h + corner;
    float d = corner - length(max(q, 0.0)) - min(max(q.x, q.y), 0.0);
    d = max(d, 0.0);

    float2 m = (p - h) / h;
    float s = atan(m.y, m.x) / TAU;
    float3 hue = around(s + t * 0.05 + 0.06 * sin(t * 0.3 + s * TAU * 2.0));

    // The glow reaches further in some places than others, and the places move.
    float swell = 0.72 + 0.3 * sin(s * TAU * 2.0 + t * 0.8) * sin(s * TAU * 3.0 - t * 0.55) + 0.25 * lit;
    float r = 17.0 * dp * reach * max(swell, 0.35);
    float glow = 0.97 * exp(-d / (r * 0.85)) + 0.16 * exp(-d / (r * 2.6));

    float y = p.y / size.y * TAU;
    float side = fold(p.x, y, 0.0) + fold(p.x, y, 1.0) + fold(size.x - p.x, y, 2.0) + fold(size.x - p.x, y, 3.0);
    glow += side * 0.3;

    // The foot. Up at the sides, where it joins the rim, and rolling slowly in between.
    float x = p.x / size.x;
    float roll = 0.07 * sin(x * 5.0 + t * 0.7) + 0.05 * sin(x * 9.0 - t * 0.9);
    float up = (p.y - (size.y - foot)) / foot + 0.1 * (2.0 * x - 1.0) * (2.0 * x - 1.0) + roll;
    float deep = clamp(up, 0.0, 1.0);
    float well = (0.12 + 0.78 * deep * deep) * smoothstep(-0.12, 0.4, up) * (0.9 + 0.3 * lit);
    float3 wellHue = around(x * 0.55 + t * 0.04 + 0.12 * sin(x * 4.0 - t * 0.4) + 0.25 * deep);
    float veil = smoothstep(-0.26, 0.1, (p.y - (size.y - foot)) / foot);

    // It comes on from the foot upwards.
    float risen = smoothstep(0.0, 0.35, on * 1.35 - (1.0 - p.y / size.y));

    float line = exp(-d * d / (2.6 * dp * dp));
    float light = 1.0 - (1.0 - clamp(glow, 0.0, 0.96)) * (1.0 - clamp(well, 0.0, 0.92));
    float3 c = mix(hue, wellHue, clamp(well / max(glow + well, 0.001), 0.0, 1.0));
    c = mix(c, float3(1.0), line * 0.8 + 0.25 * lit * exp(-d / r));
    light = max(light, line) * risen;
    veil *= clamp(on * 2.0, 0.0, 1.0);

    // A grain finer than anyone can see, so the slopes don't show as steps.
    light = clamp(light + (fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453) - 0.5) / 160.0, 0.0, 1.0);
    float a = 1.0 - (1.0 - veil) * (1.0 - light);
    return half4(half3(c * light + ground * veil * (1.0 - light)), half(a));
}
"""
