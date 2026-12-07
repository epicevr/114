package com.immortaladdon.vangogh.vfx;

/** A new composition built from generated paint, authored Bezier gestures and shallow relief. */
public final class PaintedDomain {
    private static final double PI=Math.PI,TAU=PI*2;
    // Angular control points are deliberately authored, not rotational copies of a spiral.
    private static final double[] MAIN={-1.10,.42,-.72,.70,.15,.47,.12,.33,
        .03,.14,-.68,.20,-.59,.47,-.50,.68,-.11,.60,-.13,.40,-.16,.29,-.42,.31,-.34,.43};
    private static final double[] SECOND={.22,.59,.43,.74,.96,.63,.82,.42,.70,.31,.52,.40,.60,.49};
    private final double[] line=new double[129*3],left=new double[129*3],right=new double[129*3];
    private final double[] h=new double[5];
    private final double[] landscapeHeights=new double[97*12],landscapeFade=new double[97*12];
    private final boolean[] landscapeCells=new boolean[96*11];
    private StarryScene s;
    private double r;

    void render(StarryScene scene){
        s=scene;r=s.radius;
        // The continuous canvas is sampled per pixel before entities, instead of
        // wrapping a nonperiodic image over independently shaded sphere panels.
        s.frame.skyEnd=s.frame.alpha.vertexCount;
        ground();
        perimeterPaint();
        s.frame.groundEnd=s.frame.alpha.vertexCount;
        horizonDepth();
        surroundingWind();
        if(s.yellow){dayWind();sunCrown();flowerBanks();flock();}
        else{nightWind();hills();settlements();cypresses();stars();starRiver();}
    }
    public static void focusPoint(StarryScene s,int id,double[] out){
        if(s.yellow){
            out[0]=s.radius*(id==2?-.18:.30);out[1]=1.62+s.radius*(id==1?.66:id==2?.23:.35);out[2]=s.radius*1.48;
        }else{
            double az=id==0?-.34:id==1?.59:id==2?0:id==3?-.70:id==4?-.02:.83;
            double el=id==0?.43:id==1?.47:id==2?.25:id==3?.33:id==4?.59:.26;
            double rr=s.radius*(id==0?1.50:id==2?1.44:2.02);out[0]=Math.sin(az)*Math.cos(el)*rr;out[1]=1.62+Math.sin(el)*rr;out[2]=Math.cos(az)*Math.cos(el)*rr;
        }
    }
    private static double smooth(double t){return StarryScene.smooth(StarryScene.clamp(t));}
    private static double span(double t,double a,double b){return StarryScene.span(t,a,b);}
    private static double mix(double a,double b,double t){return a+(b-a)*t;}
    private double on(double a,double b){return smooth(span(s.age,a,b));}
    private void point(int n,double x,double y,double z){int p=n*3;line[p]=x;line[p+1]=y;line[p+2]=z;}
    private void angular(int n,double az,double el,double radius){point(n,Math.sin(az)*Math.cos(el)*radius,1.62+Math.sin(el)*radius,Math.cos(az)*Math.cos(el)*radius);}
    private boolean support(double a,double b,double c,double d){return Double.isFinite(a+b+c+d)&&Math.max(Math.max(a,b),Math.max(c,d))-Math.min(Math.min(a,b),Math.min(c,d))<1.2;}

