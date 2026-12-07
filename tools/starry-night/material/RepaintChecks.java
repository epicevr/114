package com.immortaladdon.vangogh.vfx;

import java.util.Arrays;

/** Independent dual-state geometry, central combat clearance and terrain-boundary checks. */
public final class RepaintChecks {
    private static long checks;private static int peak,lowPeak,peakSprites;
    private static void need(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
    private static int count(StarryScene.Frame f){return f.solid.vertexCount+f.alpha.vertexCount+f.additive.vertexCount;}
    private static long hash(StarryScene.Frame f){long hash=0;for(var m:new StarryScene.Mesh[]{f.solid,f.alpha,f.additive})for(int i=0;i<m.vertexCount*9;i++)hash=hash*31+Float.floatToIntBits(m.vertices[i]);return hash;}
    private static double energy(StarryScene.Frame f){double sum=0;for(var m:new StarryScene.Mesh[]{f.solid,f.alpha,f.additive})for(int i=8;i<m.vertexCount*9;i+=9)sum+=m.vertices[i];return sum;}
    private static void verify(StarryScene.Frame f,double radius,boolean low) {
        int total=count(f);peak=Math.max(peak,total);if(low)lowPeak=Math.max(lowPeak,total);peakSprites=Math.max(peakSprites,f.particleCount);
        need(f.particleCount<2400,"particle cap");need(f.additive.vertexCount==0,"no additive glow");need(!low||total<60000,"low mesh budget: "+total);
        for(var m:new StarryScene.Mesh[]{f.solid,f.alpha,f.additive}) {
            need(m.vertexCount%3==0,"triangles");need(m.vertexCount*9<=m.vertices.length,"capacity");
            for(int k=0;k<m.vertexCount*9;k++) {
                float value=m.vertices[k];need(Float.isFinite(value),"nonfinite");
                int lane=k%9;
                if(lane<3)need(Math.abs(value)<radius*3+20,"bounded geometry");
                else if(lane==3)need(value>=0&&value<=1,"UV U: generated atlas only; actual="+value);
                else need(value>=0&&value<=1,"normalized UV V / RGBA");
            }
            // The whole triangle, rather than just its centroid, must stay clear of the central
            // combat cylinder. Ground paint below 0.18m is deliberately permitted.
            for(int k=0;k<m.vertexCount*9;k+=27) {
                double minY=Math.min(m.vertices[k+1],Math.min(m.vertices[k+10],m.vertices[k+19]));
                double maxY=Math.max(m.vertices[k+1],Math.max(m.vertices[k+10],m.vertices[k+19]));
                if(maxY<=.18||minY>2.35)continue;
                double x=(m.vertices[k]+m.vertices[k+9]+m.vertices[k+18])/3.0,z=(m.vertices[k+2]+m.vertices[k+11]+m.vertices[k+20])/3.0;
                need(Math.hypot(x,z)>=radius*.7-.001,"upright geometry in combat cylinder: r="+Math.hypot(x,z)+" y="+minY+".."+maxY);
            }
        }
    }
    public static void main(String[] args) {
        for(boolean yellow:new boolean[]{false,true})for(boolean low:new boolean[]{false,true})for(double radius:new double[]{4,12,24,40}) {
            StarryScene scene=new StarryScene(20261207,radius,0,low,yellow,false);
            StarryScene.Frame first=scene.update(0,0,(x,z)->0);float[] retained=first.alpha.vertices;
            for(int tick:new int[]{0,1,12,24,50,72,90,105,120,140,159,160,200,320,12000}) {
                var f=scene.update(tick,0,(x,z)->0);need(f==first&&f.alpha.vertices==retained,"reused frame/buffer");verify(f,radius,low);
                if(tick>=160)need(count(f)>1000,"stable hold retains composition");
            }
            double previous=energy(scene.update(320,0,(x,z)->0));
            for(int n=1;n<=20;n++) {var f=scene.update(320,n/20.0,(x,z)->0);double now=energy(f);need(now<=previous+1e-3,"exit envelope monotonic");previous=now;}
            var gone=scene.update(340,1,(x,z)->0);need(count(gone)==0,"exact exit zero");need(gone.enclosure==0&&gone.vignette==0&&gone.ducking==0,"atmosphere zero");
            scene.setParticleBudget(0);var noSprites=scene.update(200,0,(x,z)->0);need(noSprites.particleCount==0&&count(noSprites)>1000,"adaptive budget retains main meshes");
            need(scene.update(200,Double.NaN,(x,z)->0).alpha.vertexCount==0,"invalid exit fails closed");
        }
        for(boolean yellow:new boolean[]{false,true}) {
            StarryScene a=new StarryScene(7,12,0,false,yellow,false),b=new StarryScene(7,12,90,false,yellow,false);
            var fa=a.update(200,0,(x,z)->0);var fb=b.update(200,0,(x,z)->0);
            for(var pair:new StarryScene.Mesh[][]{{fa.solid,fb.solid},{fa.alpha,fb.alpha},{fa.additive,fb.additive}}) {
                need(pair[0].vertexCount==pair[1].vertexCount,"cast yaw preserves count");
                for(int i=0;i<pair[0].vertexCount*9;i+=9) {
                    need(Math.abs(pair[0].vertices[i]+pair[1].vertices[i+2]*-1)<.00002,"yaw X to Z");
                    need(Math.abs(pair[0].vertices[i+2]+pair[1].vertices[i])<.00002,"yaw Z to -X");
                }
            }
            need(hash(fa)==hash(new StarryScene(7,12,0,false,yellow,false).update(200,0,(x,z)->0)),"deterministic same seed/time");
            long before=hash(fa);need(before!=hash(a.update(201,0,(x,z)->0)),"live hold motion");
            for(StarryScene.Ground terrain:new StarryScene.Ground[]{(x,z)->x*.14+z*.035,(x,z)->x>2?6:0,(x,z)->z>2?-6:0,(x,z)->Double.NaN}) {
                var f=new StarryScene(7,12,0,false,yellow,false).update(200,0,terrain);
                for(var m:new StarryScene.Mesh[]{f.solid,f.alpha,f.additive})for(int i=0;i<m.vertexCount*9;i++)need(Float.isFinite(m.vertices[i]),"terrain finite");
                // Flat wash/current triangles must never slope across a six-metre cliff.
                for(int i=0;i<f.alpha.vertexCount*9;i+=27) {
                    float[] v=f.alpha.vertices;double min=Math.min(v[i+1],Math.min(v[i+10],v[i+19])),max=Math.max(v[i+1],Math.max(v[i+10],v[i+19]));
                    boolean allGround=true;for(int q=0;q<3;q++){int k=i+q*9;double h=terrain.height(v[k],v[k+2]);if(!Double.isFinite(h))h=0;allGround&=Math.abs(v[k+1]-h)<.16;}
                    if(allGround)need(max-min<=1.21,"wash/current bridges a cliff");
                }
            }
        }
        long blue=hash(new StarryScene(7,12,0,false,false,false).update(200,0,(x,z)->0));
        long yellowHash=hash(new StarryScene(7,12,0,false,true,false).update(200,0,(x,z)->0));
        long river=hash(new StarryScene(7,12,0,false,false,true).update(200,0,(x,z)->0));
        need(blue!=yellowHash,"dual palette/geometry differs");need(blue!=river,"river talent changes ground paint");
        for(boolean yellow:new boolean[]{false,true}) {
            var early=new StarryScene(1,12,0,false,yellow,false).update(12,0,(x,z)->Double.NaN);
            for(int i=0;i<early.alpha.vertexCount;i++)need(early.alpha.vertices[i*9+8]==0,"missing ground cannot produce early floating wash");
            for(int tick:new int[]{1,40,90,130}) need(count(new StarryScene(1,12,0,false,yellow,false).update(tick,1,(x,z)->0))==0,"early cancellation has no remaining geometry");
        }
        System.out.println("PASS repaint checks="+checks+" peakVertices="+peak+" lowPeakVertices="+lowPeak+" peakSprites="+peakSprites+" dualStates=2 radii=4 terrainCases=4 noImageInspection=true");
    }
}
