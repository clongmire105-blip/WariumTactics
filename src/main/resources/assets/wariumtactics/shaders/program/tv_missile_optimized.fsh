#version 150

uniform sampler2D DiffuseSampler;

in vec2 texCoord;

uniform vec2 InSize;
uniform float PixelSize;
uniform float Distortion;
uniform float ScanlineStrength;
uniform float VignetteStrength;
uniform float Brightness;
uniform float Contrast;

out vec4 fragColor;

void main() {
    vec2 centered = texCoord - vec2(0.5);
    float radiusSquared = dot(centered, centered);
    vec2 uv = texCoord + centered * radiusSquared * Distortion;

    if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    vec2 pixelGrid = max(InSize / max(PixelSize, 1.0), vec2(1.0));
    vec2 sampleUv = (floor(uv * pixelGrid) + vec2(0.5)) / pixelGrid;
    vec3 source = texture(DiffuseSampler, sampleUv).rgb;
    float luminance = dot(source, vec3(0.299, 0.587, 0.114));

    float alternatingLine = step(0.5, fract(uv.y * InSize.y * 0.5));
    float scanline = 1.0 - alternatingLine * ScanlineStrength * 0.12;
    float vignette = 1.0 - smoothstep(0.18, 0.62, radiusSquared);

    float value = (luminance - 0.5) * Contrast + 0.5;
    value *= Brightness * scanline * mix(1.0, vignette, VignetteStrength);
    fragColor = vec4(vec3(clamp(value, 0.0, 1.0)), 1.0);
}
