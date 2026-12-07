import com.immortaladdon.vangogh.vfx.StarryScene;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/** Checks visible-material invariants and terrain seams in the production mesh. */
public final class StarryPainterlyChecks {
    private static int checks;
    private static void need(boolean condition,String message) {
        checks++; if(!condition)throw new AssertionError(message);
    }
    private static StarryScene.Frame part(String name,boolean low,double age,StarryScene.Ground terrain)throws Exception {
        StarryScene scene=new StarryScene(20261207,12,0,low);
        StarryScene.Frame frame=scene.update(age,0,terrain);
        frame.alpha.vertexCount=frame.additive.vertexCount=frame.solid.vertexCount=frame.particleCount=0;
        Method method=StarryScene.class.getDeclaredMethod(name);method.setAccessible(true);method.invoke(scene);
        return frame;
    }
    private static double paintedArea(StarryScene.Mesh mesh) {
        double sum=0;
        for(int n=0;n<mesh.vertexCount;n+=3) {
            float[] v=mesh.vertices;int a=n*9,b=a+9,c=a+18;
            double x=v[b]-v[a],y=v[b+1]-v[a+1],z=v[b+2]-v[a+2];
            double u=v[c]-v[a],w=v[c+1]-v[a+1],q=v[c+2]-v[a+2];
            double nx=y*q-z*w,ny=z*u-x*q,nz=x*w-y*u;
            sum+=Math.sqrt(nx*nx+ny*ny+nz*nz)*.5*(v[a+8]+v[b+8]+v[c+8])/3;
        }
        return sum;
    }
    public static void main(String[] args)throws Exception {
        boolean metrics=args.length>0 && args[0].equals("--metrics");
        for(boolean low:new boolean[]{false,true}) {
            StarryScene.Frame ground=part("groundBloom",low,200,(x,z)->x*.06+z*.04);
            if(!metrics) {
                Map<String,String> seen=new HashMap<>();int shared=0,outer=0;
                for(int i=0;i<ground.alpha.vertexCount*9;i+=9) {
                    float[] v=ground.alpha.vertices;
                    boolean wash=v[i+3]==.992f && v[i+4]==.992f;
                    need(Math.abs(v[i+1]-(v[i]*.06+v[i+2]*.04+(wash?.028:.048)))<.00001,"Ground paint follows sloping sampler");
                    if(!wash)continue;
                    String pos=Float.floatToIntBits(v[i])+":"+Float.floatToIntBits(v[i+1])+":"+Float.floatToIntBits(v[i+2]);
                    String tint=v[i+5]+":"+v[i+6]+":"+v[i+7]+":"+v[i+8];
                    String previous=seen.putIfAbsent(pos,tint);
                    if(previous!=null){need(previous.equals(tint),"Shared wash vertex cannot have a colour/opacity seam");shared++;}
                    if(Math.hypot(v[i],v[i+2])>11.99){need(v[i+8]<.00001,"Outer paint boundary feathers to zero");outer++;}
                }
                need(shared>500 && outer>60,"Continuous closed wash exercised");
                ground=part("groundBloom",low,200,(x,z)->x<0?0:4);
                for(int n=0;n<ground.alpha.vertexCount;n+=3) {
                    float[] v=ground.alpha.vertices;int a=n*9;
                    double lo=Math.min(v[a+1],Math.min(v[a+10],v[a+19])),hi=Math.max(v[a+1],Math.max(v[a+10],v[a+19]));
                    need(hi-lo<1.2,"Paint must not bridge a four-block cliff");
                }
            }
            for(String component:new String[]{"paintedSky","landscape","starRiver","groundBloom"}) {
                StarryScene.Frame f=part(component,low,200,(x,z)->0);
                double pigment=paintedArea(f.alpha),glow=paintedArea(f.additive);
                System.out.printf(java.util.Locale.ROOT,"MATERIAL quality=%s component=%s vertices=%d pigmentArea=%.4f glowArea=%.4f%n",
                    low?"low":"standard",component,f.alpha.vertexCount+f.additive.vertexCount,pigment,glow);
                if(!metrics)need(pigment>0 && glow/pigment<.14,"Pigment must carry the silhouette; additive stays an accent: "+component);
            }
        }
        System.out.println(metrics?"MATERIAL METRICS ONLY; no assertions run":"PASS painterly checks="+checks+" continuous colour/opacity, slopes, cliff rejection and pigment/glow hierarchy");
    }
}
