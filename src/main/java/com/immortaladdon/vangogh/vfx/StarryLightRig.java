package com.immortaladdon.vangogh.vfx;

/** Shared, allocation-free light and bloom timing. Positions are yaw-rotated scene-local metres. */
public final class StarryLightRig {
    public static final int LIGHTS = 4, STRIDE = 8;
    public static final double MOON_AZ = .52, MOON_EL = .45, MOON_RADIUS = 1.365;
    private static final ThreadLocal<double[]> POINT = ThreadLocal.withInitial(() -> new double[3]);
    private StarryLightRig() { }

    public static double riverHead(double age) {
        return age <= 156 ? smooth(span(age, 120, 156)) : wrap(1 + (age - 156) * .0016);
    }
    public static double riverPulse(double age) {
        return smooth(span(age, 146, 151)) * (1 - smooth(span(age, 159, 177)));
    }
    public static double skyPulse(double age) {
        return smooth(span(age, 76, 86)) * (1 - smooth(span(age, 92, 106)));
    }
    public static double bloomEnvelope(double age, double exit) {
        return (1 - smooth(clamp(exit))) * smooth(span(age, 24, 40))
                * (.34 + .94 * skyPulse(age) + 1.10 * riverPulse(age));
    }
    public static void comet(double age, double radius, float yaw, double[] out) {
        // Historical diagnostic interface only; the rebuilt painting has no comet emitter.
        out[0]=out[1]=out[2]=0;
    }

    /** Four records: x,y,z,reach,r,g,b,energy. Colours are linear contribution weights. */
    public static int sample(double age, double exit, double radius, float yaw, float[] out) {
        if (out.length < LIGHTS * STRIDE) throw new IllegalArgumentException("32 light floats required");
        double fade = 1 - smooth(clamp(exit));
        double sky = skyPulse(age), river = riverPulse(age);
        double[] p = POINT.get();
        // The early rift is fixed to world EAST, matching the scene's inverse-yaw rift construction.
        put(out, 0, radius * .82, radius * .65, 0, radius * .95, 1, .58, .19,
                fade * smooth(span(age, 24, 38)) * (1 - smooth(span(age, 57, 83))) * 1.05);
        double az = MOON_AZ, el = MOON_EL, rr = radius * MOON_RADIUS;
        p[0] = Math.sin(az) * Math.cos(el) * rr;
        p[1] = radius * .06 + Math.sin(el) * rr;
        p[2] = Math.cos(az) * Math.cos(el) * rr;
        rotate(p, yaw);
        put(out, 1, p[0], p[1], p[2], radius * 1.18, .49, .67, 1,
                fade * smooth(span(age, 58, 80)) * (.13 + .80 * sky));
        comet(age, radius, yaw, p);
        double presence = fade * smooth(span(age, 120, 143));
        put(out, 2, p[0], p[1], p[2], radius * .86, 1, .79, .33,
                presence * (.16 + 1.04 * river));
        // A lower reflected pool travels underneath the same head, rather than pulsing at the player.
        put(out, 3, p[0] * .87, .72, p[2] * .87, radius * 1.02, 1, .60, .22,
                presence * (.11 + .68 * river));
        return LIGHTS;
    }
    private static void put(float[] out, int light, double x, double y, double z, double reach,
                            double r, double g, double b, double energy) {
        int p = light * STRIDE;
        out[p] = (float)x; out[p+1] = (float)y; out[p+2] = (float)z; out[p+3] = (float)reach;
        out[p+4] = (float)r; out[p+5] = (float)g; out[p+6] = (float)b; out[p+7] = (float)energy;
    }
    private static void rotate(double[] p, float yaw) {
        double a = Math.toRadians(yaw), c = Math.cos(a), s = Math.sin(a), x = p[0], z = p[2];
        p[0] = x * c - z * s; p[2] = x * s + z * c;
    }
    private static double wrap(double t) { return t - Math.floor(t); }
    private static double clamp(double t) { return Math.max(0, Math.min(1, t)); }
    private static double span(double t, double a, double b) { return clamp((t-a)/(b-a)); }
    private static double smooth(double t) { return t*t*(3-2*t); }
}
