package com.immortaladdon.vangogh.vfx;

/** Rectangles in the generated 2048px RGBA pigment atlas. Insets protect neighbouring tiles. */
public final class OilBrush {
    public static final int BLUE=0,GOLD=1,MOON=2,STAR=3,MARK=4,KNIFE=5,TREE=6,CROW=7,FLOWERS=8,CHURCH=9,VILLAGE=10,WHITE=11;
    private static final double[][] RECT={{0,0,.5,.25},{.5,0,1,.25},{0,.25,.25,.5},{.25,.25,.5,.5},{.5,.25,.75,.5},{.75,.25,1,.5},
        {0,.5,.25,.75},{.25,.5,.5,.75},{.5,.5,.75,.75},{.75,.5,1,.75},{0,.75,.984375,.984375},{.990,.990,.994,.994}};
    public static double u(int tile,double t){double[] r=RECT[tile];double p=tile<=GOLD?12/2048.0:.0006;return r[0]+p+(r[2]-r[0]-p*2)*Math.max(0,Math.min(1,t));}
    public static double v(int tile,double t){double[] r=RECT[tile];double p=tile<=GOLD?12/2048.0:.0006;return r[1]+p+(r[3]-r[1]-p*2)*Math.max(0,Math.min(1,t));}
}
