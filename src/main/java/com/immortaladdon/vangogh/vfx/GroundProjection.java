package com.immortaladdon.vangogh.vfx;

/** Clips painted triangles to real exposed block top rectangles. UV/colour stay continuous
 * across the cut; heights are never interpolated across a riser or a missing column. */
public final class GroundProjection {
    public interface SurfaceConsumer {void surface(double x0,double z0,double x1,double z1,double y);}
    private final double[] source=new double[54],a=new double[108],b=new double[108];
    private final SurfaceConsumer consumer=this::collect;
    private double[] surfaces=new double[5120];private int surfaceCount;
    private StarryScene.Mesh mesh;private double lift;
    public void project(StarryScene.Mesh mesh,int first,double lift,StarryScene.Ground ground){
        if(mesh.vertexCount-first!=6)return;
        this.mesh=mesh;this.lift=lift;
        double x0=Double.POSITIVE_INFINITY,z0=x0,x1=-x0,z1=-x0;
        for(int i=0;i<54;i++)source[i]=mesh.vertices[first*9+i];
        for(int i=0;i<54;i+=9){x0=Math.min(x0,source[i]);x1=Math.max(x1,source[i]);z0=Math.min(z0,source[i+2]);z1=Math.max(z1,source[i+2]);}
        mesh.vertexCount=first;
        surfaceCount=0;
        ground.surfaces(x0,z0,x1,z1,consumer);
        for(int i=0;i<surfaceCount;i++){
            int p=i*5;surface(surfaces[p],surfaces[p+1],surfaces[p+2],surfaces[p+3],surfaces[p+4]);
        }
    }
    /** Remove subdivision along coplanar shared edges before clipping. A stair riser never
     * merges because its Y differs; this keeps large flat floors and repeated stairs bounded. */
    private void collect(double x0,double z0,double x1,double z1,double y){
        if(!Double.isFinite(y))return;
        for(int i=surfaceCount-1;i>=0;i--){
            int p=i*5;if(Math.abs(surfaces[p+4]-y)>1e-7)continue;
            if(Math.abs(surfaces[p]-x0)<1e-7 && Math.abs(surfaces[p+2]-x1)<1e-7 &&
                (Math.abs(surfaces[p+3]-z0)<1e-7||Math.abs(surfaces[p+1]-z1)<1e-7)){
                surfaces[p+1]=Math.min(surfaces[p+1],z0);surfaces[p+3]=Math.max(surfaces[p+3],z1);return;
            }
            if(Math.abs(surfaces[p+1]-z0)<1e-7 && Math.abs(surfaces[p+3]-z1)<1e-7 &&
                (Math.abs(surfaces[p+2]-x0)<1e-7||Math.abs(surfaces[p]-x1)<1e-7)){
                surfaces[p]=Math.min(surfaces[p],x0);surfaces[p+2]=Math.max(surfaces[p+2],x1);return;
            }
        }
        if((surfaceCount+1)*5>surfaces.length)surfaces=java.util.Arrays.copyOf(surfaces,surfaces.length*2);
        int p=surfaceCount++*5;surfaces[p]=x0;surfaces[p+1]=z0;surfaces[p+2]=x1;surfaces[p+3]=z1;surfaces[p+4]=y;
    }
    private void surface(double x0,double z0,double x1,double z1,double y){
        if(!Double.isFinite(y)||x1-x0<1e-7||z1-z0<1e-7)return;
        for(int triangle=0;triangle<2;triangle++){
            System.arraycopy(source,triangle*27,a,0,27);
            int count=clip(a,b,3,0,x0,true);
            count=clip(b,a,count,0,x1,false);
            count=clip(a,b,count,2,z0,true);
            count=clip(b,a,count,2,z1,false);
            for(int j=1;j<count-1;j++){
                double area=(a[j*9]-a[0])*(a[(j+1)*9+2]-a[2])-(a[j*9+2]-a[2])*(a[(j+1)*9]-a[0]);
                if(Math.abs(area)<1e-9)continue;
                emit(0,y);emit(j,y);emit(j+1,y);
            }
        }
    }
    private void emit(int n,double y){
        if(mesh.vertexCount>=mesh.vertices.length/9)throw new IllegalStateException("ground projection budget");
        int p=mesh.vertexCount++*9;
        for(int k=0;k<9;k++)mesh.vertices[p+k]=(float)(k==1?y+lift:a[n*9+k]);
    }
    private static int clip(double[] from,double[] to,int count,int axis,double edge,boolean above){
        int out=0;if(count==0)return 0;
        for(int i=0;i<count;i++){
            int p=i*9,q=((i+count-1)%count)*9;
            double d=from[p+axis]-edge,e=from[q+axis]-edge;
            boolean inside=above?d>=0:d<=0,previous=above?e>=0:e<=0;
            if(inside!=previous){double t=e/(e-d);for(int k=0;k<9;k++)to[out*9+k]=from[q+k]+(from[p+k]-from[q+k])*t;out++;}
            if(inside){System.arraycopy(from,p,to,out*9,9);out++;}
        }
        return out;
    }
}
