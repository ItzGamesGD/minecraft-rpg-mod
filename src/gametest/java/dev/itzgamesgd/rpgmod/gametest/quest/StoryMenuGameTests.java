package dev.itzgamesgd.rpgmod.gametest.quest;

import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.core.item.Keepsakes;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.quest.Quests;
import dev.itzgamesgd.rpgmod.quest.StoryMenu;
import dev.itzgamesgd.rpgmod.waypoint.WaypointModule;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

/** Decision 0080: going straight to any part of the story, and back to how one was, on a real server. */
public final class StoryMenuGameTests {
    private static StoryMenu menu() {
        return QuestModule.quests().menu();
    }

    private static PlayerProfile profile(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
    }

    private static void go(GameTestHelper ctx, ServerPlayer player, String quest, int stage) {
        ctx.assertTrue(menu().go(player, quest, stage), "there is " + quest + " " + stage);
        Quests.Current now = QuestModule.quests().current(player).orElseThrow();
        ctx.assertTrue(now.quest().getPath().equals(quest) && now.index() == stage && now.count() == 0, "asked for " + quest + " " + stage + ", is at " + now.quest() + " " + now.index());
        ctx.assertTrue(player.isAlive() && player.getHealth() == player.getMaxHealth(), "unhurt");
    }

    private static void done(GameTestHelper ctx, ServerPlayer player) {
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    @GameTest(maxTicks = 100)
    public void everyPartOfTheStoryCanBeBegun(GameTestHelper ctx) {
        ServerPlayer player = QuestGameTests.join(ctx);
        for (int stage = 0; stage < 8; stage++) go(ctx, player, "first_road", stage);
        ctx.assertTrue(profile(player).classId().equals(Optional.of("swordsman")) && GearModule.smithing().weapon(player).isPresent(), "whoever had no class has one now, and its sword");
        ctx.assertFalse(Keepsakes.has(player, "chief_letter"), "the bandit has the letter by then");
        go(ctx, player, "first_road", 6);
        ctx.assertTrue(Keepsakes.has(player, "chief_letter") && GearModule.smithing().state(player).cracked(), "with the letter and the cracked sword");
        for (String quest : List.of("guild_start", "bandit_chief", "undercroft", "village_nights", "merchant_road", "stone_buyer", "spreading_stones", "breakthrough", "undercroft_again", "mage_tower", "sapphire_mine")) {
            go(ctx, player, quest, 1);
            go(ctx, player, quest, 0);
        }
        ctx.assertFalse(menu().go(player, "undercroft_again", 40) || menu().go(player, "nothing", 0), "there is no such part");
        done(ctx, player);
    }

    @GameTest(maxTicks = 100)
    public void whoeverGoesThereIsAsStrongAsOneWhoPlayedThere(GameTestHelper ctx) {
        ServerPlayer player = QuestGameTests.join(ctx);
        go(ctx, player, "undercroft", 0);
        ctx.assertTrue(GearModule.smithing().state(player).equals(new WeaponState(0, 4, false)), "the sword is " + GearModule.smithing().state(player));
        ctx.assertTrue(level(player) >= 5, "level " + level(player));
        ctx.assertTrue(WaypointModule.waypoints().found(player).containsAll(List.of("forest_village", "kingdom", "goblin_ground")), "knows " + WaypointModule.waypoints().found(player));
        ctx.assertTrue(profile(player).unlocks().contains("bandit_chief_down"), "the ruins open for them");
        ctx.assertTrue(QuestModule.quests().requests().offers(player).size() == 3, "the board is full");
        // Conditions on the way are met: +10 and the breakthrough.
        go(ctx, player, "undercroft_again", 0);
        ctx.assertTrue(GearModule.smithing().state(player).equals(new WeaponState(1, 0, false)), "the sword is " + GearModule.smithing().state(player));
        ctx.assertTrue(profile(player).money("gold") >= 0 && Materials.count(player, "steel") >= 0, "nobody owes anything");
        // Back again, from scratch: nothing of later is left.
        go(ctx, player, "guild_start", 0);
        ctx.assertTrue(GearModule.smithing().state(player).equals(new WeaponState(0, 0, true)), "the sword is " + GearModule.smithing().state(player));
        ctx.assertTrue(level(player) < 5 && !profile(player).unlocks().contains("bandit_chief_down"), "nothing of later is left, level " + level(player));
        done(ctx, player);
    }

    private static int level(ServerPlayer player) {
        int level = 1;
        while (Rules.condition(JsonParser.parseString("{\"type\": \"rpgmod:level_at_least\", \"level\": " + (level + 1) + "}"), "test").test(player)) level++;
        return level;
    }

    @GameTest(maxTicks = 100)
    public void whoeverSavesGetsBackToHowTheyWere(GameTestHelper ctx) {
        ServerPlayer player = QuestGameTests.join(ctx);
        go(ctx, player, "village_nights", 3);
        player.getInventory().setItem(20, new ItemStack(Items.APPLE, 7));
        player.getInventory().setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.SHIELD));
        Vec3 at = player.position();
        PlayerProfile then = profile(player);
        ctx.assertTrue(menu().save(player, 2), "saved");
        go(ctx, player, "first_road", 0);
        player.getInventory().clearContent();
        player.snapTo(at.add(9, 0, 3));
        ctx.assertFalse(menu().load(player, 1), "nothing was saved there");
        ctx.assertTrue(menu().load(player, 2), "back");
        ctx.assertTrue(profile(player).equals(then), "all that was done is done");
        ctx.assertTrue(player.getInventory().getItem(20).is(Items.APPLE) && player.getInventory().getItem(20).getCount() == 7 && player.getOffhandItem().is(Items.SHIELD), "what they carried is there");
        ctx.assertTrue(player.position().distanceTo(at) < 0.1, "and they stand where they stood");
        go(ctx, player, "first_road", 0);
        ctx.assertTrue(menu().load(player, 2) && profile(player).equals(then), "as often as they like");
        try {
            Class<?> saves = Class.forName("dev.itzgamesgd.rpgmod.quest.StorySaves");
            Field field = saves.getDeclaredField("TYPE");
            field.setAccessible(true);
            theWorldKeepsIt(ctx, player, (SavedDataType<?>) field.get(null));
        } catch (ReflectiveOperationException changed) {
            throw new AssertionError(changed);
        }
        done(ctx, player);
    }

    /** What is written with the world is read back the same. */
    private static <T extends SavedData> void theWorldKeepsIt(GameTestHelper ctx, ServerPlayer player, SavedDataType<T> type) {
        RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, ctx.getLevel().registryAccess());
        Tag written = type.codec().encodeStart(ops, ctx.getLevel().getServer().overworld().getDataStorage().get(type)).getOrThrow();
        ctx.assertTrue(written.toString().contains("minecraft:apple") && written.toString().contains(player.getStringUUID()), "their things are written");
        ctx.assertTrue(type.codec().encodeStart(ops, type.codec().parse(ops, written).getOrThrow()).getOrThrow().equals(written), "and read again");
    }
}
