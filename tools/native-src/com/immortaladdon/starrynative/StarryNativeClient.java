package com.immortaladdon.starrynative;

import com.immortaladdon.vangogh.client.vfx.StarryRenderer;
import com.immortaladdon.vangogh.client.vfx.StarryRenderSettings;
import com.immortaladdon.vangogh.client.vfx.StarryPigmentShader;
import com.immortaladdon.vangogh.client.vfx.StarryPostProcess;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.CameraType;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.opengl.GL11;
import java.io.BufferedWriter;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;
import java.lang.reflect.Field;

@Mod.EventBusSubscriber(modid = "starry_native_probe", value = Dist.CLIENT)
public final class StarryNativeClient {
    private static BufferedWriter frames;
    private static long lastFrame;
    private static int samples, screenshots, errors, activeFrames, peakVertices;
    private static double peakAge = -1;
    private static final int[] stageActive = new int[7];
    private static final double[] stageAge = {-1,-1,-1,-1,-1,-1,-1};
    private static final double[] stageLight = new double[7], stageBloom = new double[7];
    private static double lastLight, lastBloom;
    private static boolean assets, exiting, materialDrawn;
    private static int combatFrames,markFrames,effectFrames,combatPeak;
    private static final boolean[] observedYellow=new boolean[7];
    private static final Set<String> SHOTS = new HashSet<>();
    private static String lastMenu="";
    private static void beforeWorld(Minecraft mc) {
        try {
            if(Files.exists(StarryNativeProbe.OUT.resolve("stop-request.txt"))) {
                StarryNativeProbe.report("preWorldDeadline",true);
                StarryNativeProbe.report("passed",false);
                StarryNativeProbe.report("shutdownRequested",true);
                mc.m_91395_();return;
            }
            var screen=mc.f_91080_;
            String description=screen==null?"null":screen.getClass().getName()+" title="+screen.m_96636_().getString();
            if(screen!=null)for(int n=0;n<screen.m_6702_().size();n++)if(screen.m_6702_().get(n) instanceof net.minecraft.client.gui.components.AbstractWidget widget)
                description+=" | "+n+":"+widget.m_6035_().getString()+" active="+widget.f_93623_;
            if(!description.equals(lastMenu)) {lastMenu=description;StarryNativeProbe.log("PRE_WORLD_SCREEN "+description);}
            var action=StarryNativeProbe.OUT.resolve("menu-action.txt");
            if(Files.exists(action)) {
                String value=Files.readString(action).trim();Files.delete(action);
                if(value.equals("open-existing") && screen instanceof net.minecraft.client.gui.screens.TitleScreen) {
                    StarryNativeProbe.log("OPEN_EXISTING_TEST_WORLD");mc.m_231466_().m_233133_(screen,"永生·零");
                } else if(value.startsWith("button:") && screen!=null) {
                    int index=Integer.parseInt(value.substring(7));
                    var child=screen.m_6702_().get(index);
                    if(child instanceof net.minecraft.client.gui.components.AbstractButton button && button.f_93623_) {
                        StarryNativeProbe.log("TEST_MENU_BUTTON "+button.m_6035_().getString());button.m_5691_();
                    }
                }
            }
        } catch(Exception e) {StarryNativeProbe.log("PRE_WORLD_DIAGNOSTIC "+e);}
    }
    private static int metric(String name) {
        try { Field f = StarryRenderer.class.getDeclaredField(name); f.setAccessible(true); return f.getInt(null); }
        catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
    }
    @SubscribeEvent public static void client(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91073_ == null || mc.f_91074_ == null) {beforeWorld(mc);return;}
        if (Files.exists(StarryNativeProbe.OUT.resolve("stop-request.txt"))) {
            StarryNativeProbe.failed = true; StarryNativeProbe.complete = true;
            StarryNativeProbe.report("deadlineRequested", true);
        }
        // hideGui would also suppress the real RenderGuiEvent.Post vignette under test.
        // Hide named default overlays below while preserving the GUI pass itself.
        mc.f_91066_.f_92062_ = false;
        mc.f_91066_.m_92157_(CameraType.FIRST_PERSON);
        if (mc.f_91080_ != null && !exiting) mc.m_91152_(null);
        StarryRenderSettings.lowQuality = StarryNativeProbe.stage==2 || StarryNativeProbe.stage==4;
        if (!assets) {
            assets = true;
            try {
                for (String name : new String[]{"textures/vfx/oil_atlas.png", "textures/vfx/knife_mask.png", "sounds/starry/idle.ogg", "shaders/core/starry_pigment.json", "shaders/core/starry_pigment.vsh", "shaders/core/starry_pigment.fsh"})
                    if (mc.m_91098_().m_213713_(new ResourceLocation("vangogh", name)).isEmpty())
                        throw new IllegalStateException("Resource absent " + name);
                StarryNativeProbe.report("clientResourcesPresent", true);
                Field field=StarryPigmentShader.class.getDeclaredField("program");field.setAccessible(true);
                if(field.get(null)==null)throw new IllegalStateException("Production pigment shader fell back or failed registration");
                StarryNativeProbe.report("pigmentShaderRegistered", true);
                StarryNativeProbe.report("postDisabledBySpec", true);
                StarryNativeProbe.log("CLIENT_READY actual atlas+idle+registered pigment shader");
            } catch (Throwable e) { fail(e); }
        }
        TerrainNativeCases.client(mc);
        if (StarryNativeProbe.complete && !exiting) {
            exiting = true;
            try {
                if (frames != null) { frames.close(); frames = null; }
                boolean cleaned = StarryRenderer.localAgeTicks() < 0 && StarryRenderer.atmosphere() == 0;
                StarryNativeProbe.report("frames", samples);
                StarryNativeProbe.report("screenshots", screenshots);
                StarryNativeProbe.report("activeFrames", activeFrames);
                StarryNativeProbe.report("peakAge", peakAge);
                StarryNativeProbe.report("peakVertices", peakVertices);
                StarryNativeProbe.report("glErrorFrames", errors);
                StarryNativeProbe.report("clientCleaned", cleaned);
                StarryNativeProbe.report("pigmentDrawPassObserved", materialDrawn);
                StarryNativeProbe.report("postStatus", StarryPostProcess.status());
                StarryNativeProbe.report("postFailure", StarryPostProcess.failureMessage());
                StarryNativeProbe.report("depthCopy", StarryPostProcess.depthDescription());
                StarryNativeProbe.report("lightingPasses", StarryPostProcess.lightingPasses);
                StarryNativeProbe.report("bloomPasses", StarryPostProcess.bloomPasses);
                StarryNativeProbe.report("sceneCaptures", StarryPostProcess.captures);
                StarryNativeProbe.report("targetAllocations", StarryPostProcess.reallocations);
                StarryNativeProbe.report("sameFramePixelSamples", StarryPostProcess.diagnosticSamples);
                StarryNativeProbe.report("sameFrameLightPositiveDelta", StarryPostProcess.diagnosticLightDelta);
                StarryNativeProbe.report("sameFrameBloomPositiveDelta", StarryPostProcess.diagnosticBloomDelta);
                StarryNativeProbe.report("sameFrameLightMax", StarryPostProcess.diagnosticLightMax);
                StarryNativeProbe.report("sameFrameBloomMax", StarryPostProcess.diagnosticBloomMax);
                StarryNativeProbe.report("sameFrameLightByStage", stageLight);
                StarryNativeProbe.report("sameFrameBloomByStage", stageBloom);
                boolean postReleased = StarryPostProcess.ownedWidth() == 0 && !StarryPostProcess.active();
                StarryNativeProbe.report("postTargetsReleased", postReleased);
                boolean postDrawn = StarryPostProcess.lightingPasses == 0 && StarryPostProcess.bloomPasses == 0 && StarryPostProcess.captures == 0;
                StarryNativeProbe.report("zeroPostPasses",postDrawn);
                StarryNativeProbe.report("observedYellowByStage",observedYellow);
                StarryNativeProbe.report("combatFrames",combatFrames);
                StarryNativeProbe.report("markFrames",markFrames);
                StarryNativeProbe.report("effectFrames",effectFrames);
                StarryNativeProbe.report("combatPeakVertices",combatPeak);
                boolean combatClean=com.immortaladdon.vangogh.client.vfx.PaintCombatRenderer.lastMarks==0 && com.immortaladdon.vangogh.client.vfx.PaintCombatRenderer.lastEffects==0;
                StarryNativeProbe.report("combatClean",combatClean);
                StarryNativeProbe.report("activeFramesByStage", stageActive);
                StarryNativeProbe.report("peakAgeByStage", stageAge);
                boolean coverage = StarryNativeProbe.SHUTDOWN_ONLY
                        ? stageActive[1] > 0 && stageAge[1] >= 5
                        : stageActive[1]>20 && stageActive[2]>20 && stageActive[3]>20 && stageActive[4]>20
                          && stageAge[1]>=260 && stageAge[2]>=260 && stageAge[3]>=260 && stageAge[4]>=260
                          && !observedYellow[1] && !observedYellow[2] && observedYellow[3] && observedYellow[4]
                          && combatFrames>10 && markFrames>0 && effectFrames>0 && combatClean && screenshots>=40;
                boolean terrainPassed=TerrainNativeCases.finish();
                boolean materialPassed=MaterialNativeCases.finish();
                boolean enclosurePassed=EnclosureNativeCases.finish();
                StarryNativeProbe.report("enclosurePassed",enclosurePassed);
                StarryNativeProbe.report("materialMotionPassed",materialPassed);
                boolean easterPassed=EasterNativeCases.finish();
                boolean passed = easterPassed && enclosurePassed && materialPassed && terrainPassed && !StarryNativeProbe.failed && cleaned && errors == 0 && coverage && materialDrawn && postDrawn && postReleased;
                StarryNativeProbe.report("passed", passed);
                StarryNativeProbe.log(passed ? "NATIVE_DONE PASS" : "NATIVE_DONE FAIL");
                IntegratedServer server = mc.m_91092_();
                // Match PauseScreen.m_261092_: close the level's connection BEFORE
                // Minecraft.clearLevel waits for the integrated server to stop.
                StarryNativeProbe.log("NATIVE_DISCONNECT_BEGIN");
                mc.f_91073_.m_7462_();
                mc.m_91399_();
                boolean stopped = server != null && server.m_129782_();
                StarryNativeProbe.report("disconnectReturned", true);
                StarryNativeProbe.report("integratedServerStopped", stopped);
                StarryNativeProbe.log("NATIVE_DISCONNECT_RETURNED serverStopped=" + stopped);
                if (!stopped) throw new IllegalStateException("Integrated server did not stop normally");
            } catch (Throwable e) {
                fail(e);
                StarryNativeProbe.report("passed", false);
            }
            // clearLevel performs nested render passes while awaiting the server.
            // Only stop the main loop after that call has returned, never in render().
            StarryNativeProbe.report("shutdownRequested", true);
            StarryNativeProbe.log("NATIVE_SHUTDOWN_REQUESTED");
            mc.m_91395_();
        }
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void hideDefaultOverlay(RenderGuiOverlayEvent.Pre event) {
        if (!exiting) event.setCanceled(true);
    }
    @SubscribeEvent public static void render(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || exiting) return;
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91073_ == null || mc.f_91074_ == null || !assets) return;
        try {
            if (frames == null) {
                Files.createDirectories(StarryNativeProbe.OUT.resolve("captures"));
                frames = Files.newBufferedWriter(StarryNativeProbe.OUT.resolve("frames.csv"));
                frames.write("frame,serverTick,stage,age,frameMs,vertices,particles,rays,atmosphere,glError,yaw,postActive,lightPasses,bloomPasses,yellow,combatVertices,marks,effects\n");
            }
            long now = System.nanoTime();
            double age = StarryRenderer.localAgeTicks();
            EasterNativeCases.observe();
            int vertices = metric("vertices"), particles = metric("particles"), rays = metric("rays");
            if(vertices>0 && !materialDrawn) {
                Field programField=StarryPigmentShader.class.getDeclaredField("program");programField.setAccessible(true);
                Object program=programField.get(null);
                if(program==null)throw new IllegalStateException("Pigment shader lost while rendering");
                Field pass=program.getClass().getDeclaredField("materialPass");pass.setAccessible(true);
                materialDrawn=pass.getInt(program)==1 || pass.getInt(program)==2;
            }
            TerrainNativeCases.inspect(mc);
            MaterialNativeCases.inspect(mc);
            int error = GL11.glGetError(); if (error != GL11.GL_NO_ERROR) errors++;
            int stage = Math.max(0, Math.min(6, StarryNativeProbe.stage));
            observedYellow[stage] |= StarryRenderer.viewerYellow();
            int combatVertices=com.immortaladdon.vangogh.client.vfx.PaintCombatRenderer.lastVertices;
            int marks=com.immortaladdon.vangogh.client.vfx.PaintCombatRenderer.lastMarks,effects=com.immortaladdon.vangogh.client.vfx.PaintCombatRenderer.lastEffects;
            if(combatVertices>0){combatFrames++;combatPeak=Math.max(combatPeak,combatVertices);}
            if(marks>0)markFrames++;if(effects>0)effectFrames++;
            stageLight[stage] += StarryPostProcess.diagnosticLightDelta - lastLight;
            stageBloom[stage] += StarryPostProcess.diagnosticBloomDelta - lastBloom;
            lastLight = StarryPostProcess.diagnosticLightDelta; lastBloom = StarryPostProcess.diagnosticBloomDelta;
            if (age >= 0 && vertices > 0) { activeFrames++; stageActive[stage]++; }
            stageAge[stage] = Math.max(stageAge[stage], age);
            peakAge = Math.max(peakAge, age); peakVertices = Math.max(peakVertices, vertices);
            frames.write(samples++ + "," + StarryNativeProbe.tick + "," + StarryNativeProbe.stage + "," + age + ","
                    + (lastFrame == 0 ? 0 : (now-lastFrame)/1e6) + "," + vertices + "," + particles + "," + rays + ","
                    + StarryRenderer.atmosphere() + "," + error + "," + mc.f_91074_.m_146908_() + "," + StarryPostProcess.active()
                    + "," + StarryPostProcess.lightingPasses + "," + StarryPostProcess.bloomPasses + ","+StarryRenderer.viewerYellow()+","+combatVertices+","+marks+","+effects+"\n"); lastFrame = now;
            int sample = age >= 0 && age <= 300 ? ((int)age / 4) * 4 : -1;
            int tick = StarryNativeProbe.tick;
            String name = stage==5 ? String.format("combat-t%03d",((tick-1440)/2)*2) : sample >= 0 ? String.format("stage%d-t%03d", stage, sample) :
                    tick >= 60 && tick < 70 && age < 0 ? "baseline-daylight" :
                    ((tick >= 403 && tick < 410) || (tick >= 743 && tick < 750)) && age < 0 ? "stage" + stage + "-cleaned" : null;
            if (name != null && !MaterialNativeCases.capturing() && SHOTS.add(name)) {
                try (NativeImage image = Screenshot.m_92279_(mc.m_91385_())) {
                    image.m_85066_(StarryNativeProbe.OUT.resolve("captures").resolve(name + ".png"));
                }
                screenshots++;
            }
        } catch (Throwable e) { fail(e); }
    }
    private static void fail(Throwable error) {
        StarryNativeProbe.failed = true; StarryNativeProbe.complete = true;
        StarryNativeProbe.report("clientFailure", error.toString());
        StarryNativeProbe.log("CLIENT_FAILED " + error);
    }
}
