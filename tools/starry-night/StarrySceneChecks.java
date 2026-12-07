import com.immortaladdon.vangogh.vfx.StarryScene;
import java.util.Arrays;

/** Independent invariants over real emitted Forge geometry, not a copied timeline model. */
public final class StarrySceneChecks {
    private static long checks;
    private static int peakVertices,peakParticles,lowPeak;
    private static final StarryScene.Ground FLAT=(x,z)->0;
    private static void require(boolean valid,String message) { checks++;if(!valid) throw new AssertionError(message); }
    public static void main(String[] args) {
        if(args.length>0 && args[0].equals("--landscape")) { landscapeRise();return; }
        if(args.length>0 && args[0].equals("--ribbon")) { ribbonSeams();return; }
        long started=System.nanoTime();
        for(boolean low:new boolean[]{false,true}) for(long seed:new long[]{0,1,-9176331}) for(double radius:new double[]{4,12,24,40}) {
            StarryScene scene=new StarryScene(seed,radius,37,low);
            StarryScene.Frame first=scene.update(0,0,FLAT);
            float[] alphaArray=first.alpha.vertices,addArray=first.additive.vertices,solidArray=first.solid.vertices;
            for(double age:new double[]{0,.01,12,23.99,24,24.01,43,49.99,50,55.99,56,63,72,89.99,90,90.01,104,119.99,120,120.01,135,149.99,150,159.99,160,161,240,12000}) {
                StarryScene.Frame f=scene.update(age,0,FLAT);
                require(f==first,"Frame allocation");require(alphaArray==f.alpha.vertices && addArray==f.additive.vertices && solidArray==f.solid.vertices,"Buffer allocation");
                verify(f,radius,low);
            }
            StarryScene.Frame idle=scene.update(200,0,FLAT);
            double normal=energy(idle);
            require(normal>1,"Idle has visible nonempty geometry");
            double half=energy(scene.update(200,.5,FLAT));
            require(Math.abs(half/normal-.5)<.0001,"Exit alpha is gradual and synchronized");
            StarryScene.Frame gone=scene.update(200,1,FLAT);
            require(gone.alpha.vertexCount+gone.additive.vertexCount+gone.solid.vertexCount==0,"Exact complete exit");
            require(gone.enclosure==0 && gone.vignette==0 && gone.ducking==0,"Exit atmosphere clear");
            scene.setParticleBudget(200);
            require(scene.update(200,0,FLAT).particleCount<=200,"Multi-instance budget enforced");
            scene.setParticleBudget(0);
            StarryScene.Frame noParticles=scene.update(200,0,FLAT);
            require(noParticles.particleCount==0 && noParticles.alpha.vertexCount>2000 && noParticles.additive.vertexCount>200,"Main ribbons survive zero particle budget");
        }
        yawAndDeterminism();
        boundaryAndTerrain();
        StarryScene benchmark=new StarryScene(20261207,12,0,false);
        for(int i=0;i<100;i++) benchmark.update(i*2,0,FLAT);
        long cpu=System.nanoTime();
        for(int i=0;i<400;i++) benchmark.update(120+i*.35,0,FLAT);
        double micros=(System.nanoTime()-cpu)/400000.0;
        System.out.println("PASS checks="+checks+" peakParticles="+peakParticles+" peakVertices="+peakVertices+" lowPeakVertices="+lowPeak+" warmCPU_us_per_update="+Math.round(micros)+" elapsedMs="+(System.nanoTime()-started)/1000000);
    }
    private static void verify(StarryScene.Frame frame,double radius,boolean low) {
        int vertices=0;
        require(frame.particleCount<2400,"Particle cap");peakParticles=Math.max(peakParticles,frame.particleCount);
        require(Float.isFinite(frame.enclosure) && frame.enclosure>=0 && frame.enclosure<=1,"Enclosure finite");
        for(StarryScene.Mesh mesh:new StarryScene.Mesh[]{frame.solid,frame.alpha,frame.additive}) {
            require(mesh.vertexCount%3==0,"Triangles only");require(mesh.vertexCount*9<=mesh.vertices.length,"Capacity");
            vertices+=mesh.vertexCount;
            for(int i=0;i<mesh.vertexCount*9;i++) {
                float value=mesh.vertices[i];require(Float.isFinite(value),"Nonfinite vertex");
                int lane=i%9;
                if(lane<3) require(Math.abs(value)<radius*2.5+4,"Bounded local geometry");
                else require(value>=0 && value<=1,"UV/color normalized");
            }
        }
        peakVertices=Math.max(peakVertices,vertices);
        if(low) {lowPeak=Math.max(lowPeak,vertices);require(vertices<=40000,"Low quality <=40000 vertices");}
    }
    private static double energy(StarryScene.Frame f) {
        double sum=0;for(StarryScene.Mesh m:new StarryScene.Mesh[]{f.solid,f.alpha,f.additive})for(int i=8;i<m.vertexCount*9;i+=9)sum+=m.vertices[i];return sum;
    }
    private static void yawAndDeterminism() {
        StarryScene.Frame a=new StarryScene(31,12,0,false).update(200,0,FLAT);
        StarryScene.Frame b=new StarryScene(31,12,90,false).update(200,0,FLAT);
        StarryScene.Frame same=new StarryScene(31,12,0,false).update(200,0,FLAT);
        for(StarryScene.Mesh[] pair:new StarryScene.Mesh[][]{{a.alpha,b.alpha},{a.additive,b.additive}}) {
            require(pair[0].vertexCount==pair[1].vertexCount,"Yaw does not change count");
            for(int i=0;i<pair[0].vertexCount*9;i+=9) {
                require(Math.abs(pair[0].vertices[i]+pair[1].vertices[i+2]*-1)<.00002,"Yaw X to Z");
                require(Math.abs(pair[0].vertices[i+2]+pair[1].vertices[i])<.00002,"Yaw Z to -X");
            }
        }
        require(Arrays.equals(a.alpha.vertices,same.alpha.vertices) && Arrays.equals(a.additive.vertices,same.additive.vertices),"Same seed/time exact output");
        StarryScene.Frame different=new StarryScene(32,12,0,false).update(200,0,FLAT);
        require(!Arrays.equals(a.alpha.vertices,different.alpha.vertices),"Seed changes painted details");
        StarryScene.Frame east0=new StarryScene(31,12,0,false).update(36,0,FLAT);
        StarryScene.Frame east90=new StarryScene(31,12,90,false).update(36,0,FLAT);
        double[] center0=centroid(east0.additive,600),center90=centroid(east90.additive,600);
        require(center0[0]>8 && Math.abs(center0[2])<2,"Rift is above world east");
        require(Math.abs(center0[0]-center90[0])<.0001 && Math.abs(center0[2]-center90[2])<.0001,"East rift ignores caster yaw");
        String[] phases={"ground","rift","canopy","landscape","star-river","settle","idle"};
        int[] ages={0,24,56,90,120,150,160};StarryScene scene=new StarryScene(0,12,0,false);
        for(int i=0;i<ages.length;i++)require(phases[i].equals(scene.update(ages[i],0,FLAT).phase),"Exact phase boundary "+ages[i]);
    }
    private static double[] centroid(StarryScene.Mesh mesh,int firstVertex) {
        double[] center=new double[3];
        for(int i=firstVertex;i<mesh.vertexCount;i++)for(int k=0;k<3;k++)center[k]+=mesh.vertices[i*9+k]/(mesh.vertexCount-firstVertex);
        return center;
    }

