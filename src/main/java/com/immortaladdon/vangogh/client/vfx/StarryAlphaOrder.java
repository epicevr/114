package com.immortaladdon.vangogh.client.vfx;

import java.util.Arrays;

/** Stable float-depth radix order. No camera-dependent bucket boundaries. */
public final class StarryAlphaOrder {
    private final int[] histogram=new int[256];
    private int[] keys=new int[0],indices=new int[0],scratch=new int[0],order=new int[0];
    public int[] sort(float[] v,int vertexCount,int stride,double zx,double zy,double zz){
        return sort(v,0,vertexCount,stride,zx,zy,zz);
    }
    public int[] sort(float[] v,int first,int vertexCount,int stride,double zx,double zy,double zz){
        if(stride<3 || first<0 || first%3!=0 || vertexCount<0 || vertexCount%3!=0 ||
            ((long)first+vertexCount)*stride>v.length)throw new IllegalArgumentException("Invalid triangle range");
        int count=vertexCount/3;ensure(count);
        for(int t=0,p=first*stride;t<count;t++,p+=stride*3){
            double x=(double)v[p]+v[p+stride]+v[p+stride*2];
            double y=(double)v[p+1]+v[p+stride+1]+v[p+stride*2+1];
            double z=(double)v[p+2]+v[p+stride+2]+v[p+stride*2+2];
            float depth=(float)(-(zx*x+zy*y+zz*z)/3);
            if(!Float.isFinite(depth)||depth==0)depth=0;
            int bits=Float.floatToRawIntBits(depth);
            keys[t]=~(bits<0?~bits:bits^Integer.MIN_VALUE);indices[t]=t;
        }
        for(int shift=0;shift<32;shift+=8){
            Arrays.fill(histogram,0);
            for(int n=0;n<count;n++)histogram[(keys[indices[n]]>>>shift)&255]++;
            int sum=0;for(int n=0;n<256;n++){int c=histogram[n];histogram[n]=sum;sum+=c;}
            for(int n=0;n<count;n++){int t=indices[n];scratch[histogram[(keys[t]>>>shift)&255]++]=t;}
            int[] swap=indices;indices=scratch;scratch=swap;
        }
        for(int n=0;n<count;n++)order[n]=first+indices[n]*3;
        return order;
    }
    private void ensure(int count){
        if(indices.length>=count)return;
        int size=Math.max(count,Math.max(1024,indices.length*3/2));
        keys=new int[size];indices=new int[size];scratch=new int[size];order=new int[size];
    }
}
