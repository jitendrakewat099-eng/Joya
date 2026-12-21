package com.Lia.assistant.ui.fx

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
import com.Lia.assistant.ui.theme.rememberDeviceTilt

private const val ORB_AGSL_SHADER = """
uniform float uTime;
uniform float2 uResolution;
uniform float3 uCoreColor;
uniform float3 uRimColor;
uniform float3 uHaloColor;
uniform float uAmplitude;
uniform float2 uTilt;

float hash(float2 p) {
    return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453123);
}

float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash(i + float2(0.0, 0.0)), hash(i + float2(1.0, 0.0)), u.x),
        mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), u.x),
        u.y
    );
}

float fbm(float2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = p * 2.05 + float2(1.7, 9.2);
        a *= 0.5;
    }
    return v;
}

half4 main(float2 fragCoord) {
    float2 uv = (fragCoord - 0.5 * uResolution) / min(uResolution.x, uResolution.y);
    float d = length(uv);
    float wobble = sin(atan(uv.y, uv.x) * 6.0 + uTime * 2.4) * 0.012 * uAmplitude;
    float radius = 0.31 + uAmplitude * 0.032 + wobble;

    // Soft outer halo
    float halo = exp(-max(d - radius, 0.0) * 8.5) * (0.48 + 0.35 * uAmplitude);
    float3 col = uHaloColor * halo;
    float alpha = clamp(halo, 0.0, 1.0);

    if (d < radius) {
        float2 p = uv / radius;
        float z = sqrt(max(1.0 - dot(p, p), 0.0));
        float3 normal = normalize(float3(p, z));

        float3 lightDir = normalize(float3(-0.35 + uTilt.x * 0.65, -0.45 + uTilt.y * 0.55, 0.85));
        float diff = max(dot(normal, lightDir), 0.0);
        float3 halfVec = normalize(lightDir + float3(0.0, 0.0, 1.0));
        float spec = pow(max(dot(normal, halfVec), 0.0), 28.0);
        float fresnel = pow(1.0 - z, 2.6);

        float2 flowUv = p * 2.1 + float2(uTime * 0.35, -uTime * 0.28);
        float energy = fbm(flowUv + fbm(flowUv * 0.8 - uTime * 0.2));

        float3 interior = mix(uHaloColor * 0.55, uCoreColor, smoothstep(0.2, 0.82, energy));
        float3 lit = interior * (0.48 + 0.72 * diff) + uCoreColor * (0.28 * uAmplitude);
        lit += uRimColor * fresnel * (0.95 + 0.4 * uAmplitude);
        lit += float3(1.0, 0.98, 0.95) * spec * 0.75;

        float edgeAA = smoothstep(radius, radius - 0.012, d);
        col = mix(col, lit, edgeAA);
        alpha = max(alpha, edgeAA);
    }

    return half4(clamp(col, 0.0, 1.0) * alpha, alpha);
}
"""

@Composable
fun LiaOrb3D(
    state: NovaOrbState,
    size: Dp = 200.dp,
    amplitude: Float = 0f,
    style: NovaOrbStyle = NovaOrbStyle.NOVA,
    assistantName: String = AssistantBrand.NAME,
    modifier: Modifier = Modifier
) {
    if (style != NovaOrbStyle.NOVA || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        NovaOrb(
            state = state,
            style = style,
            size = size,
            amplitude = amplitude,
            assistantName = assistantName,
            modifier = modifier
        )
        return
    }
    LiaOrb3DShader(
        state = state,
        size = size,
        amplitude = amplitude,
        assistantName = assistantName,
        modifier = modifier
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun LiaOrb3DShader(
    state: NovaOrbState,
    size: Dp,
    amplitude: Float,
    assistantName: String,
    modifier: Modifier
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val tilt by rememberDeviceTilt(enabled = !reducedMotion)

    val (coreColor, rimColor, haloColor) = when (state) {
        NovaOrbState.IDLE -> Triple(colors.lotus, colors.accent, colors.edgeViolet)
        NovaOrbState.LISTENING -> Triple(colors.lagoon, colors.textPrimary, colors.lagoon)
        NovaOrbState.THINKING -> Triple(colors.edgeViolet, colors.lagoon, colors.lotus)
        NovaOrbState.SPEAKING -> Triple(colors.accent, colors.lotus, colors.accentSecondary)
        NovaOrbState.CONNECTING -> Triple(colors.accentSecondary, colors.accent, colors.warning)
        NovaOrbState.ERROR -> Triple(colors.error, colors.error.copy(alpha = 0.6f), colors.error)
    }

    val speed = when (state) {
        NovaOrbState.THINKING -> 2.1f
        NovaOrbState.SPEAKING -> 1.6f
        NovaOrbState.CONNECTING -> 2.4f
        NovaOrbState.LISTENING -> 1.25f
        NovaOrbState.ERROR -> 0.4f
        NovaOrbState.IDLE -> 0.75f
    }

    val transition = rememberInfiniteTransition(label = "orb3dTime")
    val animTime by transition.animateFloat(
        initialValue = 0f,
        targetValue = 62.8318f,
        animationSpec = infiniteRepeatable(tween(42_000, easing = LinearEasing), RepeatMode.Restart),
        label = "uTime"
    )
    val shader = remember { RuntimeShader(ORB_AGSL_SHADER) }

    Canvas(
        modifier = modifier
            .size(size)
            .semantics {
                contentDescription = "$assistantName status:${state.name.lowercase()}"
            }
    ) {
        shader.setFloatUniform("uTime", if (reducedMotion) 1.2f else animTime * speed)
        shader.setFloatUniform("uResolution", this.size.width, this.size.height)
        shader.setFloatUniform("uCoreColor", coreColor.red, coreColor.green, coreColor.blue)
        shader.setFloatUniform("uRimColor", rimColor.red, rimColor.green, rimColor.blue)
        shader.setFloatUniform("uHaloColor", haloColor.red, haloColor.green, haloColor.blue)
        shader.setFloatUniform("uAmplitude", if (reducedMotion) 0f else amplitude.coerceIn(0f, 1f))
        shader.setFloatUniform("uTilt", if (reducedMotion) 0f else tilt.x, if (reducedMotion) 0f else tilt.y)

        drawRect(brush = ShaderBrush(shader))
    }
}