    private static double matchingTop(StarryScene.Frame frame,float red,float green,float blue,double maxX) {
        double top=-Double.MAX_VALUE;
        for(int i=0;i<frame.alpha.vertexCount*9;i+=9) {
            float[] v=frame.alpha.vertices;
            if(v[i]<=maxX && v[i+5]==red && v[i+6]==green && v[i+7]==blue)top=Math.max(top,v[i+1]);
        }
        require(top>-Double.MAX_VALUE,"Expected landscape geometry exists");return top;
    }
    private static void landscapeRise() {
        StarryScene scene=new StarryScene(20261207,12,0,false);
        double mountainEarly=matchingTop(scene.update(91,0,FLAT),.042f,.10f,.22f,100);
        double mountainMid=matchingTop(scene.update(97,0,FLAT),.042f,.10f,.22f,100);
        double mountainFinal=matchingTop(scene.update(105,0,FLAT),.042f,.10f,.22f,100);
        require(mountainEarly<0,"Mountain starts below the ground");
        require(mountainEarly<mountainMid && mountainMid<mountainFinal,"Mountain upper silhouette moves upward");
        double houseEarly=matchingTop(scene.update(100,0,FLAT),.06f,.12f,.22f,100);
        double houseMid=matchingTop(scene.update(107,0,FLAT),.06f,.12f,.22f,100);
        double houseFinal=matchingTop(scene.update(117,0,FLAT),.06f,.12f,.22f,100);
        require(houseEarly<0,"House starts buried");require(houseEarly<houseMid && houseMid<houseFinal,"House moves upward");
        require(Math.abs(houseFinal-matchingTop(scene.update(200,0,FLAT),.06f,.12f,.22f,100))<.00001,"House reaches unchanged idle Y");
        double terrainMountain=matchingTop(scene.update(105,0,(x,z)->2),.042f,.10f,.22f,100);
        require(Math.abs(terrainMountain-mountainFinal-2)<.00001,"Mountain follows ground sampler");
        double terrainHouse=matchingTop(scene.update(117,0,(x,z)->2),.06f,.12f,.22f,100);
        require(Math.abs(terrainHouse-houseFinal-2)<.00001,"House follows ground sampler");
        StarryScene.Frame before=scene.update(108,0,FLAT);
        boolean window=false;
        for(int i=7;i<before.additive.vertexCount*9;i+=9) if(before.additive.vertices[i+1]>.01f && before.additive.vertices[i-2]==.94f && before.additive.vertices[i-1]==.65f && before.additive.vertices[i]==.24f)window=true;
        require(!window,"Windows remain dark until first house finishes rising");
        before=scene.update(121,0,FLAT);window=false;
        for(int i=7;i<before.additive.vertexCount*9;i+=9) if(before.additive.vertices[i+1]>.01f && before.additive.vertices[i-2]==.94f && before.additive.vertices[i-1]==.65f && before.additive.vertices[i]==.24f)window=true;
        require(window,"Windows illuminate after houses arrive");
        System.out.println("PASS landscape-rise checks="+checks+" mountainY="+mountainEarly+","+mountainMid+","+mountainFinal+" firstHouseY="+houseEarly+","+houseMid+","+houseFinal+" terrain rise and delayed window lighting");
    }


