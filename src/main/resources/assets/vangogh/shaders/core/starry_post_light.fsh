#version 150
uniform sampler2D SceneColor;
uniform sampler2D SceneDepth;
uniform mat4 InverseViewProjection;
uniform int LightCount;
uniform vec4 LightPosRadius[16];
uniform vec4 LightColorEnergy[16];
uniform float LightStrength;
in vec2 texCoord;
out vec4 fragColor;
void main() {
    vec4 base = texture(SceneColor, texCoord);
    float depth = texture(SceneDepth, texCoord).r;
    if (depth >= 0.999999 || LightStrength <= 0.0) { fragColor = base; return; }
    vec4 positionH = InverseViewProjection * vec4(texCoord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec3 position = positionH.xyz / positionH.w;
    vec3 surface = cross(dFdx(position), dFdy(position));
    vec3 normal = surface / max(length(surface), 0.000001);
    if (dot(normal, -position) < 0.0) normal = -normal;
    vec3 light = vec3(0.0);
    for (int i = 0; i < 16; i++) {
        if (i >= LightCount) break;
        vec3 delta = LightPosRadius[i].xyz - position;
        float distanceToLight = length(delta);
        float reach = max(LightPosRadius[i].w, 0.001);
        float attenuation = max(0.0, 1.0 - distanceToLight / reach);
        attenuation = attenuation * attenuation * (3.0 - 2.0 * attenuation);
        float facing = 0.26 + 0.74 * max(0.0, dot(normal, delta / max(distanceToLight, 0.001)));
        light += LightColorEnergy[i].rgb * LightColorEnergy[i].a * attenuation * facing;
    }
    // Add a bounded surface response, retaining the captured colour and high-frequency paint.
    vec3 response = (base.rgb * 0.78 + vec3(0.055)) * light * LightStrength;
    fragColor = vec4(clamp(base.rgb + response, 0.0, 1.0), base.a);
}
