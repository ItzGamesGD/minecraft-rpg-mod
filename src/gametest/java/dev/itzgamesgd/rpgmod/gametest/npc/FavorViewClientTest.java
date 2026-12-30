package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.client.ui.RpgButton;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.quest.RequestsView;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Decision 0085: the favors from the word that asks for one to the word that pays for it, done in a new world by a player who
 * goes up to everybody and everything and right-clicks. Opt-in with {@code -Drpgmod.favorview=true}, and with
 * {@code -Drpgmod.favorview.part=old_promise} for one of them.
 */
public final class FavorViewClientTest implements FabricClientGameTest {
    /** A step that is a fight, which is not fought here. */
    private static final String FIGHT = "";
    /** Instead of a stage: once all of the story there is so far has been told. */
    private static final String OVER = "";

    /**
     * @param from  the stage of the story somebody asks for it in
     * @param steps whom to talk with, a file and a name in it, and what to look into, only a file
     */
    private record Favor(String id, String from, List<String> steps) {
    }

    private static final List<Favor> FAVORS = List.of(
            new Favor("hide_and_seek", "undercroft.smith", List.of("lost_children/mother", "lost_children/elf", "lost_children/dwarf", "lost_children/demon", "lost_children/mother")),
            new Favor("withered_flowers", "merchant_road.ask", List.of("forest_village/herbalist", "withered_first", "withered_second", "flower_alive", "forest_village/herbalist")),
            new Favor("old_promise", "stone_buyer.pay", List.of("imperial_capital/guest_1", "old_stele", "old_chisel", "imperial_capital/apprentice", "imperial_capital/guest_1")),
            new Favor("hunters_bow", "breakthrough.highest", List.of("hunters_hurt/hunter", FIGHT, "bow_lost", "hunters_hurt/hunter")),
            new Favor("buried_seeds", OVER, List.of("farm_family/farmer", FIGHT, "seed_jar", "farm_family/farmer")),
            new Favor("quiet_orc", OVER, List.of("mine_retaken/youngest", "orc_drawing", "mine_retaken/youngest")));

