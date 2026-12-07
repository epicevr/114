package com.immortaladdon.vangogh.vfx;
public final class RepaintCombatChecks {
    static long checks;static int peak;
    static void need(boolean v,String s){checks++;if(!v)throw new AssertionError(s);}
    static void verify(PaintCombatScene s){
        peak=Math.max(peak,s.vertexCount);need(s.vertexCount%6==0&&s.vertexCount<=3000,"render estimate budget");
        for(int p=0;p<s.vertexCount*9;p++)need(Float.isFinite(s.vertices[p])&&(p%9<3||s.vertices[p]>=0&&s.vertices[p]<=1),"finite normalized atlas/color");
    }
    public static void main(String[] args){
        PaintCombatScene s=new PaintCombatScene();float[] original=s.vertices;
        for(boolean yellow:new boolean[]{false,true})for(int kind=0;kind<4;kind++)for(int seed=0;seed<17;seed++)for(int age=0;age<=40;age++){
            s.setGround((x,z)->x*.15);s.update(kind,seed,yellow,12,12,.6,1.8,4,age,40,3,0,4);verify(s);need(s.vertices==original,"reuse");
            if(age==40){need(s.vertexCount==0,"exact lifetime");continue;}
            if(kind==0)need(s.primaryBrushes==12&&s.vertexCount==864,"12 attached full-stack dabs and exposed complementary ridges");
            if(kind==1){if(yellow){need(s.petalCount>=14&&s.petalCount<=18,"petal count");if(age<35)need(s.returnStreams>=2&&s.returnStreams<=3,"return healing streams");}else need(s.primaryBrushes>=3&&s.primaryBrushes<=5&&s.crowFeathers==13,"knife arcs and crow chips");}
        }
        for(double invalid:new double[]{Double.NaN,Double.POSITIVE_INFINITY,-1}){s.update(1,7,false,1,12,.6,1.8,4,invalid,40,0,0,0);need(s.vertexCount==0,"invalid age");}
        s.setGround((x,z)->Double.NaN);s.update(3,7,false,1,12,.6,1.8,4,10,40,0,0,0);need(s.vertexCount==0,"missing ground suppresses cafe");
        s.setGround((x,z)->x>0?6:0);s.update(3,7,false,1,12,.6,1.8,4,10,40,0,0,0);verify(s);
        for(int p=0;p<s.vertexCount*9;p+=27){double lo=Math.min(s.vertices[p+1],Math.min(s.vertices[p+10],s.vertices[p+19])),hi=Math.max(s.vertices[p+1],Math.max(s.vertices[p+10],s.vertices[p+19]));need(hi-lo<.56,"ground knife cannot bridge cliff");}
        System.out.println("PASS generated combat checks="+checks+" peakVertices="+peak+" atlasUV=0..1 noImageInspection=true");
    }
}