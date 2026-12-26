package dev.itzgamesgd.rpgmod.gametest.npc;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.level.hunting.KillCount;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.npc.Townsfolk;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Decision 0061: people without a name on a real server. */
public final class TownsfolkGameTests {
    private static final String TALKER = """
            {"place": "none", "ground": [0, 0], "people": {"talker": {"at": [0, 0], "yaw": 0, "skin": "knight", "says": [
              {"text": "five", "when": {"type": "rpgmod:hunted", "mob": "#rpgmod:goblins", "at_least": 5, "below": 20}},
              {"text": "there", "toward": [-30, 0]}
            ]}}}""";
    private static final String WALKER = """
            {"place": "none", "ground": [0, 0], "people": {
              "walker": {"walk": [[0, 0], [0, 6]], "speed": 0.2, "skin": "knight"},
              "sitter": {"at": [2, 0], "up": 0.5, "sits": true, "skin": "priest"},
              "chairless": {"at": [3, 0], "up": 0.5, "sits": true, "skin": "priest"}
            }}""";

    private static Townsfolk.Settlement camp(GameTestHelper ctx, String town) {
        return NpcModule.townsfolk().camp("test", JsonParser.parseString(town), ctx.getLevel(), ctx.absolutePos(new BlockPos(1, 2, 1)));
    }

