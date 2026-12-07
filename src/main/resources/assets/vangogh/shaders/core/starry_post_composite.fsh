#version 150
uniform sampler2D Bloom;
uniform float BloomStrength;
in vec2 texCoord;
out vec4 fragColor;
void main() {
    fragColor = vec4(texture(Bloom, texCoord).rgb * BloomStrength, 0.0);
}
