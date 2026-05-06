#version 150

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

uniform vec2 InSize;

// Note: Minecraft sometimes updates a uniform named "Time" automatically for post-effects.
// If it is not updated, it will just stay at 0 and the effect becomes static (still fine).
uniform float Time;

uniform float distortion;
uniform float scanlineStrength;
uniform float noiseStrength;
uniform float chromaAberration;
uniform float vignetteStrength;
uniform float brightness;
uniform float contrast;
uniform float rollStrength;

out vec4 fragColor;

float hash(vec2 p) {
    // Cheap, deterministic noise.
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

void main() {
    vec2 uv = texCoord;

    // Subtle vertical roll / sync drift.
    uv.y += sin(Time * 2.0) * rollStrength;

    // Pincushion / CRT-style distortion.
    vec2 c = uv - vec2(0.5);
    float r2 = dot(c, c);
    uv += c * r2 * distortion;

    // Hard clamp to black outside the distorted screen area.
    if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    // Horizontal sync jitter by scanline.
    float line = floor(uv.y * InSize.y);
    float jitter = (hash(vec2(Time * 4.0, line)) - 0.5) * noiseStrength * 0.004;
    uv.x += jitter;

    // Chromatic aberration (very subtle).
    vec2 ca = c * (chromaAberration * (r2 * 2.0));
    float r = texture(DiffuseSampler, uv + ca).r;
    float g = texture(DiffuseSampler, uv).g;
    float b = texture(DiffuseSampler, uv - ca).b;
    vec3 col = vec3(r, g, b);

    // Scanlines: modulate brightness per horizontal line.
    float ypx = uv.y * InSize.y;
    float scan = 0.5 + 0.5 * sin(ypx * 3.14159265);
    col *= 1.0 - scanlineStrength * 0.12 * scan;

    // Fine grain.
    col += (hash(vec2(floor(uv.x * InSize.x), floor(uv.y * InSize.y)) + Time * 60.0) - 0.5) * noiseStrength * 0.10;

    // Contrast / brightness.
    col = (col - 0.5) * contrast + 0.5;
    col *= brightness;

    // Vignette.
    float vign = smoothstep(0.50, 0.18, r2);
    col *= mix(1.0, vign, vignetteStrength);

    // Slight desat for a CCTV feel.
    float luma = dot(col, vec3(0.299, 0.587, 0.114));
    col = mix(col, vec3(luma), 0.10);

    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
