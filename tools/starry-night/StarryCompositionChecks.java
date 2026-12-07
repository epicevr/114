import com.immortaladdon.vangogh.vfx.StarryScene;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Scene-level QA over production geometry. No Minecraft, copied scene model, image inspection,
 * or count-per-float success totals. Projected/alpha statistics are diagnostics, not art approval.
 * Compile all vfx/*.java together, using Java 17; this source intentionally has no Forge dependency.
 */
public final class StarryCompositionChecks {
    private static final int STRIDE = StarryScene.STRIDE;
    private static final int DIRECTIONS = 24;
    private static final double TAU = Math.PI * 2;
    private static final StarryScene.Ground FLAT = (x, z) -> 0;
    private static final List<String> REPORT = new ArrayList<>();
    private static int assertions, scenarioCount, peakVertices, lowPeakVertices, peakSprites;
    private static double minimumSectorArea = Double.POSITIVE_INFINITY;

    private record Scenario(String name, long seed, double radius, float yaw, StarryScene.Ground ground) { }
    private record Stats(int vertices, int sprites, double alphaArea, long positionHash) { }
    private record RayStats(double opacityUpperBound, double additiveAlpha, int alphaLayers, double nearestAlpha) { }
    private record EdgeKey(Position a, Position b) { }
    private record Position(int x, int y, int z) implements Comparable<Position> {
        static Position read(float[] v, int p) {
            return new Position(bits(v[p]), bits(v[p + 1]), bits(v[p + 2]));
        }
        private static int bits(float n) { return Float.floatToIntBits(n == 0 ? 0 : n); }
        @Override public int compareTo(Position b) {
            int c = Integer.compare(x, b.x);
            if (c == 0) c = Integer.compare(y, b.y);
            if (c == 0) c = Integer.compare(z, b.z);
            return c;
        }
    }

    private static void need(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }

    private static void report(String format, Object... arguments) {
        String line = String.format(Locale.ROOT, format, arguments);
        REPORT.add(line);
        System.out.println(line);
    }

    public static void main(String[] args) throws Exception {
        long started = System.nanoTime();
        Path json = null;
        boolean groundCliffsOnly = false;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--json") && i + 1 < args.length) json = Path.of(args[++i]);
            else if (args[i].equals("--ground-cliffs")) groundCliffsOnly = true;
            else throw new IllegalArgumentException("Usage: StarryCompositionChecks [--ground-cliffs] [--json output.json]");
        }
        report("LIMITATION analytic geometry QA only; no image inspection, shader rasterization or art approval");
        if (groundCliffsOnly) {
            for (boolean low : new boolean[]{false, true}) parallelCliffCurrents(low);
        } else {
            boundaryScenarios();
            determinismAndYaw();
            for (boolean low : new boolean[]{false, true}) {
                composition(low, 2399);
                composition(low, 0);
                durationAndExit(low);
                layeredExit(low);
                adaptiveBudget(low);
                terrainSeams(low);
                centralViewDiagnostics(low);
                closedHouseWalls(low);
                zenithMaterial(low);
                parallelCliffCurrents(low);
            }
            closedCurveContract();
        }
        report("PASS scope=%s sceneCases=%d assertions=%d peakVertices=%d lowPeakVertices=%d peakSprites=%d minSectorSolidAngle=%s elapsedMs=%d",
            groundCliffsOnly ? "ground-cliffs-only" : "full", scenarioCount, assertions, peakVertices, lowPeakVertices, peakSprites,
            Double.isFinite(minimumSectorArea) ? String.format(Locale.ROOT, "%.8g", minimumSectorArea) : "not-sampled",
            (System.nanoTime() - started) / 1_000_000);
        if (json != null) {
            if (json.toAbsolutePath().getParent() != null) Files.createDirectories(json.toAbsolutePath().getParent());
            StringBuilder text = new StringBuilder("{\n  \"schema\":\"starry-composition-checks/1\",\n  \"pass\":true,\n  \"artApproved\":false,\n  \"imageInspection\":false,\n  \"scenarioCount\":")
                .append(scenarioCount).append(",\n  \"assertions\":").append(assertions)
                .append(",\n  \"scope\":\"").append(groundCliffsOnly ? "ground-cliffs-only" : "full").append('"')
                .append(",\n  \"peakVertices\":").append(peakVertices)
                .append(",\n  \"lowPeakVertices\":").append(lowPeakVertices)
                .append(",\n  \"peakSprites\":").append(peakSprites).append(",\n  \"observations\":[\n");
            for (int i = 0; i < REPORT.size(); i++) {
                if (i != 0) text.append(",\n");
                text.append("    \"").append(REPORT.get(i).replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
            }
            Files.writeString(json, text.append("\n  ]\n}\n").toString(), StandardCharsets.UTF_8);
        }
    }

