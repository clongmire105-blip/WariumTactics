#version 150

in vec3 Position;
in vec2 UV0;

out vec2 texCoord;

void main() {
    // Position is supplied in CLIP SPACE (-1..+1).
    gl_Position = vec4(Position, 1.0);
    texCoord = UV0;
}
