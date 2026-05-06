#version 150

uniform sampler2D Sampler0;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    // Flip Y because framebuffer textures are typically upside-down relative to screen UVs.
    vec2 uv = vec2(texCoord.x, 1.0 - texCoord.y);
    fragColor = texture(Sampler0, uv);
}