    private static void boundaryScenarios() {
        // Deliberately different failure modes; not a Cartesian product with inflated success counts.
        List<Scenario> cases = List.of(
            new Scenario("small-negative-yaw", 0, 4, -720.125f, FLAT),
            new Scenario("default-cliff", 20261207, 12, 37, (x, z) -> x < 0 ? 0 : 4),
            new Scenario("large-slope", Long.MIN_VALUE, 40, 359.999f, (x, z) -> x * .09 + z * .035),
            new Scenario("negative-radius", Long.MAX_VALUE, -1e9, Float.MAX_VALUE, FLAT),
            new Scenario("oversize-radius", -1, 1e9, -Float.MAX_VALUE, FLAT),
            new Scenario("nan-inputs", 1, Double.NaN, Float.NaN, (x, z) -> Double.NaN),
            new Scenario("infinite-inputs", -9176331, Double.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, (x, z) -> Double.NEGATIVE_INFINITY)
        );
        double[] ages = {-1, 0, .01, 24, 50, 56, 90, 104, 120, 150, 160, 240, 1200, 72000, Double.NaN, Double.POSITIVE_INFINITY};
        for (boolean low : new boolean[]{false, true}) for (Scenario c : cases) {
            scenarioCount++;
            StarryScene scene = new StarryScene(c.seed, c.radius, c.yaw, low);
            StarryScene.Frame first = scene.update(0, 0, c.ground);
            float[][] storage = {first.solid.vertices, first.alpha.vertices, first.additive.vertices};
            for (double age : ages) {
                StarryScene.Frame f = scene.update(age, 0, c.ground);
                Stats s = inspect(f, low, c.name + " age=" + age);
                need(f == first && f.solid.vertices == storage[0] && f.alpha.vertices == storage[1]
                    && f.additive.vertices == storage[2], "Persistent frame/buffers: " + c.name);
                if (age >= 160 && Double.isFinite(age)) need(s.alphaArea > 1e-5, "Sustained scene is nonempty: " + c.name);
            }
            need(totalVertices(scene.update(200, Double.NaN, c.ground)) == 0, "NaN exit fails closed: " + c.name);
            need(totalVertices(scene.update(200, 1, c.ground)) == 0, "Complete exit clears all passes: " + c.name);
            report("SCENE boundary name=%s quality=%s samples=%d finite/capacity/budget/reuse/invalidExit=pass", c.name, quality(low), ages.length);
        }
    }

    private static Stats inspect(StarryScene.Frame f, boolean low, String name) {
        boolean valid = Float.isFinite(f.enclosure) && f.enclosure >= 0 && f.enclosure <= 1
            && Float.isFinite(f.vignette) && f.vignette >= 0 && f.vignette <= 1
            && Float.isFinite(f.ducking) && f.ducking >= 0 && f.ducking <= 1;
        String bad = "atmosphere";
        int count = 0;
        long hash = 0xcbf29ce484222325L;
        double weightedArea = 0;
        outer: for (StarryScene.Mesh m : meshes(f)) {
            if (m.vertexCount < 0 || m.vertexCount % 3 != 0 || (long)m.vertexCount * STRIDE > m.vertices.length) {
                valid = false; bad = "triangle count/capacity"; break;
            }
            count += m.vertexCount;
            for (int p = 0; p < m.vertexCount * STRIDE; p++) {
                float v = m.vertices[p]; int lane = p % STRIDE;
                boolean normalized = lane >= 4 && (v < 0 || v > 1);
                // New directed brush tag: u=2+8*t is an unwrapped longitudinal coordinate.
                // Preserve [0,1] atlas/colour checks; do not reject the intentional brush tag.
                boolean invalidU = lane == 3 && !((v >= 0 && v <= 1) || (v >= 2 && v <= 18));
                if (!Float.isFinite(v) || normalized || invalidU || (lane < 3 && Math.abs(v) > 200)) {
                    valid = false; bad = "vertex=" + p / STRIDE + " lane=" + lane + " value=" + v; break outer;
                }
                if (lane < 3) hash = (hash ^ Float.floatToIntBits(v)) * 0x100000001b3L;
            }
            weightedArea += alphaArea(m);
        }
        need(valid, "Mesh invariants: " + name + " " + bad);
        need(f.particleCount >= 0 && f.particleCount < 2400, "Sprite cap: " + name + " " + f.particleCount);
        if (low) need(count < 40000, "Low-quality strict <40000 vertex budget: " + name + " " + count);
        peakVertices = Math.max(peakVertices, count);
        if (low) lowPeakVertices = Math.max(lowPeakVertices, count);
        peakSprites = Math.max(peakSprites, f.particleCount);
        return new Stats(count, f.particleCount, weightedArea, hash);
    }

    private static void determinismAndYaw() {
        for (boolean low : new boolean[]{false, true}) {
            scenarioCount++;
            StarryScene.Frame a = new StarryScene(31, 12, 0, low).update(240, 0, FLAT);
            StarryScene.Frame same = new StarryScene(31, 12, 0, low).update(240, 0, FLAT);
            StarryScene.Frame rotated = new StarryScene(31, 12, 90, low).update(240, 0, FLAT);
            StarryScene.Frame different = new StarryScene(32, 12, 0, low).update(240, 0, FLAT);
            StarryScene.Mesh[] am = meshes(a), sm = meshes(same), rm = meshes(rotated), dm = meshes(different);
            boolean equal = true, covariance = true, seedChanges = false;
            double maxYawError = 0;
            for (int j = 0; j < am.length; j++) {
                int used = am[j].vertexCount * STRIDE;
                equal &= am[j].vertexCount == sm[j].vertexCount
                    && Arrays.mismatch(am[j].vertices, 0, used, sm[j].vertices, 0, used) == -1;
                if (am[j].vertexCount != rm[j].vertexCount) { covariance = false; continue; }
                for (int p = 0; p < used; p += STRIDE) {
                    maxYawError = Math.max(maxYawError, Math.abs(rm[j].vertices[p] + am[j].vertices[p + 2]));
                    maxYawError = Math.max(maxYawError, Math.abs(rm[j].vertices[p + 2] - am[j].vertices[p]));
                    maxYawError = Math.max(maxYawError, Math.abs(rm[j].vertices[p + 1] - am[j].vertices[p + 1]));
                }
                seedChanges |= am[j].vertexCount != dm[j].vertexCount
                    || Arrays.mismatch(am[j].vertices, 0, used, dm[j].vertices, 0, Math.min(used, dm[j].vertexCount * STRIDE)) != -1;
            }
            need(equal, "Used vertex output must be deterministic, quality=" + quality(low));
            need(covariance && maxYawError < 5e-5, "Caster yaw covariance at sustained phase, error=" + maxYawError);
            need(seedChanges, "Seed influences scene details, quality=" + quality(low));
            report("SCENE deterministic quality=%s usedDataIdentical=true yaw90MaxError=%.5g seedChanges=true", quality(low), maxYawError);
        }
    }

