#version 150
uniform sampler2D PigmentAtlas;
uniform sampler2D TerrainDepth;
uniform sampler2D EasterPortrait;
uniform float PortraitReveal;
uniform mat4 InverseClip;
uniform vec3 CameraPosition;
uniform vec4 DomainOriginRadius;
uniform vec4 CanvasState; // opacity, warm palette, caster yaw, portrait (0 none / 1 night / 2 day)
in vec2 texCoord;
out vec4 fragColor;
const float PI=3.141592653589793;

// Two offset reads crossfade away from each other's wrap. Neither nonperiodic
// source edge contributes at its own seam. The value and first derivative close.
vec4 periodicPaint(float phase,float row,bool gold){
    float a=fract(phase),b=fract(phase+.5);
    float weight=.5-.5*cos(2.*PI*a);
    float lo=gold?.505859375:.005859375;
    vec2 x=vec2(lo+a*.48828125,.005859375+row*.23828125);
    vec2 y=vec2(lo+b*.48828125,.005859375+row*.23828125);
    // Explicit gradients avoid a false enormous mip footprint at fract's wrap.
    // atan itself jumps by a full turn at the rear meridian. Take the shortest
    // periodic derivative so that crossing it does not select a blurred mip stripe.
    float phaseDx=dFdx(phase),phaseDy=dFdy(phase);
    phaseDx-=floor(phaseDx+.5);phaseDy-=floor(phaseDy+.5);
    vec2 dx=vec2(phaseDx*.48828125,dFdx(row)*.23828125);
    vec2 dy=vec2(phaseDy*.48828125,dFdy(row)*.23828125);
    return mix(textureGrad(PigmentAtlas,y,dx,dy),textureGrad(PigmentAtlas,x,dx,dy),weight);
}
void main(){
    vec2 clip=texCoord*2.-1.;
    vec4 farPoint=InverseClip*vec4(clip,1.,1.);
    vec3 ray=normalize(farPoint.xyz/farPoint.w-CameraPosition);
    float elevation=asin(clamp(ray.y,-1.,1.));
    float phase=(atan(ray.x,ray.z)+CanvasState.z)/(2.*PI);
    float row=.5+.37*sin(elevation*1.8+sin(phase*2.*PI)*.15);
    vec4 blue=periodicPaint(phase,row,false);
    vec4 gold=periodicPaint(phase+.12,row,true);
    float warm=CanvasState.y;
    float high=smoothstep(-.12,.95,ray.y);
    vec3 night=mix(vec3(.055,.112,.235),vec3(.028,.047,.115),high);
    vec3 day=mix(vec3(.15,.39,.43),vec3(.065,.25,.34),high);
    vec3 base=mix(night,day,warm);
    // Fade azimuthal texture at the poles, where all longitudes meet.
    float detail=(1.-smoothstep(.80,.995,abs(ray.y)))*.31;
    vec3 pigment=mix(blue.rgb,blue.rgb*.50+gold.rgb*.40,warm);
    vec3 color=base+pigment*detail;
    // A fixed world-oriented disc in the zenith opening; never attached to screen UV.
    // Its circular feather leaves no rectangular image corners on the sky.
    if(CanvasState.w>.5 && ray.y>.65){
        float cs=cos(CanvasState.z),sn=sin(CanvasState.z);
        vec2 tangent=vec2(-cs*ray.x-sn*ray.z,-sn*ray.x+cs*ray.z)/max(ray.y,.001);
        vec2 uv=.5+tangent/(2.*.52);
        float edge=1.-smoothstep(.47,.51,length(uv-.5));
        float reveal=PortraitReveal*PortraitReveal*(3.-2.*PortraitReveal);
        vec3 portrait=texture(EasterPortrait,clamp(uv,vec2(0.),vec2(1.))).rgb;
        color=mix(color,portrait,edge*reveal);
    }
    float depth=texture(TerrainDepth,texCoord).r;
    float keepFloor=0.;
    if(depth<.999999){
        vec4 pos=InverseClip*vec4(clip,depth*2.-1.,1.);
        vec3 local=pos.xyz/pos.w-DomainOriginRadius.xyz;
        float radial=length(local.xz)/DomainOriginRadius.w;
        // Preserve the real nearby walking surface. Upright walls and the far
        // world become the painting; original depth remains untouched for actors.
        vec3 normal=normalize(cross(dFdx(local),dFdy(local)));
        float top=smoothstep(.60,.85,abs(normal.y));
        keepFloor=(1.-smoothstep(.60,.96,radial))*top*(1.-smoothstep(1.25,2.0,local.y));
    }
    fragColor=vec4(color,CanvasState.x*(1.-keepFloor));
}
