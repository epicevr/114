package com.immortaladdon.vangogh;

import com.immortaladdon.orderguard.content.ContentCategory;
import com.immortaladdon.orderguard.content.ContentChangeService;
import com.immortaladdon.orderguard.content.ContentManagementCapabilities;
import com.immortaladdon.orderguard.content.ContentOwners;
import com.immortaladdon.orderguard.content.DcrAccess;
import com.immortaladdon.stellaraxis.dcr.DcrBus;
import com.immortaladdon.stellaraxis.dcr.DcrProfessionSwitch;
import com.tearhpi.immortal.unknownarea.UnknownAreaManager;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import net.minecraft.world.level.Level;

/** Actual released manager and DCR classes with an offline server shell and temporary save data. */
public final class VgOrderGuardCheck {
    private static final String PAINTER = "STARRY_PAINTER";
    private static int checks;

    public static void main(String[] args) throws Exception {
        if (args[0].equals("absent")) {
            check(!VgOrderGuard.supportsEvents(PAINTER), "Optional manager is absent");
            expect(0, true, true);
        } else if (args[0].equals("no-backend")) {
            DcrAccess.serverStarted(null);
            check(!DcrAccess.available(), "Missing DCR backend cannot accept management requests");
            expect(0, true, true);
        } else {
            // Skip Forge mod discovery in the offline JVM, but use the installed leader's real body format.
            DcrBus.own("stellaraxis");
            setLeader("leader", "stellaraxis");
            setLeader("elected", true);
            Path data = Files.createTempDirectory(Path.of(args[1]), "dcr-saved-data-");
            var fixture = new VgServerFixture(data);
            var playerId = UUID.randomUUID();
            var player = fixture.player(playerId);
            check(!VgStats.isNight(fixture.level), "Rhone inactive during daylight");
            fixture.dayTime = 18000;
            check(VgStats.isNight(fixture.level), "Rhone follows world day time independently of elapsed ticks");
            fixture.dayTime = 6000;
            fixture.dimension(UnknownAreaManager.UNKNOWN_AREA);
            check(VgStats.isNight(fixture.level), "Rhone honors the core night lock");
            fixture.dimension(Level.f_46428_);
            fixture.tickCount(20000);
            check(VgStacks.beginDetonationCooldown(player, 30), "First detonation allowed");
            fixture.tickCount(20029);
            check(!VgStacks.beginDetonationCooldown(player, 30), "Cooldown blocks before expiration");
            fixture.tickCount(20030);
            check(VgStacks.beginDetonationCooldown(player, 30), "Cooldown expires after 30 ticks");
            DcrAccess.serverStarting(fixture.server);
            DcrProfessionSwitch.load(fixture.server);
            DcrAccess.serverStarted(fixture.server);
            check(DcrAccess.available(), "Installed DCR backend resolves");
            check(ContentOwners.supported(PAINTER, ContentCategory.EVENT), "Management EVENT capability");
            check(!ContentOwners.supported(PAINTER, ContentCategory.WEAPON), "No independent weapon pool");
            check(ContentOwners.noWeapons(PAINTER), "Manager shows no independent weapons");
            check(!ContentOwners.supported("UNKNOWN_OTHER_DLC", ContentCategory.EVENT), "Other DLCs unchanged");
            check(!ContentOwners.noWeapons("UNKNOWN_OTHER_DLC"), "Other DLC labels unchanged");

            var commands = DcrAccess.commands(fixture.server);
            var change = new ContentChangeService(DcrAccess.queries(fixture.server), commands, ignored -> { },
                    ContentManagementCapabilities::disabledReason);
            commands.apply("STELLAR_AXIS", ContentCategory.EVENT, false);
            var actor = new ContentChangeService.Actor(true, true, Set.of(PAINTER));
            expect(0, true, true);
            var blue = fixture.seedDomain(false);
            var yellow = fixture.seedDomain(true);
            request(change, actor, ContentCategory.TALENT, false, true);
            expect(1, true, false);
            fixture.applySwitches();
            check(VgDomain.active().size() == 2, "Talent-only pause keeps blue and yellow domains");
            request(change, actor, ContentCategory.EVENT, false, true);
            expect(3, false, false);
            check(!new VgSkill().cast(null, 1) && !VgPassive.detonate(null, null), "Blocked entry points reject before gameplay");
            fixture.tick();
            check(VgDomain.active().isEmpty() && blue.visualStopped && yellow.visualStopped,
                    "EVENT pause closes both active domains and generates terminal state");
            request(change, actor, ContentCategory.EVENT, true, true);
            expect(1, true, false);
            fixture.tick();
            check(VgDomain.active().isEmpty(), "Reopening events does not resurrect old domains");
            request(change, actor, ContentCategory.ALL, false, true);
            expect(7, false, false);
            request(change, actor, ContentCategory.ALL, true, true);
            expect(0, true, true);
            request(change, actor, ContentCategory.WEAPON, false, false);
            request(change, new ContentChangeService.Actor(true, false, Set.of(PAINTER)), ContentCategory.EVENT, false, false);
            expect(0, true, true);
            check(DcrAccess.state().disabled("STELLAR_AXIS", ContentCategory.EVENT), "Other profession's DCR state intact");

            request(change, actor, ContentCategory.ALL, false, true);
            expect(7, false, false);
            fixture.storage.m_78151_();
            check(Files.isRegularFile(data.resolve("immortal_dlc_switch.dat")), "Uses the real DCR save key");
            DcrAccess.serverStopped(fixture.server);
            var other = new VgServerFixture(Files.createTempDirectory(Path.of(args[1]), "dcr-empty-data-"));
            check(VgStacks.beginDetonationCooldown(other.player(playerId), 30),
                    "Same player's cooldown does not carry to a new world");
            DcrAccess.serverStarting(other.server);
            DcrProfessionSwitch.load(other.server);
            DcrAccess.serverStarted(other.server);
            expect(0, true, true);
            DcrAccess.serverStopped(other.server);
            var reload = new VgServerFixture(data);
            DcrAccess.serverStarting(reload.server);
            DcrProfessionSwitch.load(reload.server);
            DcrAccess.serverStarted(reload.server);
            expect(7, false, false);
        }
        System.out.println("PASS " + args[0] + " OrderGuard; " + checks + " assertions");
    }

    private static void request(ContentChangeService service, ContentChangeService.Actor actor, ContentCategory kind,
                                boolean enabled, boolean success) {
        var outcome = service.change(actor, new ContentChangeService.Request(PAINTER, kind, enabled));
        check(outcome.success() == success, kind + " " + enabled + ": " + outcome.message());
    }

    private static void setLeader(String name, Object value) throws ReflectiveOperationException {
        Field field = DcrBus.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(null, value);
    }

    private static void expect(int mask, boolean events, boolean talents) {
        check(VgOrderGuard.mask() == mask, "Painter reads expected DCR mask " + mask);
        check(VgOrderGuard.eventsEnabled() == events, "Runtime event gate for mask " + mask);
        check(VgOrderGuard.talentsEnabled() == talents, "Runtime talent gate for mask " + mask);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