    /** The complete textured gesture has one longitudinal UV range, including the reveal front. */
    private void stroke(int tile,int n,double width,double opacity,double start,double duration,boolean ground){
        if(opacity<=.0001)return;
        for(int j=0;j<=n;j++){
            int p=j*3,a=Math.max(0,j-1)*3,b=Math.min(n,j+1)*3;
            double dx=line[b]-line[a],dy=line[b+1]-line[a+1],dz=line[b+2]-line[a+2];
            double nx=ground?0:line[p],ny=ground?1:line[p+1]-1.62,nz=ground?0:line[p+2];
            double sx=dy*nz-dz*ny,sy=dz*nx-dx*nz,sz=dx*ny-dy*nx,norm=Math.sqrt(sx*sx+sy*sy+sz*sz);
            if(norm<1e-8){sx=1;sy=sz=0;norm=1;}
            double t=j/(double)n,pressure=.40+.60*Math.pow(Math.sin(PI*t),.6),w=width*pressure/norm;
            left[p]=line[p]-sx*w;left[p+1]=line[p+1]-sy*w;left[p+2]=line[p+2]-sz*w;
            right[p]=line[p]+sx*w;right[p+1]=line[p+1]+sy*w;right[p+2]=line[p+2]+sz*w;
            if(ground){left[p+1]=s.surfaceGround()?0:s.height(left[p],left[p+2])+.042;right[p+1]=s.surfaceGround()?0:s.height(right[p],right[p+2])+.042;}
        }
        for(int j=0;j<n;j++){
            int a=j*3,b=(j+1)*3;double t0=j/(double)n,t1=(j+1)/(double)n;
            if(ground&&!support(left[a+1],right[a+1],left[b+1],right[b+1]))continue;
            if(!Double.isFinite(left[a+1]+right[a+1]+left[b+1]+right[b+1]))continue;
            // Three joined cross sections carry the visible paint into space, with no extra glow layer.
            for(int band=0;band<(ground?1:3);band++){
                double lo=ground?0:band==0?0:band==1?.24:.76,hi=ground?1:band==0?.24:band==1?.76:1;
                double lift0=ground?0:width*.24*Math.sin(PI*lo),lift1=ground?0:width*.24*Math.sin(PI*hi);
                double na=Math.max(1e-8,Math.sqrt(line[a]*line[a]+(line[a+1]-1.62)*(line[a+1]-1.62)+line[a+2]*line[a+2]));
                double nb=Math.max(1e-8,Math.sqrt(line[b]*line[b]+(line[b+1]-1.62)*(line[b+1]-1.62)+line[b+2]*line[b+2]));
                int first=s.frame.alpha.vertexCount;
                double cooling=s.yellow?smooth(span(s.exit,.05,.80)):0;
                s.quad(tile,mix(left[a],right[a],lo)-line[a]/na*lift0,mix(left[a+1],right[a+1],lo)-(line[a+1]-1.62)/na*lift0,mix(left[a+2],right[a+2],lo)-line[a+2]/na*lift0,
                    mix(left[b],right[b],lo)-line[b]/nb*lift0,mix(left[b+1],right[b+1],lo)-(line[b+1]-1.62)/nb*lift0,mix(left[b+2],right[b+2],lo)-line[b+2]/nb*lift0,
                    mix(left[b],right[b],hi)-line[b]/nb*lift1,mix(left[b+1],right[b+1],hi)-(line[b+1]-1.62)/nb*lift1,mix(left[b+2],right[b+2],hi)-line[b+2]/nb*lift1,
                    mix(left[a],right[a],hi)-line[a]/na*lift1,mix(left[a+1],right[a+1],hi)-(line[a+1]-1.62)/na*lift1,mix(left[a+2],right[a+2],hi)-line[a+2]/na*lift1,
                    t0,t1,lo,hi,1-.86*cooling,1-.73*cooling,1,opacity);
                for(int v=first;v<s.frame.alpha.vertexCount;v++){
                    int k=v-first;double t=k==1||k==2||k==4?t1:t0;
                    double reveal=smooth(span(s.age,start+t*duration,start+t*duration+8));
                    // The generated paint band reaches its source edges. Fade the
                    // complete gesture at both ends so overlapping arcs never expose
                    // an opaque rectangular cut, including their moving reveal front.
                    double bristleEnd=smooth(span(t,0,.055))*(1-smooth(span(t,.925,1)));
                    double radial=Math.hypot(line[(k==1||k==2||k==4)?b:a],line[(k==1||k==2||k==4)?b+2:a+2])/r;
                    double quiet=ground?mix(.66,1,smooth(span(radial,.60,.82))):1;
                    s.frame.alpha.vertices[v*9+8]*=(float)(reveal*quiet*bristleEnd);
                    if(s.yellow&&ground){
                        double cold=smooth(span(s.exit,.03+(1-Math.min(1,radial))*.40,.33+(1-Math.min(1,radial))*.40));
                        s.frame.alpha.vertices[v*9+5]=(float)(1-.86*cold);
                        s.frame.alpha.vertices[v*9+6]=(float)(1-.73*cold);
                    }
                }
                if(ground)s.projectGround(first,.025);
            }
        }
    }
    /** Closed hemisphere; the textured shell rests over paint instead of uncovered world sky. */
    private void paintedSky(){
        int segments=s.lowQuality?40:64,rows=s.lowQuality?8:12;
        double fade=on(24,74)*s.layer(.28,1);
        if(fade<.0001)return;
        for(int layer=0;layer<2;layer++)for(int row=0;row<rows;row++)for(int j=0;j<segments;j++){
            double a0=j*TAU/segments,a1=(j+1)*TAU/segments,e0=-.20+row*(PI*.5+.20)/rows,e1=-.20+(row+1)*(PI*.5+.20)/rows;
            double rr=r*(layer==0?2.28:2.24);
            double t0=j/(double)segments,t1=(j+1.0)/segments;
            double horizon=1-smooth(span((e0+e1)*.5,.02,.90)),warm=s.yellow?1-smooth(span(s.exit,.05,.85)):0;
            double red=layer==0?mix(.039+.055*horizon,.08+.07*horizon,warm):mix(.23,.54,warm);
            double green=layer==0?mix(.067+.075*horizon,.29+.12*horizon,warm):mix(.23,.54,warm);
            double blue=layer==0?mix(.18+.10*horizon,.40+.12*horizon,warm):mix(.23,.54,warm);
            int begin=s.frame.alpha.vertexCount;
            s.quad(layer==0?OilBrush.WHITE:OilBrush.BLUE,Math.sin(a0)*Math.cos(e0)*rr,1.62+Math.sin(e0)*rr,Math.cos(a0)*Math.cos(e0)*rr,
                Math.sin(a1)*Math.cos(e0)*rr,1.62+Math.sin(e0)*rr,Math.cos(a1)*Math.cos(e0)*rr,
                Math.sin(a1)*Math.cos(e1)*rr,1.62+Math.sin(e1)*rr,Math.cos(a1)*Math.cos(e1)*rr,
                Math.sin(a0)*Math.cos(e1)*rr,1.62+Math.sin(e1)*rr,Math.cos(a0)*Math.cos(e1)*rr,
                t0,t1,row/(double)rows,(row+1.0)/rows,red,green,blue,fade*(layer==0?.72:.62));
            for(int v=begin;v<s.frame.alpha.vertexCount;v++){
                double el=(v-begin==2||v-begin==4||v-begin==5)?e1:e0;
                s.frame.alpha.vertices[v*9+8]*=(float)smooth(span(el,-.20,-.08));
            }
        }
    }
    /** Separate radial landforms create parallax and overlapping silhouettes on every side. */
    private void horizonDepth(){
        int sectors=s.lowQuality?48:72,rings=s.lowQuality?4:6;
        double entry=on(54,108),fade=s.layer(.12,.93)*entry*s.sceneryVisibility();
        if(fade<.0001)return;
        for(int band=0;band<2;band++){
        prepareLandscape(sectors,rings,band,false);
        for(int k=0;k<rings;k++)for(int j=0;j<sectors;j++){
            double near=band==0?1.08:1.46,far=band==0?1.73:2.02,q0=mix(near,far,k/(double)rings),q1=mix(near,far,(k+1.0)/rings);
            double a0=j*TAU/sectors,a1=(j+1)*TAU/sectors;
            double warp0=.065*Math.sin(a0*3+.8+band)+.038*Math.cos(a0*5-band),warp1=.065*Math.sin(a1*3+.8+band)+.038*Math.cos(a1*5-band);
            double x0=Math.sin(a0)*(q0+warp0)*r,z0=Math.cos(a0)*(q0+warp0)*r,x1=Math.sin(a1)*(q0+warp1)*r,z1=Math.cos(a1)*(q0+warp1)*r;
            double x2=Math.sin(a1)*(q1+warp1)*r,z2=Math.cos(a1)*(q1+warp1)*r,x3=Math.sin(a0)*(q1+warp0)*r,z3=Math.cos(a0)*(q1+warp0)*r;
            h[0]=s.height(x0,z0);h[1]=s.height(x1,z1);h[2]=s.height(x2,z2);h[3]=s.height(x3,z3);
            if(!support(h[0],h[1],h[2],h[3]))continue;
            double y0=h[0]+ridge(band,q0,a0)*entry,y1=h[1]+ridge(band,q0,a1)*entry,y2=h[2]+ridge(band,q1,a1)*entry,y3=h[3]+ridge(band,q1,a0)*entry;
            double warm=s.yellow?1-smooth(span(s.exit,.08,.80)):0;
            double red=mix(band==0?.08:.15,band==0?.36:.28,warm),green=mix(band==0?.13:.24,band==0?.29:.40,warm),blue=mix(band==0?.30:.42,band==0?.12:.43,warm);
            int first=s.frame.alpha.vertexCount;
            s.quad(OilBrush.WHITE,x0,y0,z0,x1,y1,z1,x2,y2,z2,x3,y3,z3,0,1,0,1,red,green,blue,fade*(band==0?.57:.44));
            feather(first,k/(double)rings,(k+1.0)/rings);
            landscapeEdge(first,sectors,k,j);
            double tint=band==0?.72:.48;
            first=s.frame.alpha.vertexCount;
            s.quad(s.yellow&&band==0?OilBrush.GOLD:OilBrush.BLUE,x0,y0+.012,z0,x1,y1+.012,z1,x2,y2+.012,z2,x3,y3+.012,z3,
                j/(double)sectors,(j+1.0)/sectors,k/(double)rings,(k+1.0)/rings,tint,tint,tint,fade*(band==0?.59:.39));
            feather(first,k/(double)rings,(k+1.0)/rings);
            landscapeEdge(first,sectors,k,j);
        }
        }
    }
    /** Fade the actual boundary of retained cells, including narrow holes between probes. */
    private void prepareLandscape(int sectors,int rings,int band,boolean hill){
        int stride=sectors+1;
        for(int k=0;k<=rings;k++)for(int j=0;j<=sectors;j++){
            double angle=j*TAU/sectors;
            double q=hill?.76+.66*k/rings:mix(band==0?1.08:1.46,band==0?1.73:2.02,k/(double)rings);
            double warp=hill?0:.065*Math.sin(angle*3+.8+band)+.038*Math.cos(angle*5-band);
            landscapeHeights[k*stride+j]=s.height(Math.sin(angle)*(q+warp)*r,Math.cos(angle)*(q+warp)*r);
        }
        for(int k=0;k<rings;k++)for(int j=0;j<sectors;j++){
            int a=k*stride+j,b=a+stride;
            landscapeCells[k*sectors+j]=support(landscapeHeights[a],landscapeHeights[a+1],landscapeHeights[b+1],landscapeHeights[b]);
        }
        for(int k=0;k<=rings;k++)for(int j=0;j<=sectors;j++){
            double fade=1;
            for(int dk=-2;dk<=1;dk++)for(int dj=-2;dj<=1;dj++){
                int row=k+dk,col=Math.floorMod(j+dj,sectors);
                if(row<0||row>=rings||landscapeCells[row*sectors+col])continue;
                // A shared edge next to a removed cell is fully transparent;
                // the next ring of vertices rises to half opacity, then full.
                double distance=Math.max(Math.abs(dk+.5),Math.abs(dj+.5))-.5;
                fade=Math.min(fade,smooth(distance/2));
            }
            landscapeFade[k*stride+j]=fade;
        }
    }
    private void landscapeEdge(int first,int sectors,int row,int column){
        int index=row*(sectors+1)+column;
        double a=landscapeFade[index],b=landscapeFade[index+1],c=landscapeFade[index+sectors+2],d=landscapeFade[index+sectors+1];
        for(int v=first;v<s.frame.alpha.vertexCount;v++){
            int k=v-first;double fade=k==0||k==3?a:k==1?b:k==5?d:c;
            s.frame.alpha.vertices[v*9+8]*=(float)fade;
        }
    }
    private void feather(int first,double t0,double t1){
        for(int v=first;v<s.frame.alpha.vertexCount;v++){
            int k=v-first;double t=k==2||k==4||k==5?t1:t0;
            s.frame.alpha.vertices[v*9+8]*=(float)(smooth(span(t,0,.25))*(1-smooth(span(t,.72,1))));
        }
    }
    private double ridge(int band,double q,double a){
        double near=band==0?1.08:1.46,far=band==0?1.73:2.02,t=span(q,near,far);
        double shape=Math.pow(Math.sin(PI*t),2),silhouette=.105+.065*Math.sin(a*2+band*1.8)+.037*Math.sin(a*5-.7+band);
        return .025+r*shape*(silhouette+(band==0?0:.045));
    }
    /** Three distances, varied speed and uneven overlapping arcs carry the whole surrounding sky. */
    private void surroundingWind(){
        int parts=s.lowQuality?6:8,n=s.lowQuality?18:26;
        for(int layer=0;layer<3;layer++)for(int i=0;i<parts;i++){
            double a0=(i+.13*layer)*TAU/parts,arc=TAU/parts*1.09;
            double radius=r*(layer==0?1.18:layer==1?1.78:2.10),base=layer==0?.16:layer==1?.53:1.08;
            double center=a0+arc*.5,front=Math.pow(Math.max(0,Math.cos(center)),4);
            double opacity=(layer==0?.48:layer==1?.56:.49)*(1-(layer==0?.65:.48)*front);
            for(int j=0;j<=n;j++){
                double t=j/(double)n,a=a0+arc*t;
                double elev=base+(layer==0?.047:.095)*Math.sin(a*(layer==2?2:3)+layer*.8)+.014*Math.sin(s.age*(.008+layer*.004)+a*2);
                angular(j,a,elev,radius*(1+.028*Math.sin(a*2+layer)));
            }
            int first=s.frame.alpha.vertexCount;
            stroke(s.yellow&&layer==0&&i%3==1?OilBrush.GOLD:OilBrush.BLUE,n,r*(layer==0?.026:layer==1?.065:.095),
                s.layer(layer==0?.08:.18,layer==0?.76:1)*opacity,38+layer*8+i*.9,35,false);
            double tint=layer==0?.88:layer==1?.70:.48;
            for(int v=first;v<s.frame.alpha.vertexCount;v++)for(int c=5;c<8;c++)s.frame.alpha.vertices[v*9+c]*=(float)tint;
        }
    }
    private void perimeterPaint(){
        int count=s.lowQuality?16:26,n=s.lowQuality?8:12;
        for(int i=0;i<count;i++){
            double a=i*TAU/count+.10*Math.sin(i*1.9),rr=r*(.79+.10*s.random(3100+i));
            for(int j=0;j<=n;j++){
                double t=j/(double)n,angle=a+(t-.5)*(.18+.11*s.random(3200+i)),rad=rr+r*.019*Math.sin(t*PI+s.age*.013+i);
                point(j,Math.sin(angle)*rad,0,Math.cos(angle)*rad);
            }
            stroke(s.yellow||i%5==0?OilBrush.GOLD:OilBrush.BLUE,n,r*(s.yellow?.020:.013),s.layer(.20,1)*(s.yellow?.76:.60),25+i*.6,22,true);
        }
    }
    private void ground(){
        int rings=s.lowQuality?7:11,sectors=s.lowQuality?48:72;
        for(int ring=0;ring<rings;ring++)for(int j=0;j<sectors;j++){
            double q0=ring/(double)rings,q1=(ring+1.0)/rings,a0=j*TAU/sectors,a1=(j+1.0)*TAU/sectors;
            double x0=Math.sin(a0)*r*q0,z0=Math.cos(a0)*r*q0,x1=Math.sin(a0)*r*q1,z1=Math.cos(a0)*r*q1;
            double x2=Math.sin(a1)*r*q1,z2=Math.cos(a1)*r*q1,x3=Math.sin(a1)*r*q0,z3=Math.cos(a1)*r*q0;
            h[0]=s.surfaceGround()?0:s.height(x0,z0);h[1]=s.surfaceGround()?0:s.height(x1,z1);h[2]=s.surfaceGround()?0:s.height(x2,z2);h[3]=s.surfaceGround()?0:s.height(x3,z3);
            if(!support(h[0],h[1],h[2],h[3]))continue;
            int first=s.frame.alpha.vertexCount;
            double c=s.yellow?1-smooth(span(s.exit,.03+(1-q1)*.40,.33+(1-q1)*.40)):0;
            s.quad(OilBrush.WHITE,x0,h[0]+.022,z0,x1,h[1]+.022,z1,x2,h[2]+.022,z2,x3,h[3]+.022,z3,
                0,1,0,1,mix(.043,.55,c),mix(.106,.34,c),mix(.227,.10,c),s.layer(.28,1)*.27);
            for(int v=0;v<6;v++){
                double q=v==1||v==2||v==4?q1:q0;
                s.frame.alpha.vertices[(first+v)*9+8]*=(float)(on(q*22,q*22+7)*(1-smooth(span(q,.83,1))));
            }
            s.projectGround(first,.014);
        }
        int strokes=s.lowQuality?18:31,n=s.lowQuality?16:24;
        for(int i=0;i<strokes;i++){
            double angle=i*2.399963+.19*s.random(400+i);
            for(int j=0;j<=n;j++){
                double t=j/(double)n,rr=r*(.05+.94*t),a=angle+.26*Math.sin(t*4+i*.48)+.025*Math.sin(s.age*.021-t*5+i);
                point(j,Math.sin(a)*rr,0,Math.cos(a)*rr);
            }
            stroke(s.yellow?OilBrush.GOLD:OilBrush.BLUE,n,r*(s.yellow?.038:.031),s.layer(.28,1)*(s.yellow?.86:.78),4+i*.25,30,true);
        }
        if(s.yellow)return;
        int count=s.river?(s.lowQuality?20:36):(s.lowQuality?12:21);
        for(int i=0;i<count;i++){
            double a=-.15+s.random(600+i)*1.25,rr=r*(.74+.23*s.random(700+i));
            for(int j=0;j<=12;j++){
                double t=j/12.0,az=a+(t-.5)*(.14+.20*s.random(800+i)),rad=rr+r*.003*Math.sin(t*PI*2+s.age*.025+i);
                point(j,Math.sin(az)*rad,0,Math.cos(az)*rad);
            }
            stroke(i%3==0?OilBrush.BLUE:OilBrush.GOLD,12,r*.009,s.layer(.22,1)*(.50+.08*Math.sin(s.age*.022+i)),20+i*.3,16,true);
        }
    }
    private void bezier(double[] controls,double t,double[] out,int at){
        int parts=(controls.length-2)/6,k=Math.min(parts-1,(int)(t*parts)),p=k*6;double u=t*parts-k,v=1-u;
        out[at]=v*v*v*controls[p]+3*v*v*u*controls[p+2]+3*v*u*u*controls[p+4]+u*u*u*controls[p+6];
        out[at+1]=v*v*v*controls[p+1]+3*v*v*u*controls[p+3]+3*v*u*u*controls[p+5]+u*u*u*controls[p+7];
    }
    private void nightWind(){
        double f=s.layer(.17,1);
        int n=s.lowQuality?64:96;
        for(int lane=0;lane<3;lane++){
            for(int j=0;j<=n;j++){
                double t=j/(double)n;bezier(MAIN,t,h,0);
                angular(j,h[0]+lane*.017, h[1]+(lane-1)*.027+.010*Math.sin(s.age*.012+t*8)*Math.sin(PI*t),r*(1.50+.12*Math.sin(PI*t)+.055*Math.sin(t*7)-lane*.042));
            }
            stroke(lane==2?OilBrush.GOLD:OilBrush.BLUE,n,r*(lane==0?.115:lane==1?.050:.013),f*(lane==2?.58:.91),42+lane*5,58,false);
        }
        for(int j=0;j<=n;j++){double t=j/(double)n;bezier(SECOND,t,h,0);angular(j,h[0],h[1]+.009*Math.sin(s.age*.013+t*7),r*1.86);}
        stroke(OilBrush.BLUE,n,r*.063,f*.78,61,53,false);
        // Long rests carry the back of the painting. No rear copy of the two front curls.
        for(int i=0;i<7;i++){
            for(int j=0;j<=32;j++){double t=j/32.0;angular(j,1.10+t*3.9,.25+i*.083+.035*Math.sin(t*5+i),r*(1.91+.025*i));}
            stroke(OilBrush.BLUE,32,r*.045,f*.25,40+i*3,55,false);
        }
    }
    private void hills(){
        int segments=s.lowQuality?64:96,radial=s.lowQuality?7:11;
        prepareLandscape(segments,radial,0,true);
        for(int k=0;k<radial;k++)for(int j=0;j<segments;j++){
            double q0=.76+.66*k/radial,q1=.76+.66*(k+1)/radial,a0=j*TAU/segments,a1=(j+1)*TAU/segments;
            double x0=Math.sin(a0)*q0*r,z0=Math.cos(a0)*q0*r,x1=Math.sin(a1)*q0*r,z1=Math.cos(a1)*q0*r;
            double x2=Math.sin(a1)*q1*r,z2=Math.cos(a1)*q1*r,x3=Math.sin(a0)*q1*r,z3=Math.cos(a0)*q1*r;
            h[0]=s.height(x0,z0);h[1]=s.height(x1,z1);h[2]=s.height(x2,z2);h[3]=s.height(x3,z3);
            if(!support(h[0],h[1],h[2],h[3]))continue;
            double rise=on(66,105),fade=s.layer(.08,.86)*rise*s.sceneryVisibility();
            int first=s.frame.alpha.vertexCount;
            s.quad(OilBrush.BLUE,x0,h[0]+relief(q0,a0)*rise,z0,x1,h[1]+relief(q0,a1)*rise,z1,
                x2,h[2]+relief(q1,a1)*rise,z2,x3,h[3]+relief(q1,a0)*rise,z3,
                j/(double)segments,(j+1.0)/segments,k/(double)radial,(k+1.0)/radial,.46,.61,.85,fade*.62);
            feather(first,k/(double)radial,(k+1.0)/radial);
            landscapeEdge(first,segments,k,j);
        }
    }
    private double relief(double q,double a){
        double edge=smooth(span(q,.76,.88))*(1-smooth(span(q,1.28,1.42)));
        return r*edge*(.055+.047*Math.sin(a*2+.8)+.030*Math.cos(a*3-.3)+.030*Math.sin(q*15-a));
    }
    /** A bent, shallow image surface. Ground footprint validation precedes every scenery element. */
    private void card(int tile,double az,double rr,double base,double width,double height,double alpha,double u0,double u1,boolean anchored){
        if(alpha<=.0001)return;
        double x=Math.sin(az)*rr,z=Math.cos(az)*rr;
        if(anchored){
            alpha*=s.sceneryVisibility();if(alpha<.0001)return;
            double ex=Math.cos(az)*width*.52,ez=-Math.sin(az)*width*.52;
            double a=s.height(x-ex,z-ez),b=s.height(x+ex,z+ez),c=s.height(x,z+width*.15),d=s.height(x,z-width*.15);
            if(!support(a,b,c,d))return;base+=s.height(x,z);
        }
        int cols=s.lowQuality?8:12,rows=s.lowQuality?4:6;
        for(int iy=0;iy<rows;iy++)for(int ix=0;ix<cols;ix++){
            double v0=iy/(double)rows,v1=(iy+1.0)/rows,t0=ix/(double)cols,t1=(ix+1.0)/cols;
            double a0=az+(t0-.5)*width/rr,a1=az+(t1-.5)*width/rr;
            double bend=tile==OilBrush.TREE||tile==OilBrush.FLOWERS?.19:tile==OilBrush.CHURCH||tile==OilBrush.VILLAGE?.12:.035;
            double d0=rr-width*(.055+bend*Math.sin(PI*v0))*Math.sin(PI*t0),d1=rr-width*(.055+bend*Math.sin(PI*v0))*Math.sin(PI*t1);
            double d2=rr-width*(.055+bend*Math.sin(PI*v1))*Math.sin(PI*t1),d3=rr-width*(.055+bend*Math.sin(PI*v1))*Math.sin(PI*t0);
            double cool=s.yellow?smooth(span(s.exit,.1,.8)):0;
            s.quad(tile,Math.sin(a0)*d0,base+v0*height,Math.cos(a0)*d0,Math.sin(a1)*d1,base+v0*height,Math.cos(a1)*d1,
                Math.sin(a1)*d2,base+v1*height,Math.cos(a1)*d2,Math.sin(a0)*d3,base+v1*height,Math.cos(a0)*d3,
                mix(u0,u1,t0),mix(u0,u1,t1),1-v0,1-v1,1-.86*cool,1-.73*cool,1,alpha);
        }
    }
    private void settlements(){
        double fade=s.layer(.07,.82);
        for(int i=0;i<3;i++){
            double a=i==0?.12:i==1?1.95:-2.15,q=i==0?1.12:1.22;
            card(OilBrush.VILLAGE,a-.055,r*(q+.17),r*.035,r*(i==0?.68:.39),r*(i==0?.20:.14),fade*on(72+i*5,107+i*5)*.40,i/3.0,(i+1.0)/3,true);
            card(OilBrush.VILLAGE,a,r*q,relief(q,a)*on(66,105)-r*.025,r*(i==0?.89:.49),r*(i==0?.24:.16),fade*on(79+i*5,112+i*5)*(i==0?.92:.63),i/3.0,(i+1.0)/3,true);
        }
        card(OilBrush.CHURCH,.22,r*1.07,relief(1.07,.22)*on(66,105)-r*.035,r*.35,r*.36,fade*on(85,124),0,1,true);
    }
    private void cypresses(){
        double f=s.layer(.10,.86);
        card(OilBrush.TREE,-.61,r*.91,-r*.055,r*.33,r*.70,f*on(48,92),0,1,true);
        card(OilBrush.TREE,1.33,r*1.19,-r*.015,r*.12,r*.28,f*.48*on(71,110),0,1,true);
        if(!s.lowQuality)card(OilBrush.TREE,-2.05,r*1.24,-r*.015,r*.09,r*.21,f*.36*on(78,117),0,1,true);
    }
    private void stars(){
        double f=s.layer(0,.62);
        double rr=r*2.02,el=.47;
        card(OilBrush.MOON,.59,rr*Math.cos(el),1.62+rr*Math.sin(el)-r*.226,r*.452,r*.452,f*on(76,112),0,1,false);
        for(int i=0;i<(s.lowQuality?5:8);i++){
            double a=i==0?-.70:i==1?-.02:i==2?.83:1.65+(i-3)*.72,e=i==0?.33:i==1?.59:i==2?.26:.36+.11*s.random(150+i);
            double size=r*(i<3?.199:.085),alpha=f*on(87+i*2,118+i*2)*(i<3?.94:.37)*(.95+.05*Math.sin(s.age*.025+i));
            card(OilBrush.STAR,a,rr*Math.cos(e),1.62+rr*Math.sin(e)-size*.5,size,size,alpha,0,1,false);
        }
    }
    private void starRiver(){
        int count=s.lowQuality?9:15,n=24;
        for(int i=0;i<count;i++){
            double start=-PI+i*TAU/count,end=start+TAU/count*.93;
            for(int j=0;j<=n;j++){
                double t=j/(double)n,a=mix(start,end,t),rr=r*(1.44+.045*Math.sin(a*2+.4));
                point(j,Math.sin(a)*rr,1.62+r*(.25+.065*Math.sin(a-.4)+.028*Math.cos(a*2+s.age*.009)),Math.cos(a)*rr);
            }
            double focus=Math.pow(Math.max(0,Math.cos((start+end)*.5)),6);
            stroke(focus>.45?OilBrush.GOLD:OilBrush.BLUE,n,r*(.017+.023*focus),s.layer(0,.62)*(.12+.65*focus),114+i*.3,26,false);
        }
    }
    private void dayWind(){
        for(int i=0;i<(s.lowQuality?9:15);i++){
            int n=40;for(int j=0;j<=n;j++){
                double t=j/(double)n,a=-PI+t*TAU,e=.23+i*.045+.065*Math.sin(a*2+i*.37+s.age*.006);
                angular(j,a,e,r*(1.63+(i%3)*.12));
            }
            stroke(i%6==0?OilBrush.GOLD:OilBrush.BLUE,n,r*.055,s.layer(.18,1)*(i%6==0?.22:.48),31+i*1.8,48,false);
        }
    }
    private void sunCrown(){
        double f=s.layer(0,.76),cx=r*.30,cy=1.62+r*.35,cz=r*1.48;
        int petals=s.lowQuality?21:31,n=s.lowQuality?14:20;
        for(int i=0;i<petals;i++){
            double a=i*TAU/petals+.09*Math.sin(i*1.7),length=r*(.29+.09*s.random(1700+i));
            if(Math.sin(a)<0)length*=.64;
            for(int j=0;j<=n;j++){
                double t=j/(double)n,turn=a+.42*Math.sin(t*PI)+.018*Math.sin(s.age*.025+i),rr=length*(.20+.80*t);
                point(j,cx+Math.cos(turn)*rr,cy+Math.sin(turn)*rr,cz-r*(.025+.13*Math.sin(PI*t)));
            }
            stroke(OilBrush.GOLD,n,r*(.027+.009*s.random(1900+i)),f*.94,64+i*.62,42,false);
        }
        // A compact bowl of dark loaded paint holds the flower; no luminous centre.
        for(int i=0;i<5;i++){
            for(int j=0;j<=32;j++){
                double t=j/32.0,a=-.3+t*TAU*1.35+i*.75,rr=r*(.012+.065*t+i*.004);
                point(j,cx+Math.cos(a)*rr,cy+Math.sin(a)*rr*.82,cz-r*.16);
            }
            int first=s.frame.alpha.vertexCount;stroke(OilBrush.GOLD,32,r*.028,f*.98,75+i*3,30,false);
            for(int v=first;v<s.frame.alpha.vertexCount;v++){int p=v*9;s.frame.alpha.vertices[p+5]*=.37f;s.frame.alpha.vertices[p+6]*=.27f;s.frame.alpha.vertices[p+7]*=.24f;}
        }
    }
    private void flowerBanks(){
        for(int i=0;i<5;i++){
            double a=i==0?-.72:i==1?.91:i==2?2.52:i==3?-2.48:-1.52;
            card(OilBrush.FLOWERS,a+.012*Math.sin(s.age*.018+i),r*(i<2?.91+i*.045:1.10+(i%2)*.10),-r*.035,r*(i==0?.40:.27),r*(i==0?.35:.25),s.layer(.10,.86)*on(78+i*7,116+i*7)*(i==2?.55:.92),0,1,true);
        }
    }
    private void flock(){
        int count=Math.min(s.decorationBudget,s.lowQuality?14:24);
        for(int i=0;i<count;i++){
            double u=(s.random(2100+i)+Math.max(0,s.age-110)*.00062)%1;
            double a=-PI+u*TAU,e=.20+.18*s.random(2200+i)+.012*Math.sin(s.age*.02+i),rr=r*(1.13+.74*s.random(2300+i));
            double fade=s.layer(0,.58)*on(104,145)*smooth(span(u,0,.025))*(1-smooth(span(u,.975,1)));
            double size=r*(.037+.022*s.random(2400+i));
            card(OilBrush.CROW,a,rr*Math.cos(e),1.62+rr*Math.sin(e)-size*.2,size*1.65,size*(.68+.10*Math.sin(s.age*.12+i)),fade*.90,0,1,false);
            s.frame.particleCount++;
        }
    }
}
