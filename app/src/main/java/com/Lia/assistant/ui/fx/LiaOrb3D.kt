package com.Lia.assistant.ui.fx

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.AssistantBrand
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.data.NovaOrbStyle
import com.Lia.assistant.ui.components.NovaOrb
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion

private const val LIA_ORB_AGSL = """
uniform float time;
uniform float2 resolution;
uniform half4 coreColor;
uniform half4 rimColor;
uniform half4 haloColor;
uniform float amplitude;
uniform float2 tilt;

float hash(float2 p) {
    return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453123);
}

float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + float2(1.0, 0.0));
    float c = hash(i + float2(0.0, 1.0));
    float d = hash(i + float2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(float2 p) {
    float v = 0.0;
    float a = 0.5;
    float2 shift = float2(100.0);
    float s = sin(0.5);
    float c = cos(0.5);
    mat2 rot = mat2(c, s, -s, c);
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = rot * p * 2.02 + shift;
        a *= 0.5;
    }
    return v;
}

half4 main(float2 fragCoord) {
    float minRes = min(resolution.x, resolution.y);
    float2 uv = (fragCoord - 0.5 * resolution) / (minRes * 0.5);
    float dist = length(uv);

    float angle = atan(uv.y, uv.x);
    float wobble = sin(angle * 4.0 + time * 3.0) * 0.025 * amplitude;
    float baseR = 0.60 + 0.07 * amplitude + wobble + 0.015 * sin(time * 1.5);

    // Outer halo outside sphere
    float haloFalloff = exp(-max(dist - baseR * 0.72, 0.0) * 3.4);
    half3 haloRgb = haloColor.rgb * haloFalloff * (0.48 + 0.35 * amplitude);
    float haloAlpha = clamp(haloFalloff * 0.55, 0.0, 1.0);

    if (dist > baseR) {
        return half4(haloRgb, half(haloAlpha));
    }

    // Analytic 3D sphere normal
    float2 sphereUv = uv / baseR;
    float r2 = dot(sphereUv, sphereUv);
    float nz = sqrt(max(0.0, 1.0 - r2));
    float3 normal = normalize(float3(sphereUv.x, sphereUv.y, nz));

    // Rotating internal fbm energy field
    float rotA = time * 0.35;
    float rc = cos(rotA);
    float rs = sin(rotA);
    float2 nUv = mat2(rc, -rs, rs, rc) * (sphereUv * 2.1) + float2(time * 0.14, -time * 0.10);
    float energy = fbm(nUv + fbm(nUv * 1.4));

    // Device tilt drives light direction
    float3 lightDir = normalize(float3(-0.45 + tilt.x * 0.65, -0.50 + tilt.y * 0.65, 0.82));
    float diff = max(dot(normal, lightDir), 0.0);
    float3 halfVec = normalize(lightDir + float3(0.0, 0.0, 1.0));
    float spec = pow(max(dot(normal, halfVec), 0.0), 28.0);
    float fresnel = pow(1.0 - nz, 2.6);

    half3 pearlBase = mix(rimColor.rgb * 0.45, coreColor.rgb, half(0.45 + 0.55 * energy));
    half3 lit = pearlBase * half(0.42 + 0.68 * diff + 0.30 * amplitude);
    lit += rimColor.rgb * half(fresnel * (0.85 + 0.45 * amplitude));
    lit += half3(1.0, 0.98, 0.94) * half(spec * 0.85);
    lit = mix(lit, half3(1.0, 0.96, 0.88), half(energy * (0.18 + 0.28 * amplitude)));

    float edgeAA = smoothstep(baseR, baseR - 0.025, dist);
    half3 finalRgb = mix(haloRgb, lit, half(edgeAA));
    float finalAlpha = max(edgeAA, haloAlpha);
    return half4(finalRgb, half(finalAlpha));
}
"""

@Composable
fun LiaOrb3D(
    state: NovaOrbState,
    size: Dp = 180.dp,
    amplitude: Float = 0f,
    style: NovaOrbStyle = NovaOrbStyle.NOVA,
    assistantName: String = AssistantBrand.NAME,
    modifier: Modifier = Modifier
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || style == NovaOrbStyle.ARCHER) {
        NovaOrb(
            state = state,
            size = size,
            amplitude = amplitude,
            style = style,
            assistantName = assistantName,
            modifier = modifier
        )
        return
    }

    LiaOrbAgsl(
        state = state,
        size = size,
        amplitude = amplitude,
        assistantName = assistantName,
        modifier = modifier
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun LiaOrbAgsl(
    state: NovaOrbState,
    size: Dp,
    amplitude: Float,
    assistantName: String,
    modifier: Modifier
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val tilt by rememberDeviceTilt()
    val smoothAmp by animateFloatAsState(
        targetValue = if (reducedMotion) 0f else amplitude.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 70),
        label = "agslAmp"
    )

    val coreColor: Color
    val rimColor: Color
    val haloColor: Color
    val speed: Float
    when (state) {
        NovaOrbState.IDLE -> {
            coreColor = colors.lotus
            rimColor = Color(0xFF9F7AEA)
            haloColor = Color(0xFF6B46C1)
            speed = 0.7f
        }
        NovaOrbState.LISTENING -> {
            coreColor = colors.lagoon
            rimColor = Color(0xFF7AF2E8)
            haloColor = colors.lagoon
            speed = 1.15f
        }
        NovaOrbState.THINKING -> {
            coreColor = colors.accent
            rimColor = colors.lotus
            haloColor = Color(0xFF8B5CF6)
            speed = 2.1f
        }
        NovaOrbState.SPEAKING -> {
            coreColor = colors.accent
            rimColor = colors.lotus
            haloColor = colors.accentSecondary
            speed = 1.5f
        }
        NovaOrbState.CONNECTING -> {
            coreColor = colors.accentSecondary
            rimColor = colors.accent
            haloColor = colors.accent
            speed = 1.7f
        }
        NovaOrbState.ERROR -> {
            coreColor = colors.error
            rimColor = colors.error.copy(alpha = 0.6f)
            haloColor = colors.error
            speed = 0.35f
        }
    }

    var shaderTime by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(reducedMotion, speed) {
        if (reducedMotion) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
                    shaderTime += dt * speed
                }
                lastNanos = nanos
            }
        }
    }

    val shader = remember { RuntimeShader(LIA_ORB_AGSL) }
    val brush = remember(shader) { ShaderBrush(shader) }

    Canvas(
        modifier = modifier
            .size(size)
            .semantics {
                contentDescription = "$assistantName status: ${state.label}"
            }
    ) {
        shader.setFloatUniform("time", if (reducedMotion) 1.0f else shaderTime)
        shader.setFloatUniform("resolution", this.size.width, this.size.height)
        shader.setColorUniform("coreColor", android.graphics.Color.valueOf(coreColor.red, coreColor.green, coreColor.blue, 1f))
        shader.setColorUniform("rimColor", android.graphics.Color.valueOf(rimColor.red, rimColor.green, rimColor.blue, 1f))
        shader.setColorUniform("haloColor", android.graphics.Color.valueOf(haloColor.red, haloColor.green, haloColor.blue, 1f))
        shader.setFloatUniform("amplitude", smoothAmp)
        shader.setFloatUniform("tilt", if (reducedMotion) 0f else tilt.x, if (reducedMotion) 0f else tilt.y)
        drawRect(brush = brush)
    }
}
