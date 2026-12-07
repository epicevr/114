#version 150
uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float MaterialPass;
in vec2 texCoord0;
in vec4 vertexColor;
in vec3 pigmentPosition;
out vec4 fragColor;
void main(){
    vec4 paint=texture(Sampler0,texCoord0);
    if(paint.a*vertexColor.a<0.004)discard;
    // All ridges, bristles and broken colours originate in the generated oil paintings.
    // Fine detail is filtered by the sampler; there is no procedural stripe substitute.
    float lum=dot(paint.rgb,vec3(.2126,.7152,.0722));
    float grain=clamp(length(vec2(dFdx(lum),dFdy(lum))),0.,.12);
    float relief=1.0-min(grain*.16,.018);
    float quiet=0.994+0.006*cos(dot(pigmentPosition,vec3(.31,.19,.23)));
    vec3 tint=vertexColor.rgb*ColorModulator.rgb;
    float cool=clamp((tint.b-tint.r)*1.16,0.,1.);
    vec3 cold=vec3(.043,.106,.227)*(.65+lum*.75);
    vec3 pigment=mix(paint.rgb*tint,cold,cool)*relief*quiet;
    // Retain the common pass uniform for the registered renderer and resource reload contract.
    pigment*=MaterialPass<.5?1.:.998;
    fragColor=vec4(clamp(pigment,0.,1.),paint.a*vertexColor.a*ColorModulator.a);
}