    private static StarryScene.Frame component(String name, boolean low, int budget, double age, StarryScene.Ground ground) throws Exception {
        return component(name, low, budget, age, 0, ground);
    }

    private static StarryScene.Frame component(String name, boolean low, int budget, double age, double exit, StarryScene.Ground ground) throws Exception {
        StarryScene scene = new StarryScene(20261207, 12, 37, low);
        scene.setParticleBudget(budget);
        StarryScene.Frame f = scene.update(age, exit, ground);
        for (StarryScene.Mesh m : meshes(f)) m.vertexCount = 0;
        f.particleCount = 0;
        Method render = StarryScene.class.getDeclaredMethod(name);
        render.setAccessible(true);
        render.invoke(scene);
        return f;
    }

    private static void composition(boolean low, int budget) throws Exception {
        for (String name : new String[]{"paintedSky", "landscape", "starRiver"}) {
            scenarioCount++;
            StarryScene.Frame f = component(name, low, budget, 240, FLAT);
            inspect(f, low, name + " budget=" + budget);
            double[] sectors = angularArea(f, 0, 1.62, 0);
            double min = Arrays.stream(sectors).min().orElse(0), max = Arrays.stream(sectors).max().orElse(0);
            minimumSectorArea = Math.min(minimumSectorArea, min);
            // A nonzero vertex in a sector is insufficient. A real, non-degenerate projected patch
            // must exist in every direction; no uniformity requirement is imposed on composition.
            need(min > 1e-5, name + " missing projected area in a 15-degree direction: " + Arrays.toString(sectors));
            need(budget != 0 || f.particleCount == 0, "Component respects zero decorative-sprite budget: " + name);
            report("SCENE coverage quality=%s component=%s budget=%d directions=24 minAlphaSolidAngle=%.8g max=%.8g ratio=%.5g sectors=%s",
                quality(low), name, budget, min, max, min / max, rounded(sectors));
            topologyDiagnostics(f, quality(low) + "/" + name + "/budget=" + budget);
        }
    }

    private static void durationAndExit(boolean low) {
        scenarioCount++;
        StarryScene scene = new StarryScene(20261207, 12, 37, low);
        double peakArea = 0, minSustain = Double.POSITIVE_INFINITY, maxSustain = 0;
        double previous = 0, maxStep = 0; int worstTick = 0;
        long firstIdleHash = 0, laterIdleHash = 0;
        for (int tick = 0; tick <= 340; tick++) {
            Stats s = inspect(scene.update(tick, 0, FLAT), low, "timeline tick=" + tick);
            peakArea = Math.max(peakArea, s.alphaArea);
            double step = Math.abs(s.alphaArea - previous);
            if (step > maxStep) { maxStep = step; worstTick = tick; }
            previous = s.alphaArea;
            if (tick >= 160) { minSustain = Math.min(minSustain, s.alphaArea); maxSustain = Math.max(maxSustain, s.alphaArea); }
            if (tick == 160) firstIdleHash = s.positionHash;
            if (tick == 240) laterIdleHash = s.positionHash;
        }
        need(minSustain > 0 && minSustain > maxSustain * .60, "Sustained phase cannot lose most of the scene: " + quality(low));
        Stats late = inspect(scene.update(72000, 0, FLAT), low, "latest supported duration");
        need(late.alphaArea > minSustain * .4, "No age-overflow disappearance at 72000 ticks");
        // Hold age fixed so a moving/revealing scene cannot mask a broken explicit exit fade.
        double full = alphaArea(scene.update(240, 0, FLAT)), last = full;
        for (int step = 1; step <= 20; step++) {
            StarryScene.Frame f = scene.update(240, step / 20.0, FLAT);
            double area = alphaArea(f);
            need(area <= last + full * 1e-5, "Explicit exit opacity/area must not rebound at step " + step);
            last = area;
            if (step == 20) need(totalVertices(f) == 0 && f.enclosure == 0 && f.vignette == 0 && f.ducking == 0,
                "Complete exit must clear geometry and atmosphere");
        }
        need(last == 0, "No remaining weighted area after exit");
        report("SCENE timeline quality=%s ticks=0..340 late=72000 sustainAreaMinMax=%.5f/%.5f maxAreaStep=%.6f peakFraction=%.5f worstTick=%d geometryMoves=%s exitMonotonic=true",
            quality(low), minSustain, maxSustain, maxStep, maxStep / peakArea, worstTick, firstIdleHash != laterIdleHash);
        // LargeStep and geometryMoves are measurements: shader animation or intentional reveals
        // can explain either result. They are not allowed to silently become visual pass claims.
    }

