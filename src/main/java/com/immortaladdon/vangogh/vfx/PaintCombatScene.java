package com.immortaladdon.vangogh.vfx;

/** Generated oil chips and authored knife gestures. Reused buffers, no light/post geometry. */
public final class PaintCombatScene {
    public static final int STRIDE=9,MAX_VERTICES=12000;
    public static final int MARK=0,DETONATE=1,PORTRAIT=2,CAFE=3;
    public interface Ground {double height(double x,double z);}
    private Ground ground=(x,z)->Double.NaN;
    public final float[] vertices=new float[MAX_VERTICES*STRIDE];
    public int vertexCount,primaryBrushes,returnStreams,crowFeathers,petalCount;
    private final double[] line=new double[65*3],left=new double[65*3],right=new double[65*3];
    private static final double PI=Math.PI,TAU=PI*2;
    private double alpha;
    public void setGround(Ground value){ground=value==null?(x,z)->Double.NaN:value;}
    public PaintCombatScene update(int kind,long seed,boolean yellow,int layers,int cap,double width,double height,
            double radius,double age,double life,double ownerX,double ownerY,double ownerZ){
        vertexCount=primaryBrushes=returnStreams=crowFeathers=petalCount=0;
        if(!Double.isFinite(age+life)||life<=0||age<0||age>=life)return this;
        width=finite(width,.6,.15,8);height=finite(height,1.8,.25,12);radius=finite(radius,4,1,6);
        double t=age/life;
        alpha=kind==MARK?.90*Math.min(1,(life-age)/7):smooth(Math.min(1,age/2+.18))*Math.pow(1-t,.65);
        if(kind==MARK)marks(seed,yellow,Math.min(12,Math.max(0,layers)),Math.max(1,cap),width,height);
        if(kind==DETONATE){if(yellow)sunburst(seed,height,radius,t,ownerX,ownerY,ownerZ);else knifeBurst(seed,width,height,radius,t);}
        if(kind==PORTRAIT||kind==CAFE){alpha=.82*Math.min(1,age/5+.1)*Math.min(1,(life-age)/12);talent(seed,kind==CAFE,width,height,age);}
        return this;
    }
    private void marks(long seed,boolean yellow,int count,int cap,double width,double height){
        // Body-attached irregular chips: broad ragged dabs wrap around the target circumference.
        for(int i=0;i<count;i++){
            double angle=noise(seed,i)*TAU,y=height*(.18+.64*noise(seed+41,i));
            double spread=.32+.20*noise(seed+19,i),size=Math.min(height*.27,.47)*( .75+.4*noise(seed+83,i));
            double rr=width*.54+.024;
            if(count>=cap)chip(yellow?OilBrush.BLUE:OilBrush.GOLD,angle,y,rr-.003,spread*1.20,size*1.15,.86,0);
            chip(yellow?OilBrush.GOLD:OilBrush.MARK,angle,y,rr,spread,size,1,i%4);
            primaryBrushes++;
        }
    }
    private void chip(int tile,double angle,double y,double rr,double spread,double size,double opacity,int variant){
        for(int k=0;k<6;k++){
            double u0=k/6.0,u1=(k+1.0)/6,a0=angle+(u0-.5)*spread,a1=angle+(u1-.5)*spread;
            double lean0=(u0-.5)*size*.22,lean1=(u1-.5)*size*.22;
            quad(tile,Math.cos(a0)*rr,y-size*.5+lean0,Math.sin(a0)*rr,
                Math.cos(a1)*rr,y-size*.5+lean1,Math.sin(a1)*rr,Math.cos(a1)*rr,y+size*.5+lean1,Math.sin(a1)*rr,
                Math.cos(a0)*rr,y+size*.5+lean0,Math.sin(a0)*rr,u0,u1,1,0,opacity,1,1,1);
        }
    }
    private void knifeBurst(long seed,double width,double height,double radius,double t){
        double y=height*.53,reach=radius*(.17+.78*smooth(Math.min(1,t*1.8)));
        if(t<.32){
            for(int j=0;j<=12;j++){double q=j/12.0;point(j,(q-.5)*(width+1.15),y+(q-.5)*(height+.4),-.08+.08*Math.sin(q*PI));}
            stroke(OilBrush.KNIFE,12,.22*(1-t),1-t/.32,false,false,1,1,1);
        }
        int count=3+(int)(noise(seed,7)*3);
        for(int i=0;i<count;i++){
            double a=i*TAU/count+.28*(noise(seed+11,i)-.5);
            for(int j=0;j<=24;j++){
                double q=j/24.0,turn=a+.83*q-.34*q*q,rr=.12+reach*q;
                point(j,Math.cos(turn)*rr,y+Math.sin(turn)*rr*.70+.15*Math.sin(PI*q),.30*Math.sin(q*PI)+(i%2)*.09);
            }
            stroke(OilBrush.BLUE,24,.26+.09*(i%2),.96,false,false,1,1,1);primaryBrushes++;
        }
        for(int i=0;i<13;i++){
            double a=noise(seed+63,i)*TAU,rr=radius*(.18+t*.72)*(.65+.3*noise(seed+89,i)),x=Math.cos(a)*rr;
            double yy=y+Math.sin(a)*rr*.6-t*.45,z=.15+(noise(seed+93,i)-.5)*.8;
            for(int j=0;j<=5;j++){double q=j/5.0;point(j,x+q*.40*Math.cos(a+.6),yy+q*.40*Math.sin(a+.6),z+.07*Math.sin(PI*q));}
            stroke(OilBrush.KNIFE,5,.085,.82,false,false,.09,.12,.23);crowFeathers++;
        }
        for(int i=0;i<3;i++){
            double a=noise(seed+137,i)*TAU;
            for(int j=0;j<=10;j++){double q=j/10.0,rr=.05+.80*q;point(j,Math.cos(a+q*.32)*rr,0,Math.sin(a+q*.32)*rr);}
            stroke(OilBrush.BLUE,10,.21,.55*(1-t),true,false,.28,.35,.58);
        }
    }
    private void sunburst(long seed,double height,double radius,double t,double ox,double oy,double oz){
        double y=height*.53,open=smooth(Math.min(1,t*2.8)),reach=Math.min(2.8,radius*.60)*open*(1-.25*smooth(Math.max(0,(t-.55)/.45)));
        int count=14+(int)(noise(seed,29)*5);
        for(int i=0;i<count;i++){
            double a=i*TAU/count+.12*Math.sin(i*2.2),length=reach*(.82+.18*noise(seed+23,i));
            for(int j=0;j<=16;j++){
                double q=j/16.0,turn=a+.40*Math.sin(q*PI),rr=.17+length*q;
                point(j,Math.cos(turn)*rr,y+Math.sin(turn)*rr*.86,.18-.39*Math.sin(q*PI));
            }
            stroke(OilBrush.GOLD,16,.25+.10*noise(seed+53,i),.98,false,false,1,1,1);petalCount++;primaryBrushes++;
        }
        for(int i=0;i<4;i++){
            for(int j=0;j<=20;j++){double q=j/20.0,a=q*TAU*1.25+i*1.2,rr=(.035+.28*q)*(.6+.4*open);point(j,Math.cos(a)*rr,y+Math.sin(a)*rr*.85,-.25-i*.008);}
            stroke(OilBrush.GOLD,20,.17,.98,false,false,.35,.25,.19);
        }
        if(!Double.isFinite(ox+oy+oz)||ox*ox+oy*oy+oz*oz>96*96)return;
        int streams=2+(int)(noise(seed,48)*2);
        for(int i=0;i<streams;i++){
            double from=Math.max(0,t*1.75-.52),to=Math.min(1,t*1.75+.03);
            if(to<=from)continue;
            for(int j=0;j<=24;j++){
                double q=from+(to-from)*j/24.0,arc=Math.sin(PI*q),side=(i-1)*.30;
                point(j,ox*q+side*arc,y+(oy+.8-y)*q+arc*(.55+i*.18),oz*q+Math.sin(q*PI*1.5+i)*arc*.28);
            }
            stroke(OilBrush.GOLD,24,.075+.02*i,.78,false,false,.9,.9,.85);returnStreams++;
        }
    }
    private void talent(long seed,boolean cafe,double width,double height,double age){
        for(int i=0;i<(cafe?3:5);i++){
            for(int j=0;j<=20;j++){
                double q=j/20.0,a=i*1.37+age*(cafe?.011:.055)+q*(cafe?.67:1.1),rr=cafe?Math.min(.76,width*.66+.18):width*.55+.05;
                point(j,Math.cos(a)*rr,cafe?0:height*(.12+i*.14+q*.10),Math.sin(a)*rr);
            }
            stroke(i%2==0||cafe?OilBrush.GOLD:OilBrush.BLUE,20,cafe?.15:.10,cafe?.64:.88,cafe,!cafe,1,1,1);primaryBrushes++;
        }
    }
    private void point(int j,double x,double y,double z){int p=j*3;line[p]=x;line[p+1]=y;line[p+2]=z;}
    private void stroke(int tile,int n,double width,double opacity,boolean floor,boolean body,double red,double green,double blue){
        for(int j=0;j<=n;j++){
            int p=j*3,a=Math.max(0,j-1)*3,b=Math.min(n,j+1)*3;
            double tx=line[b]-line[a],ty=line[b+1]-line[a+1],tz=line[b+2]-line[a+2];
            double sx=floor?-tz:-ty,sy=floor?0:tx,sz=floor?tx:0;
            if(body){sx=ty*line[p+2];sy=tz*line[p]-tx*line[p+2];sz=-ty*line[p];}
            double norm=Math.sqrt(sx*sx+sy*sy+sz*sz);if(norm<1e-8){sx=1;sy=sz=0;norm=1;}
            double q=j/(double)n,w=width*(.48+.52*Math.sin(PI*q))*.5/norm;
            left[p]=line[p]+sx*w;left[p+1]=line[p+1]+sy*w;left[p+2]=line[p+2]+sz*w;
            right[p]=line[p]-sx*w;right[p+1]=line[p+1]-sy*w;right[p+2]=line[p+2]-sz*w;
            if(floor){left[p+1]=ground.height(left[p],left[p+2])+.032;right[p+1]=ground.height(right[p],right[p+2])+.032;}
        }
        for(int j=0;j<n;j++){
            int a=j*3,b=(j+1)*3;
            if(floor){double lo=Math.min(Math.min(left[a+1],right[a+1]),Math.min(left[b+1],right[b+1])),hi=Math.max(Math.max(left[a+1],right[a+1]),Math.max(left[b+1],right[b+1]));if(!Double.isFinite(lo+hi)||hi-lo>.55)continue;}
            quad(tile,left[a],left[a+1],left[a+2],left[b],left[b+1],left[b+2],right[b],right[b+1],right[b+2],right[a],right[a+1],right[a+2],j/(double)n,(j+1.0)/n,0,1,opacity,red,green,blue);
        }
    }
    private void quad(int tile,double x0,double y0,double z0,double x1,double y1,double z1,double x2,double y2,double z2,double x3,double y3,double z3,
            double u0,double u1,double v0,double v1,double opacity,double red,double green,double blue){
        if(!Double.isFinite(x0+y0+z0+x1+y1+z1+x2+y2+z2+x3+y3+z3))return;
        v(tile,x0,y0,z0,u0,v0,opacity,red,green,blue);v(tile,x1,y1,z1,u1,v0,opacity,red,green,blue);v(tile,x2,y2,z2,u1,v1,opacity,red,green,blue);
        v(tile,x0,y0,z0,u0,v0,opacity,red,green,blue);v(tile,x2,y2,z2,u1,v1,opacity,red,green,blue);v(tile,x3,y3,z3,u0,v1,opacity,red,green,blue);
    }
    private void v(int tile,double x,double y,double z,double u,double v,double opacity,double red,double green,double blue){
        if(vertexCount>=MAX_VERTICES)throw new IllegalStateException("combat painting budget");int p=vertexCount++*9;
        vertices[p]=(float)x;vertices[p+1]=(float)y;vertices[p+2]=(float)z;vertices[p+3]=(float)OilBrush.u(tile,u);vertices[p+4]=(float)OilBrush.v(tile,v);
        vertices[p+5]=(float)red;vertices[p+6]=(float)green;vertices[p+7]=(float)blue;vertices[p+8]=(float)Math.max(0,Math.min(1,opacity*alpha));
    }
    private static double smooth(double t){return t*t*(3-2*t);}
    private static double finite(double v,double d,double lo,double hi){return Double.isFinite(v)?Math.max(lo,Math.min(hi,v)):d;}
    private static double noise(long seed,int n){long x=seed+n*0x9E3779B97F4A7C15L;x=(x^x>>>30)*0xBF58476D1CE4E5B9L;x=(x^x>>>27)*0x94D049BB133111EBL;return ((x^x>>>31)>>>11)*0x1.0p-53;}
}
