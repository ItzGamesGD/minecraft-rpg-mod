package dev.itzgamesgd.rpgmod.gametest.gear;

import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.combat.status.Status;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.event.BlowAnswered;
import dev.itzgamesgd.rpgmod.core.event.KillCredits;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.interact.Interactions;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.enchant.EnchantView;
import dev.itzgamesgd.rpgmod.gear.enchant.Enchants;
import dev.itzgamesgd.rpgmod.gear.rune.Runes;
import dev.itzgamesgd.rpgmod.gear.smithing.Smithing;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingTrack;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;

/** Decision 0089: weapon enchanting rules, triggers, cooldown, caps, tooltip and persistence. */
public final class EnchantGameTests {
    private static final double PLAYER_ATTACK = 1.0;

    private static Enchants enchants() {
        return GearModule.enchants();
    }

    private static PlayerProfile profile(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
    }

    private static ServerPlayer swordsman(GameTestHelper ctx) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        MinecraftServer server = ctx.getLevel().getServer();
        player.getInventory().clearContent();
        PlayerProfiles.of(server).reset(player.getUUID());
        ClassSelection.give(player, ClassSelection.current().choice().choose(server, player.getUUID(), "swordsman").kit());
        BlockPos at = ctx.absolutePos(new BlockPos(3, 100, 3));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.setNoGravity(true);
        return player;
    }

    private static Mob stillMob(GameTestHelper ctx, ServerPlayer player, double dx, double dz) {
        Mob mob = EntityTypes.ZOMBIE.create(ctx.getLevel(), EntitySpawnReason.COMMAND);
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.snapTo(player.getX() + dx, player.getY(), player.getZ() + dz, 0, 0);
        ctx.getLevel().addFreshEntity(mob);
        return mob;
    }

    private static double attack(ItemStack stack) {
        return stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY)
                .compute(Attributes.ATTACK_DAMAGE, PLAYER_ATTACK, EquipmentSlot.MAINHAND);
    }

    private static void leave(GameTestHelper ctx, ServerPlayer[] players, Mob... mobs) {
        for (Mob mob : mobs) {
            if (mob != null && mob.isAlive()) mob.discard();
        }
        for (ServerPlayer player : players) {
            ctx.getLevel().getServer().getPlayerList().remove(player);
        }
        ctx.succeed();
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player, Mob... mobs) {
        leave(ctx, new ServerPlayer[] {player}, mobs);
    }

    @GameTest
    public void eachEnchantTriggersOnlyOnItsMatchingEvent(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        ServerPlayer ally = swordsman(ctx);
        Mob mob = stillMob(ctx, player, 0, 2);

        // clear_eye: only parry restores mana (+15), dodge and kill do not.
        enchants().set(player, "clear_eye");
        Status.current().vitals().setMana(player, 20);
        RpgEvents.post(new BlowAnswered(player, mob, false));
        ctx.assertTrue(Status.current().vitals().mana(player) == 20, "clear_eye must not trigger on dodge");
        Mob killForMana = stillMob(ctx, player, 1, 2);
        killForMana.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1000);
        ctx.assertTrue(Status.current().vitals().mana(player) == 20, "clear_eye must not trigger on kill");
        RpgEvents.post(new BlowAnswered(player, mob, true));
        ctx.assertTrue(Status.current().vitals().mana(player) == 35, "clear_eye should restore 15 mana on parry, got " + Status.current().vitals().mana(player));

        // light_step: only dodge adds speed (+15%), parry and kill do not.
        enchants().clear(player);
        enchants().set(player, "light_step");
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        double baseSpeed = speed.getValue();
        RpgEvents.post(new BlowAnswered(player, mob, true));
        ctx.assertTrue(speed.getModifier(Enchants.SPEED_MODIFIER) == null, "light_step must not trigger on parry");
        Mob killForSpeed = stillMob(ctx, player, -1, 2);
        killForSpeed.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1000);
        ctx.assertTrue(speed.getModifier(Enchants.SPEED_MODIFIER) == null, "light_step must not trigger on kill");
        RpgEvents.post(new BlowAnswered(player, mob, false));
        ctx.assertTrue(speed.getModifier(Enchants.SPEED_MODIFIER) != null, "light_step should add speed modifier on dodge");
        ctx.assertTrue(Math.abs(speed.getValue() - baseSpeed * 1.15) < 1.0E-5, "light_step speed should be +15%, got " + speed.getValue() + " vs base " + baseSpeed);

        // gathering_hand: only real mob kill heals (+1), parry, dodge and practice mob do not.
        enchants().clear(player);
        enchants().set(player, "gathering_hand");
        enchants().set(ally, "gathering_hand");
        player.setHealth(10.0F);
        ally.setHealth(10.0F);
        RpgEvents.post(new BlowAnswered(player, mob, true));
        RpgEvents.post(new BlowAnswered(player, mob, false));
        ctx.assertTrue(player.getHealth() == 10.0F, "gathering_hand must not trigger on parry or dodge");

        Mob practice = stillMob(ctx, player, 0, 3);
        practice.addTag(KillCredits.PRACTICE);
        practice.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1000);
        ctx.assertTrue(player.getHealth() == 10.0F, "gathering_hand must ignore practice mobs");

        // Shared kill triggers each participant's own enchant.
        Mob shared = stillMob(ctx, player, 0, 2);
        shared.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(ally), 1.0F);
        shared.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1000.0F);
        ctx.assertTrue(Math.abs(player.getHealth() - 11.0F) < 1.0E-4, "player should heal 1 on kill, got " + player.getHealth());
        ctx.assertTrue(Math.abs(ally.getHealth() - 11.0F) < 1.0E-4, "ally who took part should also heal 1, got " + ally.getHealth());

        leave(ctx, new ServerPlayer[] {player, ally}, mob);
    }

    @GameTest(maxTicks = 60)
    public void cooldownBlocksSecondTriggerWithinOneSecond(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        Mob mob = stillMob(ctx, player, 0, 2);
        enchants().set(player, "clear_eye");

        Status.current().vitals().setMana(player, 10);
        RpgEvents.post(new BlowAnswered(player, mob, true));
        RpgEvents.post(new BlowAnswered(player, mob, true));
        ctx.assertTrue(Status.current().vitals().mana(player) == 25, "two answers on the same tick should trigger once, got " + Status.current().vitals().mana(player));

        ctx.runAfterDelay(10, () -> {
            Status.current().vitals().setMana(player, 10);
            RpgEvents.post(new BlowAnswered(player, mob, true));
            ctx.assertTrue(Status.current().vitals().mana(player) == 10, "within 1 second cooldown it must not trigger, got " + Status.current().vitals().mana(player));
        });

        ctx.runAfterDelay(21, () -> {
            Status.current().vitals().setMana(player, 10);
            RpgEvents.post(new BlowAnswered(player, mob, true));
            ctx.assertTrue(Status.current().vitals().mana(player) == 25, "after 1 second cooldown it should trigger again, got " + Status.current().vitals().mana(player));
            leave(ctx, player, mob);
        });
    }

    @GameTest(maxTicks = 120)
    public void capsAreRespectedAndSpeedRefreshesAndExpires(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        Mob mob = stillMob(ctx, player, 0, 2);

        // Mana cap.
        enchants().set(player, "clear_eye");
        int maxMana = Status.current().vitals().maxMana(player);
        Status.current().vitals().setMana(player, maxMana - 5);
        RpgEvents.post(new BlowAnswered(player, mob, true));
        ctx.assertTrue(Status.current().vitals().mana(player) == maxMana, "mana must not exceed cap " + maxMana);

        // Health cap.
        enchants().clear(player);
        enchants().set(player, "gathering_hand");
        player.setHealth(player.getMaxHealth() - 0.5F);
        Mob prey = stillMob(ctx, player, 1, 2);
        prey.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1000.0F);
        ctx.assertTrue(player.getHealth() == player.getMaxHealth(), "health must not exceed max health");

        // Speed: does not stack, refreshes timer, expires after 3 seconds.
        enchants().clear(player);
        enchants().set(player, "light_step");
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        double base = speed.getValue();
        RpgEvents.post(new BlowAnswered(player, mob, false));
        ctx.assertTrue(Math.abs(speed.getValue() - base * 1.15) < 1.0E-5, "speed should rise by 15%");

        ctx.runAfterDelay(25, () -> {
            RpgEvents.post(new BlowAnswered(player, mob, false));
            ctx.assertTrue(Math.abs(speed.getValue() - base * 1.15) < 1.0E-5, "second dodge must refresh, not stack speed");
        });

        ctx.runAfterDelay(70, () -> ctx.assertTrue(speed.getModifier(Enchants.SPEED_MODIFIER) != null,
                "refreshed speed should still be active at tick 70"));

        ctx.runAfterDelay(90, () -> {
            ctx.assertTrue(speed.getModifier(Enchants.SPEED_MODIFIER) == null, "speed modifier must be removed after 3 seconds");
            ctx.assertTrue(Math.abs(speed.getValue() - base) < 1.0E-5, "speed should return to base " + base + ", got " + speed.getValue());
            leave(ctx, player, mob);
        });
    }

    @GameTest
    public void nothingTriggersWhenClassWeaponIsNotHeld(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        Mob mob = stillMob(ctx, player, 0, 2);

        // Put the class weapon in the bag and hold bread instead.
        ItemStack weapon = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD));
        player.getInventory().setItem(20, weapon);

        enchants().set(player, "clear_eye");
        Status.current().vitals().setMana(player, 20);
        RpgEvents.post(new BlowAnswered(player, mob, true));
        ctx.assertTrue(Status.current().vitals().mana(player) == 20, "clear_eye must not trigger without held class weapon");

        enchants().clear(player);
        enchants().set(player, "light_step");
        RpgEvents.post(new BlowAnswered(player, mob, false));
        ctx.assertTrue(player.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(Enchants.SPEED_MODIFIER) == null,
                "light_step must not trigger without held class weapon");

        enchants().clear(player);
        enchants().set(player, "gathering_hand");
        player.setHealth(10.0F);
        Mob prey = stillMob(ctx, player, 1, 2);
        prey.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1000.0F);
        ctx.assertTrue(player.getHealth() == 10.0F, "gathering_hand must not trigger without held class weapon");

        leave(ctx, player, mob);
    }

    @GameTest
    public void firstIsFreeThen200GoldAndGuardsRefuseInvalidRequests(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        MinecraftServer server = ctx.getLevel().getServer();

        // Without unlock: refused both via apply and via rpgmod:enchanting interaction.
        ctx.assertTrue(enchants().apply(player, "clear_eye") == Enchants.Outcome.LOCKED, "must be locked without enchanting unlock");
        ctx.assertTrue(enchants().currentId(player).isEmpty(), "locked attempt changes nothing");
        ctx.assertTrue(Interactions.run(RpgIds.id("enchanting"), player, () -> true).isPresent(), "locked interaction should return a reason");

        // Grant unlock; without weapon in hand it is still refused.
        PlayerProfiles.of(server).update(player.getUUID(), p -> p.withUnlock(Enchants.UNLOCK));
        ItemStack weapon = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD));
        player.getInventory().setItem(20, weapon);
        ctx.assertTrue(enchants().apply(player, "clear_eye") == Enchants.Outcome.NOT_HELD, "must require class weapon in hand");
        ctx.assertTrue(Interactions.run(RpgIds.id("enchanting"), player, () -> true).isPresent(), "not-held interaction should return a reason");
        player.getInventory().setItem(20, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.MAIN_HAND, weapon);

        // First enchant is free.
        ctx.assertTrue(enchants().cost(player) == 0, "first enchant should cost 0");
        ctx.assertTrue(enchants().apply(player, "clear_eye") == Enchants.Outcome.DONE, "first enchant should succeed for free");
        ctx.assertTrue(enchants().currentId(player).equals(Optional.of("clear_eye")), "clear_eye should now be active");
        ctx.assertTrue(profile(player).money("gold") == 0, "first enchant takes no gold");

        // Choosing the same enchant is refused.
        ctx.assertTrue(enchants().apply(player, "clear_eye") == Enchants.Outcome.ALREADY, "same enchant must be refused");

        // Second enchant costs 200 gold: 199 is not enough.
        PlayerProfiles.of(server).update(player.getUUID(), p -> p.withMoney("gold", 199));
        ctx.assertTrue(enchants().apply(player, "light_step") == Enchants.Outcome.NOT_ENOUGH, "199 gold is not enough");
        ctx.assertTrue(enchants().currentId(player).equals(Optional.of("clear_eye")) && profile(player).money("gold") == 199, "refused change leaves state and gold untouched");

        // Fighting refuses changes even with enough gold.
        PlayerProfiles.of(server).update(player.getUUID(), p -> p.withMoney("gold", 250));
        Mob enemy = stillMob(ctx, player, 0, 4);
        enemy.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1.0F);
        ctx.assertTrue(enchants().apply(player, "light_step") == Enchants.Outcome.FIGHTING, "must refuse during combat");
        ctx.assertTrue(enchants().currentId(player).equals(Optional.of("clear_eye")) && profile(player).money("gold") == 250, "fighting refusal changes nothing");

        // Out of combat with 250 gold: switching deducts 200 gold cleanly.
        ServerPlayer calm = swordsman(ctx);
        PlayerProfiles.of(server).update(calm.getUUID(), p -> p.withUnlock(Enchants.UNLOCK).withMoney("gold", 250));
        ctx.assertTrue(enchants().apply(calm, "clear_eye") == Enchants.Outcome.DONE && profile(calm).money("gold") == 250, "first is free even with gold");
        ctx.assertTrue(enchants().apply(calm, "light_step") == Enchants.Outcome.DONE, "switching should succeed");
        ctx.assertTrue(enchants().currentId(calm).equals(Optional.of("light_step")) && profile(calm).money("gold") == 50,
                "switching should cost 200 gold, left " + profile(calm).money("gold"));
        EnchantView view = enchants().window().view(calm, Optional.empty());
        ctx.assertTrue(view.cards().size() == 3 && view.money().count() == 50, "view should list all three enchants and remaining gold");
        ctx.assertTrue(view.cards().stream().anyMatch(c -> c.id().equals("light_step") && c.active() && !c.canApply()), "active card should be disabled");
        ctx.assertTrue(view.cards().stream().filter(c -> !c.active()).allMatch(c -> c.cost() == 200 && !c.canApply()), "unaffordable cards should cost 200 and be disabled");

        // A removed enchant id saved in the profile is treated cleanly as none.
        ProfileSection<CompoundTag> raw = new ProfileSection<>("enchant", CompoundTag.CODEC, new CompoundTag());
        CompoundTag removed = new CompoundTag();
        removed.putString("chosen", "no_longer_exists");
        removed.putBoolean("used_free", true);
        PlayerProfiles.of(server).update(calm.getUUID(), p -> p.withSection(raw, removed));
        ctx.assertTrue(enchants().currentId(calm).isEmpty() && enchants().current(calm).isEmpty(), "removed enchant id must read as none");

        leave(ctx, new ServerPlayer[] {player, calm}, enemy);
    }

    @GameTest
    public void enchantDoesNotChangeAttackAndSurvivesRuneAndBreakthrough(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        MinecraftServer server = ctx.getLevel().getServer();
        Smithing smithing = GearModule.smithing();
        Runes runes = GearModule.runes();
        PlayerProfiles.of(server).update(player.getUUID(), p -> p.withUnlock(Enchants.UNLOCK));

        // Capture weapon baseline before enchanting.
        smithing.showOnItems(player);
        ItemStack before = player.getMainHandItem();
        double baseAttack = attack(before);
        Identifier baseModel = before.get(DataComponents.ITEM_MODEL);
        Component baseName = before.get(DataComponents.CUSTOM_NAME);

        ctx.assertTrue(enchants().apply(player, "clear_eye") == Enchants.Outcome.DONE, "apply clear_eye");
        ItemStack after = player.getMainHandItem();
        ctx.assertTrue(attack(after) == baseAttack, "enchant must not change weapon attack");
        ctx.assertTrue(baseModel.equals(after.get(DataComponents.ITEM_MODEL)), "enchant must not change weapon model");
        ctx.assertTrue(baseName.equals(after.get(DataComponents.CUSTOM_NAME)), "enchant must not change weapon name");
        ctx.assertTrue(after.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE) == null, "enchant must not add vanilla glint");
        ItemLore lore = after.get(DataComponents.LORE);
        ctx.assertTrue(lore != null && lore.lines().size() == 1, "weapon lore should show the enchant line");

        // Unchanged weapon is left untouched on re-show.
        ItemStack snapshot = after.copy();
        smithing.showOnItems(player);
        ctx.assertTrue(ItemStack.matches(snapshot, after), "showing again without changes must not alter the item");

        // Survives rune equip, swap and unequip.
        runes.give(player, "fire_1");
        runes.give(player, "lightning_1");
        ctx.assertTrue(runes.wear(player, "fire_1") == Runes.Outcome.DONE, "equip fire_1");
        ctx.assertTrue(enchants().currentId(player).equals(Optional.of("clear_eye")), "enchant survives wearing rune");
        ctx.assertTrue(runes.wear(player, "lightning_1") == Runes.Outcome.DONE, "swap to lightning_1");
        ctx.assertTrue(enchants().currentId(player).equals(Optional.of("clear_eye")), "enchant survives rune swap");
        ctx.assertTrue(runes.wear(player, "lightning_1") == Runes.Outcome.DONE, "take off rune");
        ctx.assertTrue(enchants().currentId(player).equals(Optional.of("clear_eye")), "enchant survives rune removal");

        // Survives +10 and breakthrough, and appears below technique lines.
        SmithingTrack track = smithing.track("swordsman").orElseThrow();
        SmithingTrack.Tier first = track.tiers().getFirst();
        SmithingTrack.Breakthrough way = first.breakthrough().orElseThrow();
        smithing.set(player, new WeaponState(first.maxLevel(), false));
        QuestSkips.to(player, "spreading_stones", 0);
        way.cost().money().forEach((id, count) -> PlayerProfiles.of(server).update(player.getUUID(), p -> p.withMoney(id, count)));
        way.cost().materials().forEach((id, count) -> Materials.add(player, id, count));
        ctx.assertTrue(smithing.breakThrough(player, 1) == Smithing.Outcome.DONE, "breakthrough should succeed");
        ctx.assertTrue(enchants().currentId(player).equals(Optional.of("clear_eye")), "enchant must survive breakthrough");
        ItemLore afterBreak = player.getMainHandItem().get(DataComponents.LORE);
        int techniques = track.opened(smithing.state(player)).size();
        ctx.assertTrue(afterBreak != null && afterBreak.lines().size() == techniques + 1,
                "lore should list techniques followed by enchant line, got " + afterBreak);

        leave(ctx, player);
    }

    @GameTest
    public void operatorCommandsSetAndClearEnchant(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        MinecraftServer server = ctx.getLevel().getServer();
        var source = server.createCommandSourceStack().withSuppressedOutput();
        server.getCommands().performPrefixedCommand(source, "rpgmod enchant set " + player.getScoreboardName() + " gathering_hand");
        ctx.assertTrue(enchants().currentId(player).equals(Optional.of("gathering_hand")), "command set should apply enchant");
        ItemLore withEnchant = player.getMainHandItem().get(DataComponents.LORE);
        ctx.assertTrue(withEnchant != null && !withEnchant.lines().isEmpty(), "command set should update weapon lore");
        server.getCommands().performPrefixedCommand(source, "rpgmod enchant clear " + player.getScoreboardName());
        ctx.assertTrue(enchants().currentId(player).isEmpty(), "command clear should remove enchant");
        ItemLore cleared = player.getMainHandItem().get(DataComponents.LORE);
        ctx.assertTrue(cleared == null || cleared.lines().isEmpty(), "command clear should remove enchant lore");
        leave(ctx, player);
    }
}
