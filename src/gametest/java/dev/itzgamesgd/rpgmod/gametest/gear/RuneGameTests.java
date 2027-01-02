package dev.itzgamesgd.rpgmod.gametest.gear;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.combat.skill.Skills;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.rule.Effect;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.rune.Runes;
import dev.itzgamesgd.rpgmod.gear.rune.RunesView;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Decision 0050: what wearing, merging and finding a rune does. What its skills do is in {@code RuneSkillGameTests}. */
public final class RuneGameTests {
    private static ServerPlayer swordsman(GameTestHelper ctx) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        MinecraftServer server = ctx.getLevel().getServer();
        player.getInventory().clearContent();
        PlayerProfiles.of(server).reset(player.getUUID());
        ClassSelection.give(player, ClassSelection.current().choice().choose(server, player.getUUID(), "swordsman").kit());
        // The knight of the yard teaches the first skill in the story (decision 0111).
        PlayerProfiles.of(server).update(player.getUUID(), p -> p.withUnlock("first_skill"));
        // The second tier carries every rune there is.
        GearModule.smithing().set(player, new WeaponState(1, 0, false));
        BlockPos at = ctx.absolutePos(new BlockPos(3, 100, 3));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.setNoGravity(true);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                "rpgmod level set " + player.getScoreboardName() + " 3");
        var attack = player.getAttribute(Attributes.ATTACK_DAMAGE);
        attack.setBaseValue(attack.getBaseValue() + 10 - attack.getValue());
        return player;
    }

    private static Mob still(GameTestHelper ctx, ServerPlayer player, EntityType<? extends Mob> type, double dx, double dz) {
        Mob mob = type.create(ctx.getLevel(), EntitySpawnReason.COMMAND);
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.snapTo(player.getX() + dx, player.getY(), player.getZ() + dz, 0, 0);
        ctx.getLevel().addFreshEntity(mob);
        return mob;
    }

    private static double lost(Mob mob) {
        return mob.getMaxHealth() - mob.getHealth();
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player, Mob... mobs) {
        for (Mob mob : mobs) mob.discard();
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    private static List<String> skills(ServerPlayer player) {
        return Skills.current().view(player, 10).slots().stream().map(s -> s.name()).toList();
    }

    private static String look(ServerPlayer player) {
        return player.getMainHandItem().get(DataComponents.ITEM_MODEL).toString();
    }

    @GameTest
    public void aWornRuneChangesSkillsAndWeapon(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        Runes runes = GearModule.runes();
        List<String> own = skills(player);
        String plain = look(player);
        ctx.assertTrue(runes.wear(player, "fire_1") == Runes.Outcome.NOT_OWNED, "none to wear yet");
        runes.give(player, "fire_1");
        runes.give(player, "fire_2");
        ctx.assertTrue(skills(player).equals(own), "having one changes nothing");
        ctx.assertTrue(runes.wear(player, "fire_1") == Runes.Outcome.DONE, "it can be worn");
        ctx.assertTrue(skills(player).equals(List.of("skill.rpgmod.fire_1_thrust", "skill.rpgmod.fire_1_fan", "skill.rpgmod.fire_1_whirl")), "its skills are in the slots, are " + skills(player));
        ctx.assertTrue(look(player).equals("rpgmod:swordsman_sword_fire_1"), "the weapon looks like it, is " + look(player));
        runes.wear(player, "fire_2");
        ctx.assertTrue(skills(player).getFirst().equals("skill.rpgmod.fire_2_blade") && look(player).equals("rpgmod:swordsman_sword_fire_2"), "the other takes its place");
        runes.wear(player, "fire_2");
        ctx.assertTrue(skills(player).equals(own) && look(player).equals(plain), "without one all is as before, looks like " + look(player));
        leave(ctx, player);
    }

    /** Decision 0076: the window that puts a rune on is for the weapon in the hand. */
    @GameTest
    public void theEquipWindowShowsTheWeaponInTheHand(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        Runes runes = GearModule.runes();
        runes.give(player, "fire_1");
        RunesView held = runes.window().equippingView(player, Optional.empty());
        ctx.assertTrue(held.weapon().isPresent() && ItemStack.matches(held.weapon().get(), player.getMainHandItem()), "the weapon in the hand, shows " + held.weapon());
        ctx.assertTrue(held.runes().size() == 1 && held.runes().getFirst().look().orElseThrow().toString().equals("rpgmod:swordsman_sword_fire_1"), "and what it would look like, shows " + held.runes());
        ItemStack weapon = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD));
        player.getInventory().setItem(20, weapon);
        ctx.assertTrue(GearModule.smithing().held(player).isEmpty() && GearModule.smithing().weapon(player).isPresent(), "a weapon in the bag is not in the hand");
        ctx.assertTrue(runes.window().equippingView(player, Optional.empty()).weapon().isEmpty(), "so there is none to put a rune on");
        leave(ctx, player);
    }

    @GameTest
    public void theWeaponsTierLimitsTheRune(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        Runes runes = GearModule.runes();
        runes.give(player, "fire_2");
        runes.wear(player, "fire_2");
        GearModule.smithing().set(player, new WeaponState(10, false));
        ctx.assertTrue(!skills(player).getFirst().equals("skill.rpgmod.fire_2_blade"), "a weapon that cannot carry it does not use it either");
        runes.clear(player);
        for (String id : new String[] {"fire_1", "fire_1", "fire_2"}) runes.give(player, id);
        ctx.assertTrue(runes.wear(player, "fire_2") == Runes.Outcome.TOO_HIGH, "the first tier carries the first grade only");
        ctx.assertTrue(runes.merge(player, "fire_1") == Runes.Outcome.TOO_HIGH, "two that can be worn are not made into one that cannot");
        ctx.assertTrue(runes.wear(player, "fire_1") == Runes.Outcome.DONE, "the first grade is fine");
        leave(ctx, player);
    }

    @GameTest
    public void aFightKeepsTheRuneOn(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        Runes runes = GearModule.runes();
        runes.give(player, "lightning_1");
        runes.give(player, "lightning_1");
        Mob enemy = still(ctx, player, EntityTypes.RAVAGER, 0, 6);
        enemy.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1);
        ctx.assertTrue(runes.wear(player, "lightning_1") == Runes.Outcome.FIGHTING, "not after a blow");
        ctx.assertTrue(runes.merge(player, "lightning_1") == Runes.Outcome.FIGHTING, "nor merging, which can change the worn one");
        ctx.assertTrue(runes.discard(player, "lightning_1") == Runes.Outcome.DONE, "throwing a spare one away is fine");
        leave(ctx, player, enemy);
    }

    @GameTest
    public void twoMergeAndTheWornOneStays(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        Runes runes = GearModule.runes();
        runes.give(player, "fire_1");
        runes.wear(player, "fire_1");
        ctx.assertTrue(runes.merge(player, "fire_1") == Runes.Outcome.NOT_ENOUGH, "one is not enough");
        ctx.assertTrue(runes.discard(player, "fire_1") == Runes.Outcome.WORN, "the worn one is not thrown away");
        runes.give(player, "fire_1");
        ctx.assertTrue(runes.merge(player, "fire_1") == Runes.Outcome.DONE, "two are");
        RunesView view = runes.window().view(player, Optional.empty());
        ctx.assertTrue(view.runes().size() == 1 && view.runes().getFirst().id().equals("fire_2") && view.runes().getFirst().worn(), "one of the next, worn, is " + view);
        ctx.assertTrue(view.runes().getFirst().skills().size() == 3 && view.runes().getFirst().skills().getFirst().damage() > 0, "and its skills are shown, are " + view);
        ctx.assertTrue(skills(player).getFirst().equals("skill.rpgmod.fire_2_blade"), "and are in the slots");
        ctx.assertTrue(runes.merge(player, "fire_2") == Runes.Outcome.HIGHEST, "there is none above it");
        leave(ctx, player);
    }

    @GameTest
    public void aRuneIsFoundTheSoonerTheLongerThereWasNone(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        Runes runes = GearModule.runes();
        List<Effect> find = Rules.effects(JsonParser.parseString(
                "[{\"type\": \"rpgmod:find_rune\", \"from\": [\"fire_1\"], \"at_first\": 0, \"rise\": 0.5}]").getAsJsonArray().asList(), "test");
        for (int i = 0; i < 9; i++) Rules.apply(find, player);
        ctx.assertTrue(runes.window().view(player, Optional.empty()).runes().isEmpty(), "the first one is the story's to give");
        // Whoever throws away the last one is no beginner again.
        runes.give(player, "fire_1");
        runes.discard(player, "fire_1");
        for (int i = 0; i < 9; i++) Rules.apply(find, player);
        // Never right after one and always by the third, and the first could be one at once: between three and five in nine.
        int found = runes.window().view(player, Optional.empty()).runes().stream().mapToInt(RunesView.Entry::count).sum();
        ctx.assertTrue(found >= 3 && found <= 5, "three to five in nine, not " + found);
        leave(ctx, player);
    }
}
