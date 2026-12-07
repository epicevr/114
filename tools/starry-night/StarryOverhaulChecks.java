import com.immortaladdon.vangogh.vfx.StarryScene;
import java.lang.reflect.*;
import java.util.*;

/** Whole-orbit and late-duration regression checks over emitted production geometry. */
public final class StarryOverhaulChecks {
    static long checks; static int peak,lowPeak,particles;
    static void need(boolean ok,String msg){checks++;if(!ok)throw new AssertionError(msg);}
    static double energy(StarryScene.Frame f){double v=0;for(var m:new StarryScene.Mesh[]{f.alpha,f.additive})for(int i=8;i<m.vertexCount*9;i+=9)v+=m.vertices[i];return v;}
    static void coverage(StarryScene scene,String component)throws Exception{
        var f=scene.update(300,0,(x,z)->0);f.alpha.vertexCount=f.additive.vertexCount=0;
        Method method=StarryScene.class.getDeclaredMethod(component);method.setAccessible(true);method.invoke(scene);
        int[] sectors=new int[24];
        for(var mesh:new StarryScene.Mesh[]{f.alpha,f.additive})for(int i=0;i<mesh.vertexCount*9;i+=9){
            float[] v=mesh.vertices;if(v[i+8]<.05||v[i+1]<.2)continue;
            double az=Math.atan2(v[i],v[i+2]);int sector=(int)Math.floor((az+Math.PI)/(Math.PI*2)*24)%24;
            sectors[sector]++;
        }
        for(int i=0;i<24;i++)need(sectors[i]>8,component+" empty azimuth sector "+i+" count="+sectors[i]);
        System.out.println(component+" 24-sector minimum vertices="+Arrays.stream(sectors).min().getAsInt());
    }
    public static void main(String[] args)throws Exception{
        for(boolean low:new boolean[]{false,true}){
            StarryScene scene=new StarryScene(20261207,12,37,low);
            for(String part:new String[]{"paintedSky","landscape","starRiver"})coverage(scene,part);
            double reference=energy(scene.update(160,0,(x,z)->0));
            for(int tick=1;tick<=340;tick++){
                var f=scene.update(tick,tick>320?(tick-320)/20.0:0,(x,z)->0);
                int count=f.alpha.vertexCount+f.additive.vertexCount+f.solid.vertexCount;
                peak=Math.max(peak,count);if(low)lowPeak=Math.max(lowPeak,count);particles=Math.max(particles,f.particleCount);
                need(f.particleCount<2400,"sprite cap");need(!low||count<=40000,"low geometry budget "+count);
                if(tick>=160&&tick<=320)need(energy(f)>reference*.95,"late-time scene vanished at "+tick);
                for(var m:new StarryScene.Mesh[]{f.solid,f.alpha,f.additive}){
                    need(m.vertexCount*9<=m.vertices.length,"capacity");
                    for(int i=0;i<m.vertexCount*9;i++){float v=m.vertices[i];need(Float.isFinite(v),"nonfinite");if(i%9>=3)need(v>=0&&v<=1,"UV/tint");}
                }
                if(tick==340)need(count==0,"exit left geometry");
            }
            for(double radius:new double[]{4,24,40}){
                var f=new StarryScene(7,radius,180,low).update(300,0,(x,z)->Math.sin(x*.2)*2);
                need(f.alpha.vertexCount*9<=f.alpha.vertices.length,"large terrain capacity");
            }
            scene.setParticleBudget(0);var f=scene.update(300,0,(x,z)->0);
            need(f.particleCount==0&&f.alpha.vertexCount>3000,"core composition survives adaptive sprite removal");
            double full=energy(f),half=energy(scene.update(300,.5,(x,z)->0));need(Math.abs(half/full-.5)<.0001,"synchronized half fade");
        }
        System.out.println("PASS overhaul checks="+checks+" peakVertices="+peak+" lowPeakVertices="+lowPeak+" peakSprites="+particles+" fullDurationTicks=340 sectors=24");
    }
}