    private static void layeredExit(boolean low) throws Exception {
        scenarioCount++;
        String[] names = {"starRiver", "landscape", "paintedSky", "groundBloom"};
        double[][] areas = new double[names.length][21];
        for (int part = 0; part < names.length; part++) {
            boolean monotonic = true;
            for (int step = 0; step <= 20; step++) {
                areas[part][step] = alphaArea(component(names[part], low, 2399, 240, step / 20.0, FLAT));
                if (step > 0) monotonic &= areas[part][step] <= areas[part][step - 1] + areas[part][0] * 1e-5;
            }
            need(areas[part][0] > 1e-5 && monotonic && areas[part][20] == 0,
                "Actual component exit must be monotonic and complete: " + names[part] + " quality=" + quality(low));
        }
        need(areas[0][14] == 0 && areas[1][14] > 0 && areas[2][14] > 0 && areas[3][14] > 0,
            "River exits before landscape, sky and ground");
        need(areas[1][18] == 0 && areas[2][18] > 0 && areas[3][18] > 0,
            "Landscape exits before sky and final ground pigment");
        for (int part = 0; part < names.length; part++) {
            double[] normalized = new double[21];
            for (int step = 0; step <= 20; step++) normalized[step] = areas[part][step] / areas[part][0];
            report("SCENE layeredExit quality=%s component=%s progressStep=0.05 normalizedActualArea=%s", quality(low), names[part], rounded(normalized));
        }
    }

    private static void adaptiveBudget(boolean low) {
        scenarioCount++;
        for (int budget : new int[]{0, 1, 200, 850, 1300, 2399}) {
            StarryScene scene = new StarryScene(719, 12, -103, low);
            scene.setParticleBudget(budget);
            Stats s = inspect(scene.update(240, 0, FLAT), low, "adaptive budget=" + budget);
            need(s.sprites <= budget, "Decorative-sprite budget=" + budget + " actual=" + s.sprites);
            need(s.alphaArea > 1e-5, "Core remains with adaptive budget=" + budget);
            report("SCENE adaptive quality=%s requestedSprites=%d emittedSprites=%d vertices=%d alphaArea=%.6f", quality(low), budget, s.sprites, s.vertices, s.alphaArea);
        }
    }

    private static void terrainSeams(boolean low) throws Exception {
        scenarioCount++;
        StarryScene.Ground slope = (x, z) -> x * .06 + z * .04;
        StarryScene.Frame f = component("groundBloom", low, 2399, 240, slope);
        inspect(f, low, "sloping paint");
        double minClearance = Double.POSITIVE_INFINITY, maxClearance = Double.NEGATIVE_INFINITY;
        for (StarryScene.Mesh m : meshes(f)) for (int p = 0; p < m.vertexCount * STRIDE; p += STRIDE) {
            double clearance = m.vertices[p + 1] - slope.height(m.vertices[p], m.vertices[p + 2]);
            minClearance = Math.min(minClearance, clearance); maxClearance = Math.max(maxClearance, clearance);
        }
        need(minClearance > -.005 && maxClearance < .30, "Ground paint follows the slope without a high floating sheet");
        f = component("groundBloom", low, 2399, 240, (x, z) -> x < 0 ? 0 : 4);
        double maxTriangleHeight = 0;
        for (StarryScene.Mesh m : meshes(f)) for (int p = 0; p < m.vertexCount * STRIDE; p += STRIDE * 3) {
            double min = Math.min(m.vertices[p + 1], Math.min(m.vertices[p + STRIDE + 1], m.vertices[p + STRIDE * 2 + 1]));
            double max = Math.max(m.vertices[p + 1], Math.max(m.vertices[p + STRIDE + 1], m.vertices[p + STRIDE * 2 + 1]));
            maxTriangleHeight = Math.max(maxTriangleHeight, max - min);
        }
        need(maxTriangleHeight < 1.25, "Ground paint bridges a four-block cliff: deltaY=" + maxTriangleHeight);
        report("SCENE terrain quality=%s slopeClearance=%.6f..%.6f cliffMaxTriangleDeltaY=%.6f", quality(low), minClearance, maxClearance, maxTriangleHeight);
    }

