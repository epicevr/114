#version 150
uniform sampler2D Sampler0;
uniform sampler2D SceneDepth;
uniform vec4 ColorModulator;
uniform vec2 TargetSize;
in vec2 texCoord0;
in vec4 vertexColor;
out vec4 fragColor;
float bristle(float phase) {
    float footprint = fwidth(phase);
    return cos(phase) * exp(-0.55 * footprint * footprint);
}

vec4 loadedBrush(vec2 uv, vec4 tint) {
    float along = uv.x - 2.0;
    // Every longitudinal field repeats after eight units, matching closed river UV 2..10.
    float phase = along * 0.78539816339;
    float across = uv.y * 2.0 - 1.0;
    float bend = 0.026 * sin(phase * 3.0) + 0.013 * sin(phase * 7.0 + 1.2);
    float bristles = across + bend;
    float longLoad = 0.5 + 0.5 * sin(phase * 2.0 + 0.42 * sin(phase * 4.0));
    float edge = 0.91 + 0.042 * sin(phase * 4.0) + 0.020 * sin(phase * 11.0);
    float footprint = max(fwidth(across), 0.008);
    float coverage = 1.0 - smoothstep(edge - 0.11 - footprint, edge + footprint, abs(bristles));
    float broadRidge = bristle(bristles * 23.0 + 0.48 * sin(phase * 3.0));
    float fineRidge = bristle(bristles * 91.0 + 0.65 * sin(phase * 5.0));
    float flank = bristle(bristles * 23.0 + 1.35 + 0.48 * sin(phase * 3.0));
    float dry = smoothstep(0.35, 0.94, abs(across)) * (0.35 + 0.30 * longLoad);
    coverage *= 1.0 - dry * pow(max(0.0, -fineRidge), 3.0) * 0.68;
    float load = 0.88 + 0.15 * longLoad + 0.13 * broadRidge + 0.055 * fineRidge + 0.075 * flank;
    vec3 pigment = tint.rgb * load;
    float crest = pow(max(0.0, broadRidge), 7.0) * (0.035 + 0.045 * longLoad);
    pigment += (vec3(0.95, 0.94, 0.82) - tint.rgb) * crest;
    pigment += vec3(0.026, 0.006, -0.018) * (longLoad - 0.5);
    return vec4(clamp(pigment, 0.0, 1.0), tint.a * coverage);
}

void main() {
    float sceneDepth = texture(SceneDepth, gl_FragCoord.xy / TargetSize).r;
    if (gl_FragCoord.z > sceneDepth + 0.00002) discard;
    vec4 color = texCoord0.x > 1.5 ? loadedBrush(texCoord0, vertexColor * ColorModulator)
                                 : texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
    if (color.a < 0.003) discard;
    fragColor = color;
}
