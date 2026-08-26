#version 150

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

uniform vec2 InSize;
uniform float Time;
uniform float NoiseScale;
uniform float ScanlineStrength;
uniform float RollStrength;

out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
}

float hash3(vec3 p) {
    return fract(sin(dot(p, vec3(12.9898, 78.233, 37.719))) * 43758.5453123);
}

void main() {
    vec2 uv = texCoord;

    // The Time uniform is driven by Minecraft's post-chain. It gives the static a
    // cheap animated-GIF feel without drawing hundreds of GUI rectangles each frame.
    float frame = floor(Time * 60.0);

    // Very small vertical sync roll, like a bad analog TV feed.
    uv.y = fract(uv.y + sin(Time * 13.0) * RollStrength + frame * 0.0017);

    // Horizontal tearing bands. This is intentionally quantized by scanline groups.
    float band = floor(uv.y * 72.0);
    float tear = (hash(vec2(band, floor(frame * 0.25))) - 0.5) * 0.020;
    uv.x = fract(uv.x + tear);

    vec2 screenSize = max(InSize, vec2(1.0));
    float scale = max(NoiseScale, 1.0);

    // Coarse blocky snow + fine snow. The two layers stop the static from looking
    // like a single uniform random texture.
    vec2 coarseCell = floor(uv * screenSize / scale + vec2(frame * 7.0, frame * 3.0));
    vec2 fineCell = floor(uv * screenSize + vec2(frame * 19.0, frame * 11.0));

    float coarse = hash(coarseCell);
    float fine = hash3(vec3(fineCell, frame));
    float snow = mix(coarse, fine, 0.42);

    // Occasional brighter flecks, similar to the uploaded TV-static reference.
    float sparkle = step(0.965, hash3(vec3(fineCell * 0.5, frame + 17.0)));
    snow = mix(snow, 1.0, sparkle * 0.45);

    // Scanline darkening.
    float scan = 0.5 + 0.5 * sin(uv.y * screenSize.y * 3.14159265);
    snow *= 1.0 - ScanlineStrength * 0.20 * scan;

    // Slight vignette so the post-pincushion frame does not look flat.
    vec2 c = texCoord - vec2(0.5);
    float r2 = dot(c, c);
    float vignette = smoothstep(0.62, 0.18, r2);
    snow *= mix(0.82, 1.0, vignette);

    // Keep it gray/monochrome and a bit dimmer than full white noise.
    float gray = clamp(snow * 0.92 + 0.04, 0.0, 1.0);
    fragColor = vec4(vec3(gray), 1.0);
}