    private static void parallelCliffCurrents(boolean low) throws Exception {
        Method endpoint = StarryScene.class.getDeclaredMethod("groundEndpoint", int.class, double.class, double[].class);
        Method currents = StarryScene.class.getDeclaredMethod("groundCurrents");
        endpoint.setAccessible(true); currents.setAccessible(true);
        String[] labels = {"parallel-stream0", "parallel-stream2", "cross-stream0", "world-x", "world-diagonal", "world-z", "parallel-below-threshold", "parallel-above-threshold"};
        for (int test = 0; test < labels.length; test++) {
            scenarioCount++;
            int stream = test == 1 ? 2 : 0, segments = low ? 12 : 20;
            float yaw = test % 2 == 0 ? 0 : 37;
            StarryScene scene = new StarryScene(20261207, 12, yaw, low);
            scene.update(240, 0, FLAT);
            double[] a = new double[6], b = new double[6];
            endpoint.invoke(scene, stream, .5, a); endpoint.invoke(scene, stream, .5 + 1.0 / segments, b);
            double c = Math.cos(Math.toRadians(yaw)), s = Math.sin(Math.toRadians(yaw));
            double[][] corners = new double[4][2];
            for (int k = 0; k < 4; k++) {
                double[] source = k < 2 ? a : b; int side = k % 2 * 3;
                corners[k][0] = source[side] * c - source[side + 2] * s;
                corners[k][1] = source[side] * s + source[side + 2] * c;
            }
            double centreX = 0, centreZ = 0;
            for (double[] p : corners) { centreX += p[0] / 4; centreZ += p[1] / 4; }
            double nx = corners[1][0] - corners[0][0] + corners[3][0] - corners[2][0];
            double nz = corners[1][1] - corners[0][1] + corners[3][1] - corners[2][1];
            if (test == 2) { nx = corners[2][0] + corners[3][0] - corners[0][0] - corners[1][0]; nz = corners[2][1] + corners[3][1] - corners[0][1] - corners[1][1]; }
            if (test == 3) { nx = 1; nz = 0; }
            if (test == 4) { nx = 1; nz = 1; }
            if (test == 5) { nx = 0; nz = 1; }
            double norm = Math.hypot(nx, nz);
            final double normalX = nx / norm, normalZ = nz / norm, boundary = centreX * normalX + centreZ * normalZ;
            final double ledge = test == 6 ? .649 : test == 7 ? .651 : 4;
            StarryScene.Ground cliff = (x, z) -> x * normalX + z * normalZ > boundary ? ledge : 0;
            if (test == 0 || test == 1 || test >= 6) {
                boolean parallelStraddle = cliff.height(corners[0][0], corners[0][1]) == cliff.height(corners[2][0], corners[2][1])
                    && cliff.height(corners[1][0], corners[1][1]) == cliff.height(corners[3][0], corners[3][1])
                    && cliff.height(corners[0][0], corners[0][1]) != cliff.height(corners[1][0], corners[1][1]);
                need(parallelStraddle, "QA scenario must really straddle a parallel cliff: " + labels[test]);
            }
            StarryScene.Frame f = scene.update(240, 0, cliff);
            for (StarryScene.Mesh m : meshes(f)) m.vertexCount = 0;
            f.particleCount = 0;
            currents.invoke(scene);
            Stats stats = inspect(f, low, "ground current " + labels[test]);
            double maxDelta = 0;
            for (StarryScene.Mesh m : meshes(f)) for (int p = 0; p < m.vertexCount * STRIDE; p += STRIDE * 3) {
                double min = Math.min(m.vertices[p + 1], Math.min(m.vertices[p + STRIDE + 1], m.vertices[p + STRIDE * 2 + 1]));
                double max = Math.max(m.vertices[p + 1], Math.max(m.vertices[p + STRIDE + 1], m.vertices[p + STRIDE * 2 + 1]));
                maxDelta = Math.max(maxDelta, max - min);
            }
            need(stats.vertices > 0 && maxDelta < .6501, "Current stroke bridges a cliff across its width: " + labels[test] + " delta=" + maxDelta);
            if (test == 6) need(maxDelta > .648, "Below-threshold cliff fixture must exercise an accepted sloping segment");
            report("SCENE groundCurrents quality=%s cliff=%s yaw=%.0f ledge=%.3f vertices=%d maxTriangleDeltaY=%.6f", quality(low), labels[test], yaw, ledge, stats.vertices, maxDelta);
        }
    }

    private static void centralViewDiagnostics(boolean low) {
        // Ray/triangle tests operate on geometry alpha. Texture alpha and pigment-shader discard
        // can only lower ordinary alpha coverage, so these are explicitly conservative bounds.
        for (double radius : new double[]{4, 12, 40}) {
            scenarioCount++;
            StarryScene.Frame f = new StarryScene(20261207, radius, 37, low).update(240, 0, FLAT);
            for (double offset : new double[]{0, .35, .65}) {
                List<Double> opacities = new ArrayList<>();
                double additiveMax = 0, nearest = Double.POSITIVE_INFINITY;
                int maxLayers = 0, highOpacity = 0;
                for (int yaw = 0; yaw < DIRECTIONS; yaw++) for (int ray = 0; ray < 5; ray++) {
                    double az = yaw * TAU / DIRECTIONS + (ray - 2) * .029 + .00017;
                    double elevation = (ray % 3 - 1) * .031 + .00011;
                    double dx = Math.sin(az) * Math.cos(elevation), dy = Math.sin(elevation), dz = Math.cos(az) * Math.cos(elevation);
                    RayStats result = raycast(f, radius * offset, 1.62, radius * offset * .21, dx, dy, dz);
                    opacities.add(result.opacityUpperBound);
                    if (result.opacityUpperBound > .95) highOpacity++;
                    additiveMax = Math.max(additiveMax, result.additiveAlpha);
                    maxLayers = Math.max(maxLayers, result.alphaLayers);
                    nearest = Math.min(nearest, result.nearestAlpha);
                }
                opacities.sort(Double::compare);
                report("DIAGNOSTIC centralView quality=%s radius=%.0f eyeOffsetRadius=%.2f rays=120 alphaUpperBoundP50=%.5f p95=%.5f max=%.5f raysOver95Percent=%d maxAlphaLayers=%d additiveAlphaMax=%.5f nearestAlpha=%.5f (atlas/shader/terrain visibility excluded; no art assertion)",
                    quality(low), radius, offset, opacities.get(60), opacities.get(114), opacities.get(119), highOpacity, maxLayers, additiveMax, nearest);
            }
        }
    }