    private static ServerPlayer player(GameTestHelper ctx, double away) {
        ServerPlayer player = ctx.makeMockServerPlayerInLevel();
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        BlockPos at = ctx.absolutePos(new BlockPos(1, 2, 1));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5 + away);
        return player;
    }

    private static void end(GameTestHelper ctx, Townsfolk.Settlement camp, ServerPlayer... players) {
        NpcModule.townsfolk().breakUp(camp);
        for (ServerPlayer player : players) ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    private static String said(ServerPlayer player) {
        return NpcModule.townsfolk().words(player).map(words -> ((TranslatableContents) words.getContents()).getKey()).orElse("nothing");
    }

    /** What a boss says as it falls is there long after the body is gone. */
    @GameTest(maxTicks = 100)
    public void lastWordsOutliveTheSpeaker(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, 6);
        LivingEntity speaker = ctx.spawn(EntityTypes.HUSK, new BlockPos(1, 2, 3));
        speaker.kill(ctx.getLevel());
        NpcModule.voices().speak(player, speaker, Component.translatable("last.words"));
        ctx.runAfterDelay(50, () -> {
            ctx.assertTrue(speaker.isRemoved(), "the body should be gone");
            ctx.assertTrue(said(player).equals("last.words"), "the player still reads the words, not " + said(player));
            ctx.getLevel().getServer().getPlayerList().remove(player);
            ctx.succeed();
        });
    }

    private static Object number(ServerPlayer player) {
        Object[] args = ((TranslatableContents) NpcModule.townsfolk().words(player).orElseThrow().getContents()).getArgs();
        return args.length == 0 ? "none" : args[0];
    }

    /** Decision 0079: nobody speaks up in passing. Steps are all planned at the start: one planned within another breaks the list the game walks through. */
    @GameTest(maxTicks = 100)
    public void whoeverIsSpokenToAnswersWithWhatIsMeantForThem(GameTestHelper ctx) {
        ServerPlayer hunter = player(ctx, 3);
        ServerPlayer other = player(ctx, 4);
        KillCount.add(hunter, RpgIds.id("mossear_goblin"), 4);
        KillCount.add(hunter, RpgIds.id("goblin_captain"), 3);
        Townsfolk.Settlement camp = camp(ctx, TALKER);
        ctx.runAfterDelay(45, () -> {
            ctx.assertTrue(said(hunter).equals("nothing"), "nobody is spoken to by just standing there, heard " + said(hunter));
            ctx.assertTrue(NpcModule.townsfolk().touched(hunter, camp.figure("talker").orElseThrow()), "touching someone makes them speak");
            ctx.assertTrue(said(hunter).equals("five"), "seven goblins are worth a remark, heard " + said(hunter));
            ctx.assertTrue(number(hunter).equals(7), "it should say how many, said " + number(hunter));
            ctx.assertTrue(said(other).equals("nothing"), "it is said to nobody else, heard " + said(other));
            NpcModule.townsfolk().touched(hunter, camp.figure("talker").orElseThrow());
            ctx.assertTrue(said(hunter).equals("there"), "news are told once, heard " + said(hunter));
            NpcModule.townsfolk().touched(other, camp.figure("talker").orElseThrow());
            ctx.assertTrue(said(other).equals("there"), "who has hunted nothing hears something else, heard " + said(other));
        });
        ctx.runAfterDelay(65, () -> {
            float yaw = camp.figure("talker").orElseThrow().getYRot();
            ctx.assertTrue(Math.abs(yaw - 90) < 1, "they turn where they point, west, not " + yaw);
            end(ctx, camp, hunter, other);
        });
    }

    @GameTest(maxTicks = 60)
    public void killsAreCountedByKind(GameTestHelper ctx) {
        ServerPlayer hunter = player(ctx, 8);
        Townsfolk.Settlement camp = camp(ctx, TALKER);
        for (int i = 0; i < 5; i++) kill(ctx, Goblins.type(Goblin.Kind.MOSSEAR), hunter);
        kill(ctx, EntityTypes.EVOKER, hunter);
        ctx.runAfterDelay(25, () -> {
            NpcModule.townsfolk().touched(hunter, camp.figure("talker").orElseThrow());
            ctx.assertTrue(said(hunter).equals("five"), "five goblins are worth a remark, heard " + said(hunter));
            ctx.assertTrue(number(hunter).equals(5), "five goblins and an evoker are five goblins, not " + number(hunter));
            end(ctx, camp, hunter);
        });
    }

    private static void kill(GameTestHelper ctx, EntityType<? extends Mob> type, ServerPlayer by) {
        ctx.spawnWithNoFreeWill(type, 1, 2, 1).hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(by), 1000);
    }

    @GameTest
    public void whoSitsNeedsAChair(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, 8);
        ctx.setBlock(3, 2, 1, Blocks.OAK_STAIRS);
        Townsfolk.Settlement camp = camp(ctx, WALKER);
        ctx.succeedWhen(() -> {
            Mannequin sitter = camp.figure("sitter").orElse(null);
            ctx.assertTrue(sitter != null && camp.figure("walker").isPresent(), "they should be there within a second");
            ctx.assertTrue(sitter.isPassenger() && !sitter.shouldBeSaved() && !sitter.getVehicle().shouldBeSaved(), "someone on a chair sits, and is not saved");
            ctx.assertTrue(camp.figure("chairless").isEmpty(), "nobody sits on air");
            NpcModule.townsfolk().breakUp(camp);
            ctx.getLevel().getServer().getPlayerList().remove(player);
        });
    }

    /** The way is six blocks long and the player stands in its middle, so whoever stops near them does not rest at an end. */
    @GameTest(maxTicks = 500)
    public void walkersWaitForWhoeverStandsInTheirWayAndThenSqueezePast(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, 3);
        Townsfolk.Settlement camp = camp(ctx, WALKER);
        double middle = player.getZ();
        Vec3[] last = new Vec3[1];
        int[] waited = {0};
        boolean[] sides = {false, false};
        ctx.onEachTick(() -> camp.figure("walker").ifPresent(walker -> {
            Vec3 at = walker.position();
            ctx.assertTrue(!EntitySelector.pushableBy(walker).test(player), "whoever walks past should push nobody aside");
            if (last[0] != null && at.equals(last[0]) && Math.abs(at.z - middle) < 2 && Math.abs(at.z - middle) > 0.9) waited[0]++;
            if (Math.abs(at.z - middle) > 0.9) sides[at.z < middle ? 0 : 1] = true;
            last[0] = at;
        }));
        ctx.succeedWhen(() -> {
            ctx.assertTrue(waited[0] >= 50, "they should wait about three seconds, waited " + waited[0]);
            ctx.assertTrue(sides[0] && sides[1], "and then go on");
            NpcModule.townsfolk().breakUp(camp);
            ctx.getLevel().getServer().getPlayerList().remove(player);
        });
    }
}