    private static void sharedVertex(StarryScene.Mesh mesh,int a,int b) {
        for(int axis=0;axis<3;axis++)require(Float.floatToIntBits(mesh.vertices[a*9+axis])==Float.floatToIntBits(mesh.vertices[b*9+axis]),"Ribbon shared edge differs: "+a+"/"+b+" axis="+axis);
    }
    private static void ribbonSeams() {
        try {
            java.lang.reflect.Method ribbon=StarryScene.class.getDeclaredMethod("ribbon",int.class,int.class,double.class,double.class,int.class,double.class,double.class,double.class,double.class,double.class,StarryScene.Mesh.class);
            ribbon.setAccessible(true);
            for(int type=0;type<=5;type++)for(int id:new int[]{0,2,5})for(float yaw:new float[]{0,37,90}) {
                StarryScene scene=new StarryScene(20261207,12,yaw,false);
                StarryScene.Mesh mesh=scene.update(200,0,FLAT).alpha;mesh.vertexCount=0;
                int previousEnd=-1;
                for(int section=0;section<3;section++) {
                    int segments=section==0?17:section==1?29:11;
                    int start=mesh.vertexCount;
                    ribbon.invoke(scene,type,id,section/3.0,(section+1)/3.0,segments,.25,.4,.6,.8,.9,mesh);
                    if(previousEnd>=0)for(int band=0;band<3;band++) {
                        sharedVertex(mesh,previousEnd+band*6+1,start+band*6);
                        sharedVertex(mesh,previousEnd+band*6+2,start+band*6+5);
                    }
                    for(int segment=0;segment<segments-1;segment++)for(int band=0;band<3;band++) {
                        int a=start+segment*18+band*6,b=a+18;
                        sharedVertex(mesh,a+1,b);sharedVertex(mesh,a+2,b+5);
                    }
                    for(int segment=0;segment<segments;segment++)for(int band=0;band<2;band++) {
                        int a=start+segment*18+band*6,b=a+6;
                        sharedVertex(mesh,a+5,b);sharedVertex(mesh,a+2,b+1);
                    }
                    previousEnd=mesh.vertexCount-18;
                }
                if(type==0 || type==1 || type==3 || type==5)for(int band=0;band<3;band++) {
                    sharedVertex(mesh,previousEnd+band*6+1,band*6);
                    sharedVertex(mesh,previousEnd+band*6+2,band*6+5);
                }

                for(int i=0;i<mesh.vertexCount*9;i++)require(Float.isFinite(mesh.vertices[i]),"Ribbon values finite");
            }
            System.out.println("PASS ribbon-seams checks="+checks+" endpoint float bits identical within segments, across 17/29/11 sections and feather bands; periodic 0/1/3/5 including the full star river");
        } catch(ReflectiveOperationException failure) {throw new AssertionError(failure);}
    }

    private static void boundaryAndTerrain() {
        StarryScene scene=new StarryScene(3,12,0,false);
        final int[] calls={0};StarryScene.Ground terrain=(x,z)->{calls[0]++;return Math.floor(Math.sin(x*.4)*2+Math.cos(z*.3));};
        StarryScene.Frame f=scene.update(200,0,terrain);
        require(calls[0]<1800,"Ground calls are bounded cached samples, not world raycasts");
        require(calls[0]>400,"Ground cached sampler used");
        verify(scene.update(200,0,(x,z)->Double.NaN),12,false);
        verify(new StarryScene(1,Double.NaN,Float.NaN,true).update(Double.NaN,0,FLAT),12,true);
        require(scene.update(200,Double.NaN,FLAT).alpha.vertexCount==0,"Invalid exit fails closed");
        // Stable idle flow is slow but not frozen.
        float[] before=Arrays.copyOf(scene.update(200,0,FLAT).alpha.vertices,scene.update(200,0,FLAT).alpha.vertexCount*9);
        float[] after=Arrays.copyOf(scene.update(201,0,FLAT).alpha.vertices,scene.update(201,0,FLAT).alpha.vertexCount*9);
        require(!Arrays.equals(before,after),"Idle has live flow");
    }
}