    private static RayStats raycast(StarryScene.Frame f, double ox, double oy, double oz, double dx, double dy, double dz) {
        double transmittance = 1, additive = 0, nearest = Double.POSITIVE_INFINITY;
        int layers = 0;
        StarryScene.Mesh[] passes = meshes(f);
        for (int pass = 0; pass < passes.length; pass++) {
            StarryScene.Mesh m = passes[pass]; float[] v = m.vertices;
            for (int p = 0; p < m.vertexCount * STRIDE; p += STRIDE * 3) {
                int b = p + STRIDE, c = p + STRIDE * 2;
                double e1x = v[b] - v[p], e1y = v[b + 1] - v[p + 1], e1z = v[b + 2] - v[p + 2];
                double e2x = v[c] - v[p], e2y = v[c + 1] - v[p + 1], e2z = v[c + 2] - v[p + 2];
                double px = dy * e2z - dz * e2y, py = dz * e2x - dx * e2z, pz = dx * e2y - dy * e2x;
                double det = e1x * px + e1y * py + e1z * pz;
                if (Math.abs(det) < 1e-10) continue;
                double tx = ox - v[p], ty = oy - v[p + 1], tz = oz - v[p + 2];
                double u = (tx * px + ty * py + tz * pz) / det;
                if (u < 0 || u > 1) continue;
                double qx = ty * e1z - tz * e1y, qy = tz * e1x - tx * e1z, qz = tx * e1y - ty * e1x;
                double w = (dx * qx + dy * qy + dz * qz) / det;
                if (w < 0 || u + w > 1) continue;
                double depth = (e2x * qx + e2y * qy + e2z * qz) / det;
                if (depth < .08) continue;
                double alpha = v[p + 8] * (1 - u - w) + v[b + 8] * u + v[c + 8] * w;
                if (alpha < .002) continue;
                if (pass == StarryScene.ADDITIVE) additive += alpha;
                else { transmittance *= 1 - alpha; layers++; nearest = Math.min(nearest, depth); }
            }
        }
        return new RayStats(1 - transmittance, additive, layers, nearest);
    }

    private static double[] angularArea(StarryScene.Frame f, double ox, double oy, double oz) {
        double[] bins = new double[DIRECTIONS];
        for (StarryScene.Mesh m : meshes(f)) {
            float[] v = m.vertices;
            for (int p = 0; p < m.vertexCount * STRIDE; p += STRIDE * 3) {
                int b = p + STRIDE, c = p + STRIDE * 2;
                double alpha = (v[p + 8] + v[b + 8] + v[c + 8]) / 3;
                if (alpha < .01) continue;
                double ax = v[p] - ox, ay = v[p + 1] - oy, az = v[p + 2] - oz;
                double bx = v[b] - ox, by = v[b + 1] - oy, bz = v[b + 2] - oz;
                double cx = v[c] - ox, cy = v[c + 1] - oy, cz = v[c + 2] - oz;
                double al = Math.sqrt(ax * ax + ay * ay + az * az), bl = Math.sqrt(bx * bx + by * by + bz * bz), cl = Math.sqrt(cx * cx + cy * cy + cz * cz);
                if (Math.min(al, Math.min(bl, cl)) < 1e-6) continue;
                double det = ax * (by * cz - bz * cy) + ay * (bz * cx - bx * cz) + az * (bx * cy - by * cx);
                double denominator = al * bl * cl + (ax * bx + ay * by + az * bz) * cl
                    + (bx * cx + by * cy + bz * cz) * al + (cx * ax + cy * ay + cz * az) * bl;
                double solidAngle = 2 * Math.atan2(Math.abs(det), denominator);
                double centre = Math.atan2(ax / al + bx / bl + cx / cl, az / al + bz / bl + cz / cl);
                int bin = Math.floorMod((int)Math.floor((centre + Math.PI) / TAU * DIRECTIONS), DIRECTIONS);
                bins[bin] += solidAngle * alpha;
            }
        }
        return bins;
    }

    private static void topologyDiagnostics(StarryScene.Frame f, String label) {
        Map<EdgeKey, Integer> counts = new HashMap<>();
        int degenerates = 0;
        for (StarryScene.Mesh m : meshes(f)) for (int p = 0; p < m.vertexCount * STRIDE; p += STRIDE * 3) {
            Position[] triangle = {Position.read(m.vertices, p), Position.read(m.vertices, p + STRIDE), Position.read(m.vertices, p + STRIDE * 2)};
            if (triangle[0].equals(triangle[1]) || triangle[1].equals(triangle[2]) || triangle[2].equals(triangle[0])) degenerates++;
            for (int e = 0; e < 3; e++) {
                Position a = triangle[e], b = triangle[(e + 1) % 3];
                if (a.equals(b)) continue;
                EdgeKey key = a.compareTo(b) < 0 ? new EdgeKey(a, b) : new EdgeKey(b, a);
                counts.merge(key, 1, Integer::sum);
            }
        }
        long shared = counts.values().stream().filter(n -> n == 2).count();
        long boundary = counts.values().stream().filter(n -> n == 1).count();
        long overlap = counts.values().stream().filter(n -> n > 2).count();
        report("DIAGNOSTIC topology component=%s bitExactSharedEdges=%d boundaryEdges=%d multiUseEdges=%d collapsedTriangles=%d (intentional open strokes/overlaps allowed; no blanket manifold claim)", label, shared, boundary, overlap, degenerates);
    }

    private static Method skyHook(String name, Class<?>... types) throws Exception {
        Method hook = Class.forName("com.immortaladdon.vangogh.vfx.StarrySky").getDeclaredMethod(name, types);
        hook.setAccessible(true); return hook;
    }

