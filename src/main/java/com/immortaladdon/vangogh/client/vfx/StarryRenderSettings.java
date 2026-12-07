package com.immortaladdon.vangogh.client.vfx;

/** Session-only controls: no options.txt, world data or server settings are changed. */
public final class StarryRenderSettings {
    public static boolean lowQuality;
    public static float brightness = 1.0f;
    // The oil-painting preset uses neighbouring pigment colours, without post glow or relighting.
    // These retained diagnostic fields are not consumed by the production renderer.
    public static boolean bloomEnabled = false, lightEnabled = false;
    public static float bloomStrength = 0, lightStrength = 0;
    public static double previewSpeed = 1.0;
    public static final int MAX_INSTANCES = 4;
    public static final int FULL_INSTANCES = 2;
    public static final int PARTICLE_BUDGET = 2800;
    public static final int GROUND_RAYS_PER_TICK = 64;
    public static final double MAX_DISTANCE = 96.0;
    private StarryRenderSettings() { }
}
