package com.immortaladdon.vangogh.vfx;

/** Independent plane/area/UV oracle for clipping at block, slab, stair and missing faces. */
public final class TerrainChecks {
    static int checks,peak;
    static void need(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
    static final class Floor implements StarryScene.Ground {
        final boolean steps;Floor(boolean steps){this.steps=steps;}
        public boolean hasSurfaces(){return true;}
        public double height(double x,double z){return steps?x<0?0:x<1?.5:1:0;}
        public void surfaces(double x0,double z0,double x1,double z1,GroundProjection.SurfaceConsumer c){
            for(int x=(int)Math.floor(x0);x<Math.ceil(x1);x++)for(int z=(int)Math.floor(z0);z<Math.ceil(z1);z++)
                c.surface(x,z,x+1,z+1,height(x+.5,z+.5));
        }
    }
    static final class Stairs implements StarryScene.Ground {
        public boolean hasSurfaces(){return true;}
        public double height(double x,double z){return x-Math.floor(x)<.5?.5:1;}
        public void surfaces(double x0,double z0,double x1,double z1,GroundProjection.SurfaceConsumer c){
            for(int x=(int)Math.floor(x0);x<Math.ceil(x1);x++)for(int z=(int)Math.floor(z0);z<Math.ceil(z1);z++){
                c.surface(x,z,x+.5,z+1,.5);c.surface(x+.5,z,x+1,z+1,1);
            }
        }
    }
    public static void main(String[] args){
        StarryScene s=new StarryScene(1,12,0,false);
        // An authored 3x3 rectangle crossing 0, .5 and 1m tops. UV is the original
        // continuous plane coordinate, which must survive every generated clipping edge.
        s.quad(OilBrush.BLUE,-2,0,-1,1,0,-1,1,0,2,-2,0,2,0,1,0,1,1,1,1,1);
        GroundProjection p=new GroundProjection();p.project(s.frame.alpha,0,.025,new Floor(true));
        double area=0;float[] v=s.frame.alpha.vertices;
        for(int j=0;j<s.frame.alpha.vertexCount;j+=3){
            int k=j*9;double cx=(v[k]+v[k+9]+v[k+18])/3.;
            double expected=(cx<0?0:cx<1?.5:1)+.025;
            for(int n=0;n<3;n++){
                int q=k+n*9;need(Math.abs(v[q+1]-expected)<1e-6,"no sloped step bridge");
                need(Math.abs(v[q+3]-OilBrush.u(OilBrush.BLUE,(2-v[q])/3))<1e-6,"longitudinal UV survives clipping");
                need(Math.abs(v[q+4]-OilBrush.v(OilBrush.BLUE,(v[q+2]+1)/3))<1e-6,"crosswise UV survives clipping");
            }
            area+=Math.abs((v[k+9]-v[k])*(v[k+20]-v[k+2])-(v[k+11]-v[k+2])*(v[k+18]-v[k]))*.5;
        }
        need(Math.abs(area-9)<1e-5,"full coverage without overlap or cracks");
        for(boolean low:new boolean[]{false,true})for(boolean yellow:new boolean[]{false,true})for(int radius:new int[]{4,12,24,40}){
            StarryScene a=new StarryScene(7,radius,31,low,yellow,false);
            StarryScene.Frame f=a.update(200,0,new Floor(true));peak=Math.max(peak,f.alpha.vertexCount);
            need(f.alpha.vertexCount<262144,"projection bounded at maximum radius");
            for(int i=0;i<f.alpha.vertexCount*9;i++)need(Float.isFinite(f.alpha.vertices[i]),"all finite");
        }
        StarryScene.Frame f=new StarryScene(7,12,0,false).update(200,0,new Floor(false));
        int hill=0;v=f.alpha.vertices;
        for(int j=0;j<f.alpha.vertexCount;j+=3){
            // Locate the near hill material by its authored RGB, independent of vertex index.
            int k=j*9;if(Math.abs(v[k+5]-.46)>.0001||Math.abs(v[k+6]-.61)>.0001)continue;
            if(Math.abs(v[k+4]-v[k+13])>1e-7)continue;
            double dr=Math.abs(Math.hypot(v[k],v[k+2])-Math.hypot(v[k+9],v[k+11]));
            need(dr<.00002,"U follows angular direction, never radial combs");hill++;
        }
        need(hill>100,"tested actual emitted textured hills");
        for(boolean low:new boolean[]{false,true})for(int radius:new int[]{12,24,40}){
            int count=new StarryScene(1,radius,33,low).update(200,0,new Stairs()).alpha.vertexCount;
            System.out.println("stair field radius="+radius+" low="+low+" vertices="+count);
        }
        System.out.println("PASS terrain projection checks="+checks+" exactArea="+area+" peakVertices="+peak+" hillCells="+hill);
    }
}