    private static void closedCurveContract() throws Exception {
        // These hooks call the current StarrySky endpoint used by stroke(). Scene's old private
        // path/ribbon methods are deliberately not used: they may survive only as dead code.
        Method endpoint = skyHook("riverEndpoint", StarryScene.class, int.class, double.class, double.class, double[].class);
        Method point = skyHook("riverPoint", StarryScene.class, int.class, double.class, double[].class);
        Method light = skyHook("riverLight", double.class);
        for (boolean low : new boolean[]{false, true}) for (double radius : new double[]{4, 12, 40}) {
            scenarioCount++;
            boolean exactLoop = true, finite = true;
            double maxSectionError = 0, minimumWidth = Double.POSITIVE_INFINITY, minHeight = Double.POSITIVE_INFINITY, maxHeight = Double.NEGATIVE_INFINITY;
            for (double age : new double[]{240, 72000}) {
                StarryScene scene = new StarryScene(20261207, radius, 37, low); scene.update(age, 0, FLAT);
                for (int id = -1; id <= (low ? 3 : 5); id++) {
                    double[] a = new double[6], b = new double[6];
                    endpoint.invoke(null, scene, id, 0.0, radius * .02, a);
                    endpoint.invoke(null, scene, id, 1.0, radius * .02, b);
                    exactLoop &= Arrays.equals(a, b);
                    for (double split : new double[]{0, 1 / 3.0, 2 / 3.0, 1}) {
                        endpoint.invoke(null, scene, id, split, radius * .02, a);
                        endpoint.invoke(null, scene, id, Math.nextUp(split), radius * .02, b);
                        for (int axis = 0; axis < 6; axis++) maxSectionError = Math.max(maxSectionError, Math.abs(a[axis] - b[axis]));
                    }
                    for (int k = 0; k <= 48; k++) {
                        endpoint.invoke(null, scene, id, k / 48.0, radius * .02, a);
                        for (double value : a) finite &= Double.isFinite(value);
                        minimumWidth = Math.min(minimumWidth, Math.sqrt(a[3] * a[3] + a[4] * a[4] + a[5] * a[5]));
                        minHeight = Math.min(minHeight, a[1]); maxHeight = Math.max(maxHeight, a[1]);
                    }
                }
            }
            need(exactLoop, "Current Sky river 0/1 position and width must be bit-identical: " + quality(low) + " radius=" + radius);
            need(finite && minimumWidth > radius * 1e-4, "Current river endpoint frame is finite and noncollapsed");
            need(maxSectionError < 1e-8, "Current river split endpoint/width discontinuity=" + maxSectionError);
            need(maxHeight - minHeight > radius * .05, "Current river has actual vertical structure");
            report("SCENE riverCurve quality=%s radius=%.0f strands=%d ages=240/72000 exactLoop=true sectionMaxError=%.6g minWidth=%.5f heightRange=%.5f",
                quality(low), radius, low ? 5 : 7, maxSectionError, minimumWidth, maxHeight - minHeight);
        }
        scenarioCount++;
        StarryScene scene = new StarryScene(20261207, 12, 0, false); scene.update(160, 0, FLAT);
        double strongest = -1, weakest = 2, brightestT = 0;
        for (int k = 0; k < 512; k++) {
            double t = k / 512.0, v = ((Number)light.invoke(null, t)).doubleValue();
            if (v > strongest) { strongest = v; brightestT = t; }
            weakest = Math.min(weakest, v);
        }
        double[] peak = new double[3]; point.invoke(null, scene, 0, brightestT, peak);
        double peakAzimuth = Math.atan2(peak[0], peak[2]);
        need(Math.abs(peakAzimuth) < Math.PI / 2, "River's main light peak is behind the cast-facing hemisphere, actualAzimuth=" + peakAzimuth);
        need(weakest > 0 && strongest / weakest > 1.5, "River keeps a low continuous connection with unequal light pools");
        need(Math.abs(((Number)light.invoke(null, 0.0)).doubleValue() - ((Number)light.invoke(null, 1.0)).doubleValue()) < 1e-10,
            "River material light closes at t=0/1");
        // Measure winding about the actual main centerline, rather than assuming a sine formula.
        double previous = 0, winding = 0, minCoil = Double.POSITIVE_INFINITY;
        for (int k = 0; k <= 96; k++) {
            double[] axis = new double[3], coil = new double[3]; double t = k / 96.0;
            point.invoke(null, scene, 0, t, axis); point.invoke(null, scene, 1, t, coil);
            double radial = Math.hypot(coil[0], coil[2]) - Math.hypot(axis[0], axis[2]), vertical = coil[1] - axis[1];
            minCoil = Math.min(minCoil, Math.hypot(radial, vertical));
            double angle = Math.atan2(vertical, radial);
            if (k > 0) { double delta = angle - previous; while (delta > Math.PI) delta -= TAU; while (delta < -Math.PI) delta += TAU; winding += delta; }
            previous = angle;
        }
        need(minCoil > .001 && Math.abs(winding / TAU) >= 1, "River strand must wind in radial/height space, not be a flat duplicate");
        report("SCENE riverComposition actualPeakAzimuthDegrees=%.4f minMaxLight=%.6f/%.6f strand1Turns=%.5f minCrossSectionRadius=%.5f", Math.toDegrees(peakAzimuth), weakest, strongest, winding / TAU, minCoil);
    }

