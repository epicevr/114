import com.immortaladdon.vangogh.vfx.StarryScene;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.*;
import java.util.Locale;

/** Exports the same world-space triangles that Forge consumes; no substitute preview geometry. */
public final class StarrySceneExport {
    private static final long SEED=20261207;
    public static void main(String[] args) throws Exception {
        Path output=Paths.get(args.length>0?args[0]:"out/starry-preview");Files.createDirectories(output);
        StringBuilder manifest=new StringBuilder("{\"schema\":\"starry-scene-mesh/1\",\"seed\":"+SEED+",\"radius\":12,\"stride\":9,\"atlas\":\"brush_atlas.png\",\"snapshots\":[");
        int[] ticks={0,12,24,36,48,56,72,90,104,120,135,150,160,200};
        StarryScene full=new StarryScene(SEED,12,0,false);
        for(int i=0;i<ticks.length;i++) {
            String name=String.format(Locale.ROOT,"frame-%03d.json",ticks[i]);
            export(output.resolve(name),full.update(ticks[i],0,(x,z)->0),ticks[i],0);
            if(i>0)manifest.append(',');manifest.append('"').append(name).append('"');
        }
        manifest.append("],\"animation\":[");
        StarryScene low=new StarryScene(SEED,12,0,true);
        int index=0;
        for(int tick=0;tick<=180;tick+=5) {
            String name=String.format(Locale.ROOT,"motion-%03d.json",tick);
            export(output.resolve(name),low.update(tick,0,(x,z)->0),tick,0);
            if(index++>0)manifest.append(',');manifest.append('"').append(name).append('"');
        }
        for(int exit=5;exit<=20;exit+=5) {
            String name=String.format(Locale.ROOT,"exit-%02d.json",exit);
            export(output.resolve(name),low.update(180+exit,exit/20.0,(x,z)->0),180+exit,exit/20.0);
            manifest.append(',').append('"').append(name).append('"');
        }
        manifest.append("]}");Files.writeString(output.resolve("manifest.json"),manifest.toString(),StandardCharsets.UTF_8);
        System.out.println("Exported 14 standard keyframes + 41 low motion/exit frames to "+output.toAbsolutePath());
    }
    private static void export(Path file,StarryScene.Frame f,double age,double exit) throws IOException {
        StringBuilder s=new StringBuilder(1600000);
        s.append("{\"age\":").append(age).append(",\"exit\":").append(exit).append(",\"phase\":\"").append(f.phase).append("\",\"particleCount\":").append(f.particleCount)
            .append(",\"enclosure\":").append(f.enclosure).append(",\"vignette\":").append(f.vignette).append(",\"ducking\":").append(f.ducking).append(",\"solid\":");
        mesh(s,f.solid);s.append(",\"alpha\":");mesh(s,f.alpha);s.append(",\"additive\":");mesh(s,f.additive);s.append('}');
        Files.writeString(file,s.toString(),StandardCharsets.UTF_8);
    }
    private static void mesh(StringBuilder s,StarryScene.Mesh m) {
        s.append("{\"vertexCount\":").append(m.vertexCount).append(",\"vertices\":[");
        for(int i=0;i<m.vertexCount*9;i++) {if(i>0)s.append(',');s.append(Math.round(m.vertices[i]*10000)/10000.0);}
        s.append("]}");
    }
}
