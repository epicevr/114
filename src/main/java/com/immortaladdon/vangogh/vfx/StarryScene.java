package com.immortaladdon.vangogh.vfx;

/** Client-only reusable scene data. All appearance is authored by the new oil-painting composition. */
public final class StarryScene {
    public static final int INTRO_TICKS=160,EXIT_TICKS=20,MAX_PARTICLES=2400,STRIDE=9;
    public static final int SOLID=0,ALPHA=1,ADDITIVE=2;
    public interface Ground {
        double height(double x,double z);
        default boolean hasSurfaces(){return false;}
        default void surfaces(double x0,double z0,double x1,double z1,GroundProjection.SurfaceConsumer consumer){}
        default double sceneryVisibility(){return 1;}
    }
    public static final class Mesh {
        public final float[] vertices;public int vertexCount;
        Mesh(int capacity){vertices=new float[capacity*STRIDE];}
    }
    public static final class Frame {
        public final Mesh solid=new Mesh(6),alpha=new Mesh(262144),additive=new Mesh(6);
        public int particleCount,skyEnd,groundEnd;public float enclosure,vignette,ducking;public String phase="ground";
    }
    final Frame frame=new Frame();final long seed;final double radius,cy,sy;
    final boolean lowQuality,yellow,river;
    double age,exit,fade;int decorationBudget=2400;
    private Ground ground;private final PaintedDomain painting=new PaintedDomain();
    private final GroundProjection projection=new GroundProjection();
    public StarryScene(long seed,double radius,float yaw,boolean low){this(seed,radius,yaw,low,false,false);}
    public StarryScene(long seed,double radius,float yaw,boolean low,boolean yellow,boolean river){
        this.seed=seed;this.radius=Double.isFinite(radius)?Math.max(4,Math.min(40,radius)):12;
        double a=Math.toRadians(Float.isFinite(yaw)?yaw:0);cy=Math.cos(a);sy=Math.sin(a);
        lowQuality=low;this.yellow=yellow;this.river=river;
    }
    public void setParticleBudget(int max){decorationBudget=Math.max(0,Math.min(MAX_PARTICLES-1,max));}
    public Frame update(double ageTicks,double exitProgress,Ground ground){
        age=Double.isFinite(ageTicks)?Math.max(0,ageTicks):0;exit=Double.isFinite(exitProgress)?clamp(exitProgress):1;
        fade=1-smooth(exit);this.ground=ground;
        frame.solid.vertexCount=frame.alpha.vertexCount=frame.additive.vertexCount=frame.particleCount=0;
        frame.skyEnd=frame.groundEnd=0;
        frame.phase=age<24?"ground":age<65?"underpaint":age<105?"landscape":age<160?"painted-sky":"idle";
        frame.enclosure=(float)(fade*smooth(span(age,20,85))*.86);
        frame.vignette=(float)(fade*smooth(span(age,20,85))*.18);frame.ducking=(float)(fade*smooth(span(age,20,60))*.65);
        if(age>0&&fade>0)painting.render(this);return frame;
    }
    double layer(double begin,double end){return 1-smooth(span(exit,begin,end));}
    boolean surfaceGround(){return ground!=null&&ground.hasSurfaces();}
    double sceneryVisibility(){return ground==null?1:ground.sceneryVisibility();}
    void projectGround(int first,double lift){if(surfaceGround())projection.project(frame.alpha,first,lift,ground);}
    double height(double x,double z){
        if(ground==null)return 0;
        double h=ground.height(-x*cy-z*sy,-x*sy+z*cy);return Double.isFinite(h)?h:Double.NaN;
    }
    void vertex(double x,double y,double z,double u,double v,double r,double g,double b,double a){
        Mesh m=frame.alpha;if(m.vertexCount>=m.vertices.length/STRIDE)throw new IllegalStateException("painting vertex budget");
        int p=m.vertexCount++*STRIDE;float[] f=m.vertices;
        f[p]=(float)(-x*cy-z*sy);f[p+1]=(float)y;f[p+2]=(float)(-x*sy+z*cy);
        f[p+3]=(float)u;f[p+4]=(float)v;f[p+5]=(float)clamp(r);f[p+6]=(float)clamp(g);f[p+7]=(float)clamp(b);f[p+8]=(float)clamp(a);
    }
    void quad(int tile,double x0,double y0,double z0,double x1,double y1,double z1,
              double x2,double y2,double z2,double x3,double y3,double z3,
              double u0,double u1,double v0,double v1,double r,double g,double b,double a){
        if(!Double.isFinite(x0+y0+z0+x1+y1+z1+x2+y2+z2+x3+y3+z3))return;
        double l=OilBrush.u(tile,u0),h=OilBrush.u(tile,u1),lo=OilBrush.v(tile,v0),hi=OilBrush.v(tile,v1);
        vertex(x0,y0,z0,l,lo,r,g,b,a);vertex(x1,y1,z1,h,lo,r,g,b,a);vertex(x2,y2,z2,h,hi,r,g,b,a);
        vertex(x0,y0,z0,l,lo,r,g,b,a);vertex(x2,y2,z2,h,hi,r,g,b,a);vertex(x3,y3,z3,l,hi,r,g,b,a);
    }
    double random(int index){long v=seed+(long)index*0x9E3779B97F4A7C15L;v=(v^(v>>>30))*0xBF58476D1CE4E5B9L;v=(v^(v>>>27))*0x94D049BB133111EBL;return ((v^(v>>>31))>>>11)*0x1.0p-53;}
    static double clamp(double t){return Math.max(0,Math.min(1,t));}
    static double span(double t,double a,double b){return clamp((t-a)/(b-a));}
    static double smooth(double t){return t*t*(3-2*t);}
}
