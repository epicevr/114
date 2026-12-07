import com.immortaladdon.vangogh.vfx.PaintCombatScene;

/** Pure production geometry checks; no game, image capture, or substitute gameplay environment. */
public final class PaintCombatChecks {
    private static long checks;
    private static int peak;
    private static boolean allowGroundGaps;
    private static final PaintCombatScene SCENE = new PaintCombatScene();
    private static void need(boolean value, String why) { checks++; if (!value) throw new AssertionError(why); }
    private static void verify() {
        peak = Math.max(peak, SCENE.vertexCount);
        need(SCENE.vertexCount % 6 == 0, "whole ribbon quads"); need(SCENE.vertexCount <= PaintCombatScene.MAX_VERTICES, "bounded mesh");
        float[] v = SCENE.vertices;
        for (int p = 0; p < SCENE.vertexCount * 9; p++) {
            need(Float.isFinite(v[p]), "finite vertex");
            int lane = p % 9;
            if (lane < 3) need(Math.abs(v[p]) < 100, "bounded local position");
            else if (lane == 3) need(v[p] >= 2 && v[p] <= 10, "continuous brush U");
            else need(v[p] >= 0 && v[p] <= 1, "normalized V/RGBA");
        }
        for (int p = 0; p < SCENE.vertexCount * 9; p += 54) {
            need(v[p + 3] == v[p + 12] && v[p + 21] == v[p + 39], "paired triangle UVs");
            need(v[p + 3] < v[p + 21], "longitudinal U strictly advances");
            for (int k = 0; k < 9; k++) need(v[p + k] == v[p + 27 + k], "triangle 1/2 common corner");
            if (!allowGroundGaps && p + 54 < SCENE.vertexCount * 9 && v[p + 57] > 2.00001f) {
                need(v[p + 39] == v[p + 57], "no U restart at next segment");
                for (int k = 0; k < 3; k++) {
                    need(v[p + 45 + k] == v[p + 54 + k], "left continuous shared edge");
                    need(v[p + 18 + k] == v[p + 63 + k], "right continuous shared edge");
                }
            }
        }
    }
    private static PaintCombatScene update(int kind, long seed, boolean yellow, int layers, int cap, double age, double life) {
        return SCENE.update(kind, seed, yellow, layers, cap, .7, 1.9, 6, age, life, 5, .2, -3);
    }
    private static long hash() { long h = 1; for (int n = 0; n < SCENE.vertexCount * 9; n++) h = h * 31 + Float.floatToIntBits(SCENE.vertices[n]); return h; }
    public static void main(String[] args) {
        float[] retained = SCENE.vertices;
        for (int cap : new int[]{8, 12}) for (boolean yellow : new boolean[]{false, true}) {
            for (int layers = 0; layers <= 14; layers++) {
                update(0, 42, yellow, layers, cap, 45, 10035);
                need(SCENE.primaryBrushes == Math.min(12, layers), "real layer brush count clamped to 12"); verify();
                need(SCENE.vertexCount == Math.min(12, layers) * 48 * (layers >= cap ? 2 : 1), "full stack complementary ridge");
                need(SCENE.vertices == retained, "one reused vertex buffer");
            }
        }
        for (long seed = 0; seed < 32; seed++) for (boolean yellow : new boolean[]{false, true}) {
            for (double age : new double[]{0, .5, 2, 6, 12, 18, 25, 31.9}) {
                update(1, seed, yellow, 0, 8, age, 32); verify();
                if (yellow) {
                    need(SCENE.petalCount >= 14 && SCENE.petalCount <= 18, "14..18 individually brushed petals");
                    need(age >= 28.35 ? SCENE.returnStreams == 0 : SCENE.returnStreams >= 2 && SCENE.returnStreams <= 3,
                            "2..3 warm return streams, released after arrival");
                } else {
                    need(SCENE.primaryBrushes >= 3 && SCENE.primaryBrushes <= 5, "3..5 blue vortex arcs");
                    need(SCENE.crowFeathers == 11 && SCENE.petalCount == 0, "distinct night crow brush fragments");
                }
            }
            update(1, seed, yellow, 0, 8, 12, 32); long before = hash();
            update(1, seed, yellow, 0, 8, 12, 32); need(before == hash(), "deterministic geometry");
            update(1, seed, yellow, 0, 8, 13, 32); need(before != hash(), "continuous explosion animation");
        }
        for (int kind = 0; kind <= 3; kind++) {
            update(kind, 42, true, 12, 12, 0, 160); verify();
            update(kind, 42, true, 12, 12, 159.99, 160); verify();
            update(kind, 42, true, 12, 12, 160, 160); need(SCENE.vertexCount == 0, "exact lifetime release");
            update(kind, 42, true, 12, 12, Double.NaN, 160); need(SCENE.vertexCount == 0, "NaN age fails closed");
            update(kind, 42, true, 12, 12, -1, 160); need(SCENE.vertexCount == 0, "negative age fails closed");
        }
        allowGroundGaps = true;
        SCENE.setGround((x, z) -> x > 0 ? 6 : 0);
        update(1, 14, false, 0, 8, 12, 32); verify();
        for (int p = 0; p < SCENE.vertexCount * 9; p += 27) {
            double a = SCENE.vertices[p + 1], b = SCENE.vertices[p + 10], c = SCENE.vertices[p + 19];
            need(Math.max(a, Math.max(b, c)) - Math.min(a, Math.min(b, c)) < 1, "no short paint spanning six-metre cliff");
        }
        SCENE.setGround((x, z) -> Double.NaN); update(1, 14, false, 0, 8, 12, 32); verify();
        SCENE.setGround(null); update(3, 14, true, 0, 8, 12, 60); verify();
        need(SCENE.vertexCount == 0, "cafe does not invent a floor when terrain is missing");
        SCENE.setGround((x,z)->0); update(3, 14, true, 0, 8, 12, 60); verify();
        need(SCENE.vertexCount == 360 && SCENE.primaryBrushes == 3, "three cafe strokes on actual sampled floor");
        SCENE.update(1, 14, true, 0, 8, Double.NaN, Double.POSITIVE_INFINITY, Double.NaN, 12, 32, 10000, 0, 0);
        verify(); need(SCENE.returnStreams == 0, "distant caster return strands suppressed");
        System.out.println("PaintCombatChecks PASS checks=" + checks + " peakVertices=" + peak + " reusedBuffers=true noGameLaunch=true");
    }
}
