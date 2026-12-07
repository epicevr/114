#version 150
uniform sampler2D Source;
uniform vec2 TexelStep;
in vec2 texCoord;
out vec4 fragColor;
void main() {
    vec3 color = texture(Source, texCoord).rgb * 0.227027;
    color += texture(Source, texCoord + TexelStep * 1.384615).rgb * 0.316216;
    color += texture(Source, texCoord - TexelStep * 1.384615).rgb * 0.316216;
    color += texture(Source, texCoord + TexelStep * 3.230769).rgb * 0.070270;
    color += texture(Source, texCoord - TexelStep * 3.230769).rgb * 0.070270;
    fragColor = vec4(color, 1.0);
}
