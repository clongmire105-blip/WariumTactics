#version 150

uniform sampler2D Sampler0;

in vec2 texCoord;

uniform vec2 InSize;
uniform float Time;

uniform float distortion;
uniform float scanlineStrength;
uniform float noiseStrength;
uniform float chromaAberration;
uniform float vignetteStrength;

out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

void main() {
    // Flip Y because framebuffer textures are typically upside-down relative to screen UVs.
    vec2 uv = vec2(texCoord.x, 1.0 - texCoord.y);

    // Pincushion / CRT-style distortion.
    vec2 c = uv - vec2(0.5);
    float r2 = dot(c, c);
    uv += c * r2 * distortion;

    // Hard clamp outside the warped "screen".
    if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    // Slight horizontal sync jitter per scanline.
    float line = floor(uv.y * InSize.y);
    float jitter = (hash(vec2(Time * 4.0, line)) - 0.5) * noiseStrength * 0.010;
    uv.x += jitter;

    // Chromatic aberration.
    vec2 ca = c * (chromaAberration * (r2 * 2.0));
    float r = texture(Sampler0, uv + ca).r;
    float g = texture(Sampler0, uv).g;
    float b = texture(Sampler0, uv - ca).b;
    vec3 col = vec3(r, g, b);

    // Scanlines.
    float ypx = uv.y * InSize.y;
    float scan = 0.5 + 0.5 * sin(ypx * 3.14159265);
    col *= 1.0 - scanlineStrength * 0.22 * scan;

    // Fine grain.
    col += (hash(vec2(floor(uv.x * InSize.x), floor(uv.y * InSize.y)) + Time * 60.0) - 0.5) * noiseStrength * 0.18;

    // Vignette.
    float vign = smoothstep(0.50, 0.18, r2);
    col *= mix(1.0, vign, vignetteStrength);

    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
