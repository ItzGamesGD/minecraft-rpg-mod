package dev.itzgamesgd.rpgmod.gametest.gear;

import dev.itzgamesgd.rpgmod.RpgMod;
import dev.itzgamesgd.rpgmod.combat.classes.ClassChoice;
import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.core.GrowthLookup;
import dev.itzgamesgd.rpgmod.core.GrowthParticles;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.vfx.GrowthEffect;
import dev.itzgamesgd.rpgmod.core.vfx.GrowthVfx;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.rune.Runes;
import dev.itzgamesgd.rpgmod.gear.smithing.Smithing;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingTrack;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import dev.itzgamesgd.rpgmod.level.growth.PlayerGrowth;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Verifies that every growth moment (enhance, breakthrough, rune equip/unequip/combine, level up) and dev command
 * dispatches the right {@link GrowthEffect} at the right time, and never emits on refused actions.
 */
public final class GrowthVfxGameTests {
    private static ServerPlayer swordsman(GameTestHelper ctx) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        MinecraftServer server = ctx.getLevel().getServer();
        player.getInventory().clearContent();
        PlayerProfiles.of(server).reset(player.getUUID());
        ClassChoice.Result picked = ClassSelection.current().choice().choose(server, player.getUUID(), "swordsman");
        ClassSelection.give(player, picked.kit());
        BlockPos at = ctx.absolutePos(new BlockPos(3, 90, 3));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }

    private static void supply(ServerPlayer player, SmithingTrack.Cost cost) {
        cost.money().forEach((id, count) -> PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), p -> p.addMoney(id, count)));
        cost.materials().forEach((id, count) -> Materials.add(player, id, count));
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player) {
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    private static AutoCloseable listenFor(ServerPlayer player, List<GrowthEffect> sent) {
        return GrowthVfx.listen(effect -> {
            if (effect.entityId() == player.getId()) sent.add(effect);
        });
    }

    @GameTest
    public void smithingAndBreakthroughSendGrowthEffectsOnlyOnSuccess(GameTestHelper ctx) throws Exception {
        ServerPlayer player = swordsman(ctx);
        Smithing smithing = GearModule.smithing();
        SmithingTrack.Tier first = smithing.track("swordsman").orElseThrow().tiers().getFirst();
        List<GrowthEffect> sent = new ArrayList<>();
        try (AutoCloseable ignored = listenFor(player, sent)) {
            // Refused enhance sends nothing.
            ctx.assertTrue(smithing.smith(player, 1) == Smithing.Outcome.NOT_ENOUGH, "should refuse without materials");
            ctx.assertTrue(sent.isEmpty(), "refused enhance must not send VFX, sent " + sent);

            // Successful enhance sends ENHANCE with E-grade color.
            supply(player, first.next(0).cost());
            ctx.assertTrue(smithing.smith(player, 1) == Smithing.Outcome.DONE, "enhance should succeed");
            ctx.assertTrue(sent.size() == 1 && sent.getFirst().kind() == GrowthEffect.Kind.ENHANCE
                    && sent.getFirst().entityId() == player.getId()
                    && sent.getFirst().color() == GrowthVfx.gradeColor(0), "expected ENHANCE effect, got " + sent);
            sent.clear();

            // Locked breakthrough sends nothing.
            smithing.set(player, new WeaponState(0, first.maxLevel(), false));
            ctx.assertTrue(smithing.breakThrough(player, 1) == Smithing.Outcome.LOCKED, "locked breakthrough should refuse");
            ctx.assertTrue(sent.isEmpty(), "refused breakthrough must not send VFX, sent " + sent);

            // Unlocked & paid breakthrough sends BREAKTHROUGH with D-grade color.
            QuestSkips.to(player, "spreading_stones", 0);
            smithing.set(player, new WeaponState(0, first.maxLevel(), false));
            supply(player, first.breakthrough().orElseThrow().cost());
            sent.clear();
            ctx.assertTrue(smithing.breakThrough(player, 1) == Smithing.Outcome.DONE, "breakthrough should succeed");
            ctx.assertTrue(sent.size() == 1 && sent.getFirst().kind() == GrowthEffect.Kind.BREAKTHROUGH
                    && sent.getFirst().color() == GrowthVfx.gradeColor(1), "expected BREAKTHROUGH effect, got " + sent);
        }
        leave(ctx, player);
    }

    @GameTest
    public void runeEquipUnequipAndCombineSendElementEffects(GameTestHelper ctx) throws Exception {
        ServerPlayer player = swordsman(ctx);
        GearModule.smithing().set(player, new WeaponState(1, 0, false));
        Runes runes = GearModule.runes();
        runes.give(player, "fire_1");
        runes.give(player, "fire_1");
        runes.give(player, "lightning_1");

        List<GrowthEffect> sent = new ArrayList<>();
        try (AutoCloseable ignored = listenFor(player, sent)) {
            ctx.assertTrue(runes.wear(player, "fire_1") == Runes.Outcome.DONE, "fire_1 equip");
            ctx.assertTrue(sent.size() == 1 && sent.getFirst().kind() == GrowthEffect.Kind.RUNE_EQUIP
                    && "fire".equals(sent.getFirst().variant())
                    && sent.getFirst().color() == GrowthParticles.elementColor("fire"), "expected fire RUNE_EQUIP, got " + sent);
            sent.clear();

            ctx.assertTrue(runes.wear(player, "fire_1") == Runes.Outcome.DONE, "fire_1 unequip");
            ctx.assertTrue(sent.size() == 1 && sent.getFirst().kind() == GrowthEffect.Kind.RUNE_UNEQUIP
                    && "fire".equals(sent.getFirst().variant()), "expected fire RUNE_UNEQUIP, got " + sent);
            sent.clear();

            ctx.assertTrue(runes.wear(player, "lightning_1") == Runes.Outcome.DONE, "lightning_1 equip");
            ctx.assertTrue(sent.size() == 1 && sent.getFirst().kind() == GrowthEffect.Kind.RUNE_EQUIP
                    && "lightning".equals(sent.getFirst().variant()), "expected lightning RUNE_EQUIP, got " + sent);
            sent.clear();

            ctx.assertTrue(runes.merge(player, "fire_1") == Runes.Outcome.DONE, "fire_1 merge");
            ctx.assertTrue(sent.size() == 1 && sent.getFirst().kind() == GrowthEffect.Kind.RUNE_COMBINE
                    && "fire".equals(sent.getFirst().variant()), "expected fire RUNE_COMBINE, got " + sent);
        }
        leave(ctx, player);
    }

    @GameTest
    public void levelUpSendsGrowthEffectOnlyWhenLevelIncreases(GameTestHelper ctx) throws Exception {
        ServerPlayer player = swordsman(ctx);
        PlayerGrowth growth = (PlayerGrowth) RpgMod.services().require(GrowthLookup.class);
        List<GrowthEffect> sent = new ArrayList<>();
        try (AutoCloseable ignored = listenFor(player, sent)) {
            // 5 XP is not enough to level from 1 to 2.
            growth.give(player, 5);
            ctx.assertTrue(sent.isEmpty(), "partial XP without level up must not send VFX, got " + sent);

            // 100 XP levels up cleanly.
            growth.give(player, 100);
            ctx.assertTrue(sent.size() == 1 && sent.getFirst().kind() == GrowthEffect.Kind.LEVEL_UP
                    && sent.getFirst().entityId() == player.getId(), "expected LEVEL_UP effect, got " + sent);
        }
        leave(ctx, player);
    }

    @GameTest
    public void devCommandsReplayEffectsAndNeverModifyPlayerProfile(GameTestHelper ctx) throws Exception {
        ServerPlayer player = swordsman(ctx);
        MinecraftServer server = ctx.getLevel().getServer();
        PlayerProfile before = PlayerProfiles.of(server).get(player.getUUID());
        List<GrowthEffect> sent = new ArrayList<>();
        try (AutoCloseable ignored = listenFor(player, sent)) {
            for (String cmd : List.of(
                    "rpgmod vfx growth enhance_spark",
                    "rpgmod vfx growth breakthrough_ring",
                    "rpgmod vfx growth rune_infuse",
                    "rpgmod vfx growth rune_infuse_fire",
                    "rpgmod vfx growth rune_infuse_lightning",
                    "rpgmod vfx growth rune_infuse_wind",
                    "rpgmod vfx growth rune_infuse_ice",
                    "rpgmod vfx growth level_up",
                    "rpgmod ui smithing old",
                    "rpgmod ui smithing forge")) {
                server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(net.minecraft.server.permissions.PermissionSet.ALL_PERMISSIONS), cmd);
            }
        }
        ctx.assertTrue(sent.size() == 8, "eight vfx growth commands should send eight effects, sent " + sent.size());
        ctx.assertTrue(sent.get(0).kind() == GrowthEffect.Kind.ENHANCE, "0: enhance");
        ctx.assertTrue(sent.get(1).kind() == GrowthEffect.Kind.BREAKTHROUGH, "1: breakthrough");
        ctx.assertTrue(sent.get(2).kind() == GrowthEffect.Kind.RUNE_EQUIP && sent.get(2).variant().isEmpty(), "2: default rune_infuse");
        ctx.assertTrue(sent.get(3).kind() == GrowthEffect.Kind.RUNE_EQUIP && "fire".equals(sent.get(3).variant()), "3: fire rune_infuse");
        ctx.assertTrue(sent.get(4).kind() == GrowthEffect.Kind.RUNE_EQUIP && "lightning".equals(sent.get(4).variant()), "4: lightning rune_infuse");
        ctx.assertTrue(sent.get(5).kind() == GrowthEffect.Kind.RUNE_EQUIP && "wind".equals(sent.get(5).variant()), "5: wind rune_infuse");
        ctx.assertTrue(sent.get(6).kind() == GrowthEffect.Kind.RUNE_EQUIP && "ice".equals(sent.get(6).variant()), "6: ice rune_infuse");
        ctx.assertTrue(sent.get(7).kind() == GrowthEffect.Kind.LEVEL_UP, "7: level_up");
        PlayerProfile after = PlayerProfiles.of(server).get(player.getUUID());
        ctx.assertTrue(before.equals(after), "dev ui/vfx commands must not touch PlayerProfile");
        leave(ctx, player);
    }
}