    private static void closedHouseWalls(boolean low) throws Exception {
        scenarioCount++;
        Class<?> type = Class.forName("com.immortaladdon.vangogh.vfx.StarryLandscape");
        var constructor = type.getDeclaredConstructor(); constructor.setAccessible(true); Object painter = constructor.newInstance();
        Method house = type.getDeclaredMethod("house", StarryScene.class, double.class, double.class, double.class,
            double.class, double.class, double.class, int.class, boolean.class);
        house.setAccessible(true);
        double smallestExitOpacity = 1;
        for (int id = 0; id < 16; id++) {
            StarryScene scene = new StarryScene(20261207 + id, 12, 0, low);
            StarryScene.Frame f = scene.update(240, 0, FLAT);
            for (StarryScene.Mesh m : meshes(f)) m.vertexCount = 0;
            f.particleCount = 0;
            house.invoke(painter, scene, 0.0, 12.0, 0.0, 1.2, 1.8, 1.0, id, false);
            boolean enclosed = true;
            for (int direction = 0; direction < 16; direction++) {
                double angle = (direction + .17) * TAU / 16;
                // The point is inside the body. A missing side leaves at least some horizontal
                // outward rays with no intersection; the far opposite wall cannot hide the hole.
                RayStats hit = raycast(f, 0, 1.8 * .45, 12, Math.sin(angle), 0, Math.cos(angle));
                enclosed &= Double.isFinite(hit.nearestAlpha) && hit.opacityUpperBound > .20;
                smallestExitOpacity = Math.min(smallestExitOpacity, hit.opacityUpperBound);
            }
            need(enclosed, "Current shallow house has an open lateral wall: quality=" + quality(low) + " seed/id=" + id);
        }
        report("SCENE houseWalls quality=%s randomizedHouses=16 outwardDirections=16 minExitAlphaUpperBound=%.5f closedAtBodyHeight=true", quality(low), smallestExitOpacity);
    }

    private static void zenithMaterial(boolean low) throws Exception {
        scenarioCount++;
        StarryScene scene = new StarryScene(20261207, 12, 0, low);
        StarryScene.Frame f = scene.update(240, 0, FLAT);
        for (StarryScene.Mesh m : meshes(f)) m.vertexCount = 0;
        Method underpaint = skyHook("underpaint", StarryScene.class, double.class);
        underpaint.invoke(null, scene, 1.0);
        double top = -Double.MAX_VALUE;
        for (int p = 0; p < f.alpha.vertexCount * STRIDE; p += STRIDE) top = Math.max(top, f.alpha.vertices[p + 1]);
        double[] min = {1, 1, 1, 1}, max = {0, 0, 0, 0}; int poles = 0;
        for (int p = 0; p < f.alpha.vertexCount * STRIDE; p += STRIDE) {
            if (Math.abs(f.alpha.vertices[p + 1] - top) > 1e-5) continue;
            poles++;
            for (int c = 0; c < 4; c++) { min[c] = Math.min(min[c], f.alpha.vertices[p + 5 + c]); max[c] = Math.max(max[c], f.alpha.vertices[p + 5 + c]); }
        }
        double poleSpread = 0; for (int c = 0; c < 4; c++) poleSpread = Math.max(poleSpread, max[c] - min[c]);
        need(poles >= 24 && poleSpread < 1e-6, "Dome's shared zenith must have identical RGBA, spread=" + poleSpread);
        // Probe the actual material helper at 85 degrees as well as the exact pole. This does
        // not add geometry or invent an alternate pigment function.
        Method paint = skyHook("paintSkyVertex", StarryScene.class, int.class, double.class, double.class, double.class);
        Arrays.fill(min, 1); Arrays.fill(max, 0);
        for (int i = 0; i < 24; i++) {
            paint.invoke(null, scene, 0, i * TAU / 24, Math.toRadians(85), 1.0);
            for (int c = 0; c < 4; c++) { min[c] = Math.min(min[c], f.alpha.vertices[5 + c]); max[c] = Math.max(max[c], f.alpha.vertices[5 + c]); }
        }
        double nearPoleSpread = 0; for (int c = 0; c < 4; c++) nearPoleSpread = Math.max(nearPoleSpread, max[c] - min[c]);
        need(nearPoleSpread < .05, "Near-zenith azimuth colour/alpha fails to converge, spread=" + nearPoleSpread);
        report("SCENE zenith quality=%s sharedPoleSamples=%d poleMaxRgbaSpread=%.6g material85DegreeSpread=%.6g", quality(low), poles, poleSpread, nearPoleSpread);
    }

    private static double alphaArea(StarryScene.Frame f) {
        double area = 0; for (StarryScene.Mesh m : meshes(f)) area += alphaArea(m); return area;
    }
    private static double alphaArea(StarryScene.Mesh m) {
        double total = 0; float[] v = m.vertices;
        for (int p = 0; p < m.vertexCount * STRIDE; p += STRIDE * 3) {
            int b = p + STRIDE, c = p + STRIDE * 2;
            double x = v[b] - v[p], y = v[b + 1] - v[p + 1], z = v[b + 2] - v[p + 2];
            double u = v[c] - v[p], w = v[c + 1] - v[p + 1], q = v[c + 2] - v[p + 2];
            double nx = y * q - z * w, ny = z * u - x * q, nz = x * w - y * u;
            total += Math.sqrt(nx * nx + ny * ny + nz * nz) * (v[p + 8] + v[b + 8] + v[c + 8]) / 6;
        }
        return total;
    }
    private static StarryScene.Mesh[] meshes(StarryScene.Frame f) { return new StarryScene.Mesh[]{f.solid, f.alpha, f.additive}; }
    private static int totalVertices(StarryScene.Frame f) { return f.solid.vertexCount + f.alpha.vertexCount + f.additive.vertexCount; }
    private static String quality(boolean low) { return low ? "low" : "standard"; }
    private static double smooth(double n) { return n * n * (3 - 2 * n); }
    private static String rounded(double[] values) {
        StringBuilder text = new StringBuilder("[");
        for (int i = 0; i < values.length; i++) { if (i > 0) text.append(','); text.append(String.format(Locale.ROOT, "%.6g", values[i])); }
        return text.append(']').toString();
    }
}
