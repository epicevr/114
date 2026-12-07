package com.immortaladdon.vangogh.vfx;

import java.lang.reflect.Method;
import java.util.Arrays;

/** Regression cases for missing terrain, flight wrapping, body orientation and stroke release. */
public final class RefinementChecks {
    private static long checks;
    private static void need(boolean value,String why) {checks++;if(!value)throw new AssertionError(why);}
    private static double energy(StarryScene.Frame f) {
        double sum=0;for(var m:new StarryScene.Mesh[]{f.solid,f.alpha,f.additive})
            for(int p=0;p<m.vertexCount*9;p+=9)sum+=m.vertices[p+8];return sum;
    }
    public static void main(String[] args)throws Exception {
        for(boolean yellow:new boolean[]{false,true})for(boolean low:new boolean[]{false,true}) {
            StarryScene s=new StarryScene(7,12,0,low,yellow,false);
            // Before the sky appears, missing terrain must produce no invented ground at all.
            var missing=s.update(30,0,(x,z)->Double.NaN);
            need(missing.alpha.vertexCount==0 && missing.solid.vertexCount==0,"no phantom floor over void");
            var ground=s.update(30,0,(x,z)->0);
            need(ground.alpha.vertexCount>0,"real floor still accepts early paint");
            var half=s.update(30,0,(x,z)->x>0?Double.NaN:0);
            for(int p=0;p<half.alpha.vertexCount*9;p+=9)
                need(half.alpha.vertices[p]<=.00001,"paint stops at unknown terrain edge");
            // Include short casts and early cancel, not only a complete 160-tick introduction.
            for(int age:new int[]{10,30,65,85,110,145,200}) {
                double previous=energy(s.update(age,0,(x,z)->0));
                for(int n=1;n<=20;n++) {
                    double current=energy(s.update(age,n/20.0,(x,z)->0));
                    need(current<=previous+.0001,"early cancel monotonically removes paint");previous=current;
                }
                need(previous==0,"early cancel returns exactly to empty scene");
            }
        }
        // Isolate the production flock at the exact wrap time of every bird. Alpha-weighted
        // positions must remain continuous even though its invisible flight origin resets.
        Method crows=YellowScene.class.getDeclaredMethod("crows",StarryScene.class,double.class,double.class);crows.setAccessible(true);
        StarryScene yellow=new StarryScene(7,12,0,false,true,false);
        for(int bird=0;bird<16;bird++) {
            double age=105+(1-yellow.random(9501+bird))/.00065;
            yellow.age=age-.001;yellow.frame.alpha.vertexCount=0;crows.invoke(null,yellow,1.0,0.0);
            float[] a=Arrays.copyOf(yellow.frame.alpha.vertices,yellow.frame.alpha.vertexCount*9);
            yellow.age=age+.001;yellow.frame.alpha.vertexCount=0;crows.invoke(null,yellow,1.0,0.0);
            float[] b=yellow.frame.alpha.vertices;
            need(a.length==yellow.frame.alpha.vertexCount*9,"flock buffer stable across flight wrap");
            double max=0;
            for(int p=0;p<a.length;p+=9)for(int k=0;k<3;k++)max=Math.max(max,Math.abs(a[p+k]*a[p+8]-b[p+k]*b[p+8]));
            need(max<.01,"flock reset invisible, weighted discontinuity="+max);
        }
        PaintCombatScene paint=new PaintCombatScene();
        paint.setGround((x,z)->.2*x+.1*z);
        paint.update(PaintCombatScene.CAFE,4,true,0,8,.6,1.8,1,20,60,0,0,0);
        need(paint.vertexCount==360,"cafe stroke coverage on actual slope");
        for(int p=0;p<paint.vertexCount*9;p+=9)
            need(Math.abs(paint.vertices[p+1]-(.2*paint.vertices[p]+.1*paint.vertices[p+2]+.028))<1e-6,"both edges hug slope");
        paint.setGround((x,z)->x>0?Double.NaN:0);
        paint.update(PaintCombatScene.CAFE,4,true,0,8,.6,1.8,1,20,60,0,0,0);
        for(int p=0;p<paint.vertexCount*9;p+=9)need(paint.vertices[p]<=0,"cafe stops at a missing edge");
        for(int seed=0;seed<40;seed++) {
            paint.update(PaintCombatScene.MARK,seed,false,8,8,.8,1.8,1,30,100,0,0,0);
            for(int p=0;p<paint.vertexCount*9;p+=27) {
                float[] v=paint.vertices;
                double ax=v[p+9]-v[p],ay=v[p+10]-v[p+1],az=v[p+11]-v[p+2];
                double bx=v[p+18]-v[p],by=v[p+19]-v[p+1],bz=v[p+20]-v[p+2];
                double nx=ay*bz-az*by,ny=az*bx-ax*bz,nz=ax*by-ay*bx;
                double x=(v[p]+v[p+9]+v[p+18])/3,z=(v[p+2]+v[p+11]+v[p+20])/3;
                double alignment=Math.abs(nx*x+nz*z)/(Math.sqrt(nx*nx+ny*ny+nz*nz)*Math.hypot(x,z));
                need(alignment>.91,"paint surface faces outward around body: "+alignment);
            }
        }
        System.out.println("PASS refinement checks="+checks+" missingTerrain=4 earlyCancel=28 flightWraps=16 radialMarkSeeds=40 sampledCafeSlope=true");
    }
}
