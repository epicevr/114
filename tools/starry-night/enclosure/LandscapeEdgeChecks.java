package com.immortaladdon.vangogh.vfx;

import java.util.HashMap;
import java.util.Map;

/** Independent topology audit: every exposed ornamental mesh edge must be transparent. */
public final class LandscapeEdgeChecks {
    private static int cases,edges,boundaries,partial;
    private static final class Edge {
        int count;double alpha;
        void add(double a){count++;alpha=Math.max(alpha,a);}
    }
    private static String point(float[] data,int p){
        return Math.round(data[p]*10000)+","+Math.round(data[p+1]*10000)+","+Math.round(data[p+2]*10000);
    }
    private static boolean color(float[] data,int p,double r,double g,double b){
        return Math.abs(data[p+5]-r)<.00001&&Math.abs(data[p+6]-g)<.00001&&Math.abs(data[p+7]-b)<.00001;
    }
    private static void audit(StarryScene.Frame f,int kind,String label){
        Map<String,Edge> mesh=new HashMap<>();float[] data=f.alpha.vertices;
        for(int v=f.groundEnd;v<f.alpha.vertexCount;v+=3){
            int p=v*9;
            if(!(kind==0?color(data,p,.46,.61,.85):kind==1?color(data,p,.08,.13,.30):color(data,p,.15,.24,.42)))continue;
            for(int n=0;n<3;n++){
                int a=p+n*9,b=p+((n+1)%3)*9;String x=point(data,a),y=point(data,b);
                if(x.equals(y))continue;
                String key=x.compareTo(y)<0?x+"/"+y:y+"/"+x;
                mesh.computeIfAbsent(key,k->new Edge()).add(Math.max(data[a+8],data[b+8]));
            }
            for(int n=0;n<3;n++)if(data[p+n*9+8]>.001&&data[p+n*9+8]<.2)partial++;
        }
        if(mesh.isEmpty())throw new AssertionError(label+": no actual landscape inspected");
        for(Edge edge:mesh.values()){
            edges++;
            if(edge.count>2)throw new AssertionError(label+": nonmanifold ornamental surface");
            if(edge.count==1){
                boundaries++;
                if(edge.alpha>.00001)throw new AssertionError(label+": visible exposed edge alpha="+edge.alpha);
            }
        }
        cases++;
    }
    public static void main(String[] args){
        for(boolean low:new boolean[]{false,true})for(int radius:new int[]{4,12,40})for(int fixture=0;fixture<4;fixture++){
            final int shape=fixture;final double r=radius;
            StarryScene.Ground floor=(x,z)->{
                if(shape==1&&x>=-.7*r&&x<=-.08*r&&z>=.83*r&&z<=.92*r)return Double.NaN;
                if(shape==2&&x>.13*r&&z>.7*r)return 3;
                if(shape==3&&Math.abs(x+.4*r)<.06*r&&z>0)return Double.NaN;
                return 0;
            };
            StarryScene.Frame f=new StarryScene(20261207,radius,31,low).update(200,0,floor);
            for(int kind=0;kind<3;kind++)audit(f,kind,"r="+radius+",low="+low+",fixture="+fixture+",mesh="+kind);
        }
        if(partial==0)throw new AssertionError("No feathered interior vertices found");
        System.out.println("PASS landscape topology cases="+cases+" edges="+edges+" transparentBoundaries="+boundaries+" partialVertices="+partial);
    }
}
