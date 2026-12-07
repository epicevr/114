package com.immortaladdon.vangogh.vfx;

import java.io.*;
import java.nio.*;
import java.nio.file.*;

/** Actual dual-state float9 scene stream. No Minecraft launch or substitute effect geometry. */
public final class RepaintExport {
    private static final byte[] SCRATCH=new byte[4];
    private static void integer(OutputStream o,int value)throws IOException {
        SCRATCH[0]=(byte)value;SCRATCH[1]=(byte)(value>>8);SCRATCH[2]=(byte)(value>>16);SCRATCH[3]=(byte)(value>>24);o.write(SCRATCH);
    }
    private static void number(OutputStream o,float value)throws IOException {integer(o,Float.floatToIntBits(value));}
    public static void main(String[] args)throws Exception {
        Path output=Paths.get(args[0]);Files.createDirectories(output);
        StringBuilder focus=new StringBuilder("{");
        for(int mode=0;mode<2;mode++) {
            if(mode>0)focus.append(',');focus.append(mode==0?"\"blue\":[":"\"yellow\":[");
            StarryScene sample=new StarryScene(20261207,12,0,false,mode==1,false);
            for(int tick=0;tick<=340;tick++) {
                sample.update(tick,tick>320?(tick-320)/20.0:0,(x,z)->0);
                if(tick>0)focus.append(',');focus.append('[');
                for(int id=0;id<(mode==0?6:3);id++) {
                    double[] point=new double[3];PaintedDomain.focusPoint(sample,id,point);
                    // Hooks return authored local coordinates. Match Scene.vertex's actual
                    // casterYaw=0 mirror so the QA projection uses emitted world geometry.
                    point[0]=-point[0];
                    if(id>0)focus.append(',');focus.append('[').append(point[0]).append(',').append(point[1]).append(',').append(point[2]).append(']');
                }
                focus.append(']');
            }
            focus.append(']');
        }
        Files.writeString(output.resolve("focus.json"),focus.append('}').toString());
        for(String mode:new String[]{"blue","yellow","river"})for(boolean low:new boolean[]{false,true}) {
            StarryScene scene=new StarryScene(20261207,12,0,low,mode.equals("yellow"),mode.equals("river"));
            String name=mode+"-"+(low?"low":"standard");
            try(OutputStream o=new BufferedOutputStream(new java.util.zip.GZIPOutputStream(Files.newOutputStream(output.resolve(name+".bin.gz")),1024*1024),1024*1024)) {
                o.write(new byte[]{86,71,86,51});integer(o,341);integer(o,20);
                for(int tick=0;tick<=340;tick++) {
                    float exit=tick>320?(tick-320)/20f:0;
                    StarryScene.Frame f=scene.update(tick,exit,new TerrainChecks.Floor(false));
                    number(o,tick);number(o,exit);number(o,f.enclosure);number(o,f.vignette);
                    integer(o,f.particleCount);integer(o,f.solid.vertexCount);integer(o,f.alpha.vertexCount);integer(o,f.additive.vertexCount);integer(o,f.skyEnd);integer(o,f.groundEnd);
                    for(StarryScene.Mesh mesh:new StarryScene.Mesh[]{f.solid,f.alpha,f.additive}) {
                        ByteBuffer buffer=ByteBuffer.allocate(mesh.vertexCount*36).order(ByteOrder.LITTLE_ENDIAN);
                        buffer.asFloatBuffer().put(mesh.vertices,0,mesh.vertexCount*9);o.write(buffer.array());
                    }
                }
            }
            System.out.println("Exported "+name+" 341 actual geometry frames");
        }
    }
}