    private ClientGameTestContext context;
    private TestDedicatedServerContext server;
    private TestDedicatedServerConnection connection;
    private StoryPlay play;
    private int shot = 1;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.favorview")) {
            System.out.println("RPG_FAVORVIEW_SKIPPED (set -Drpgmod.favorview=true to run)");
            return;
        }
        String only = System.getProperty("rpgmod.favorview.part", "");
        this.context = context;
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "peaceful"); TestDedicatedServerConnection joined = started.connect()) {
            server = started;
            connection = joined;
            context.waitFor(c -> c.player != null && c.level != null);
            server.runOnServer(s -> {
                for (String command : List.of("time set 4000", "weather clear", "execute as @a run rpgmod class choose swordsman", "rpgmod level set @a 9")) RpgWorldView.command(s, command);
            });
            play = new StoryPlay(context, server, this::picture);
            for (Favor favor : FAVORS) if (only.isEmpty() || only.equals(favor.id)) all(favor);
            System.out.println("RPG_FAVORVIEW_COMPLETE");
        }
    }

    private void all(Favor favor) {
        server.runOnServer(s -> {
            if (favor.from.equals(OVER)) QuestSkips.over(RpgWorldView.player(s));
            else QuestSkips.to(RpgWorldView.player(s), favor.from);
        });
        for (int i = 0; i < favor.steps.size(); i++) {
            String step = favor.steps.get(i), name = favor.id + "-" + (i + 1), before = goal();
            if (step.equals(FIGHT)) server.runOnServer(s -> RpgWorldView.command(s, "rpgmod request finish " + RpgWorldView.player(s).getScoreboardName()));
            else {
                goUpTo(step);
                context.getInput().pressKey(options -> options.keyUse);
                if (step.contains("/")) {
                    context.waitTicks(20);
                    if (context.computeOnClient(c -> c.gui.screen() == null)) {
                        picture(name + "-no-answer");
                        throw new AssertionError(step + " does not answer a click that meets " + context.computeOnClient(c -> c.hitResult instanceof EntityHitResult hit ? hit.getEntity() + "" : c.hitResult instanceof BlockHitResult hit ? c.level.getBlockState(hit.getBlockPos()) + " at " + hit.getBlockPos() : "nothing"));
                    }
                    talk(name);
                }
                else {
                    context.waitTicks(40);
                    picture(name + "-found");
                    // And the thing itself, without the band and the cards before it.
                    context.getInput().pressKey(options -> options.keyToggleGui);
                    context.waitTicks(4);
                    picture(name + "-itself");
                    context.getInput().pressKey(options -> options.keyToggleGui);
                }
            }
            until(name + " is done", () -> !goal().equals(before));
            System.out.println("RPG_FAVORVIEW " + name + " " + step + " done, next " + goal());
        }
        if (!goal().isEmpty()) throw new AssertionError(favor.id + " is not over: " + goal());
        context.waitTicks(40);
        picture(favor.id + "-paid");
    }

    /** Everything they have to say, and whatever they ask for is promised. */
    private void talk(String name) {
        play.hear(name);
        String offer = context.computeOnClient(c -> c.gui.screen().children().stream().filter(RpgButton.class::isInstance).map(button -> ((RpgButton) button).getMessage())
                .filter(text -> text.getContents() instanceof TranslatableContents says && says.getKey().endsWith(".offer")).map(Component::getString).findFirst().orElse(""));
        if (!offer.isEmpty()) {
            ScreenClicks.click(context, offer);
            context.waitTicks(60);
            picture(name + "-agreed");
        }
        play.close();
    }

    /** What the player is to do now, by its key. Nothing if they are at no request. */
    private String goal() {
        return server.computeOnServer(s -> QuestModule.quests().requests().view(RpgWorldView.player(s)).offers().stream().filter(RequestsView.Entry::taken).findFirst()
                .map(entry -> ((TranslatableContents) entry.goal().getContents()).getKey()).orElse(""));
    }

    // ---- to whoever or whatever is next

    /** With the back turned, so that whoever only comes unseen can, and then before them. */
    private void goUpTo(String what) {
        BlockPos about = server.computeOnServer(s -> column(RpgWorldView.player(s), what));
        RpgWorldView.go(server, connection, about.offset(0, 0, 8), 0, 0, 8);
        until(what + " is there", () -> server.computeOnServer(s -> found(RpgWorldView.player(s), what) != null));
        server.runOnServer(s -> before(RpgWorldView.player(s), found(RpgWorldView.player(s), what)));
        connection.waitForClientboundPackets();
        connection.waitForChunksRender(false, RpgWorldView.CHUNK_TIMEOUT);
        context.waitTicks(20);
    }

    private static BlockPos column(ServerPlayer player, String what) {
        return (what.contains("/") ? NpcModule.sights().column(player, what).or(() -> NpcModule.townsfolk().column(player, what)) : NpcModule.sights().where(player, what)).orElseThrow();
    }

    private static Entity found(ServerPlayer player, String what) {
        if (what.contains("/")) return NpcModule.sights().beside(player, what).or(() -> NpcModule.townsfolk().beside(player, what)).orElse(null);
        return player.level().getEntitiesOfClass(Interaction.class, new AABB(column(player, what)).inflate(3, 16, 3), touch -> touch.broadcastToPlayer(player)).stream().findFirst().orElse(null);
    }

    /** Within reach, rather from the front, where one can stand and there is nothing in between but plants. */
    private static void before(ServerPlayer player, Entity who) {
        ServerLevel level = player.level();
        Vec3 aim = who.position().add(0, who.getBbHeight() * (who instanceof Interaction ? 0.5 : 0.65), 0);
        for (double far : new double[] {2.2, 1.7}) for (int turn = 0; turn < 24; turn++) {
            Vec3 way = Vec3.directionFromRotation(0, who.getYRot() + (turn % 2 == 0 ? turn : -turn - 1) * 7.5F).scale(far);
            for (double up = 1.5; up >= -1.5; up -= 0.0625) {
                Vec3 at = who.position().add(way).add(0, up, 0);
                AABB there = player.getDimensions(Pose.STANDING).makeBoundingBox(at);
                if (!level.noCollision(player, there) || level.noCollision(player, there.move(0, -0.07, 0))) continue;
                Vec3 eyes = at.add(0, player.getEyeHeight(Pose.STANDING), 0), look = aim.subtract(eyes);
                if (!meets(player, eyes, aim, who)) break;
                player.teleportTo(level, at.x, at.y, at.z, Set.of(), (float) Math.toDegrees(Math.atan2(-look.x, look.z)), (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())), true);
                return;
            }
        }
        throw new AssertionError("no room before " + who);
    }

    /** Whether a click from there ends at them, and one that is a little off too. Plants are not in its way. */
    private static boolean meets(ServerPlayer player, Vec3 eyes, Vec3 aim, Entity who) {
        Vec3 aside = aim.subtract(eyes).cross(new Vec3(0, 1, 0)).normalize().scale(0.12), up = new Vec3(0, 0.12, 0);
        return Stream.of(aim, aim.add(aside), aim.subtract(aside), aim.add(up), aim.subtract(up)).allMatch(to -> {
            boolean free = BlockGetter.traverseBlocks(eyes, to, player.level(), (level, at) -> {
                BlockState state = level.getBlockState(at);
                return state.getBlock() instanceof VegetationBlock || state.getShape(level, at).clip(eyes, to, at) == null ? null : false;
            }, level -> true);
            EntityHitResult first = ProjectileUtil.getEntityHitResult(player, eyes, to, new AABB(eyes, to).inflate(1), one -> one.isPickable() && one.broadcastToPlayer(player), eyes.distanceToSqr(to));
            return free && first != null && first.getEntity() == who;
        });
    }

    private void picture(String name) {
        context.takeScreenshot("favorview-%02d-%s".formatted(shot++, name));
    }

    private void until(String what, BooleanSupplier done) {
        for (int i = 0; i < 600; i += 5) {
            if (done.getAsBoolean()) return;
            context.waitTicks(5);
        }
        throw new AssertionError(what + ": not within 30 seconds, at " + goal());
    }
}
