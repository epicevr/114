package com.immortaladdon.vangogh.vfx;

import com.immortaladdon.vangogh.client.vfx.StarryAlphaOrder;
import java.util.Arrays;
import java.util.Random;

/** Independent stable-sort oracle and checks on production layer semantics. */
public final class MaterialChecks {
    static int checks;
    static void need(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
    public static void main(String[] args){
        Random random=new Random(77);StarryAlphaOrder order=new StarryAlphaOrder();
        for(int count:new int[]{0,1,2,128,4096})for(int view=0;view<17;view++){
            int first=6;float[] data=new float[(first+count*3)*9];
            double zx=Math.sin(view*.31),zy=Math.cos(view*.18),zz=Math.cos(view*.31);
            float[] depths=new float[count];Integer[] expected=new Integer[count];
            for(int i=0;i<count;i++){
                double x=0,y=0,z=0;
                for(int q=0;q<3;q++){
                    int p=(first+i*3+q)*9;
                    data[p]=(float)(random.nextInt(7)+(i%2==0?.0001:0));
                    data[p+1]=(float)(random.nextInt(5)+(i%3==0?.0001:0));
                    data[p+2]=(float)(random.nextInt(7)+(i%5==0?.0001:0));
                    x+=data[p];y+=data[p+1];z+=data[p+2];
                }
                depths[i]=(float)(-(zx*x+zy*y+zz*z)/3);expected[i]=i;
            }
            Arrays.sort(expected,(a,b)->Float.compare(depths[b],depths[a]));
            int[] actual=order.sort(data,first,count*3,9,zx,zy,zz);
            for(int n=0;n<count;n++)need(actual[n]==first+expected[n]*3,"stable float depth order / ties / offset");
        }
        for(boolean low:new boolean[]{false,true})for(boolean yellow:new boolean[]{false,true}){
            StarryScene scene=new StarryScene(7,12,0,low,yellow,false);
            StarryScene.Frame f=scene.update(200,0,new TerrainChecks.Floor(false));
            need(f.skyEnd%3==0&&f.groundEnd%3==0&&f.skyEnd<f.groundEnd&&f.groundEnd<f.alpha.vertexCount,"contiguous layer ranges");
            double sum=0;int count=0;
            for(int n=f.skyEnd;n<f.groundEnd;n++){
                int p=n*9;float[] v=f.alpha.vertices;
                need(v[p+1]<.1,"only actual ground in unsorted decal range");
                if(Math.hypot(v[p],v[p+2])<6 && v[p+4]<.249){sum+=v[p+8];count++;}
            }
            need(count>10&&sum/count>.35,"visible centre strokes without upright occluders: "+sum/Math.max(1,count));
            System.out.println("ground mean authored alpha low="+low+" yellow="+yellow+": "+sum/count);
            f=scene.update(340,1,new TerrainChecks.Floor(false));
            need(f.skyEnd==0&&f.groundEnd==0&&f.alpha.vertexCount==0,"exit clears range metadata");
        }
        System.out.println("PASS material checks="+checks+" exact stable order / isolated decals / visible centre / exit");
    }
}
