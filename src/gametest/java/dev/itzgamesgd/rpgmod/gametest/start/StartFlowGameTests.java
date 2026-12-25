package dev.itzgamesgd.rpgmod.gametest.start;

import dev.itzgamesgd.rpgmod.combat.classes.ClassChoice;
import dev.itzgamesgd.rpgmod.combat.classes.ClassDefinition;
import dev.itzgamesgd.rpgmod.combat.classes.ClassRoster;
import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.combat.classes.ClassView;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

/** Decision 0017: the class roster, the selection screen, the stored pick and the one-time kit, on a real server. */
public final class StartFlowGameTests {
    private static ClassChoice choice() {
        return ClassSelection.current().choice();
    }

    @GameTest
    public void rosterLoadsSixClassesWithOnlyTheSwordsmanOpen(GameTestHelper ctx) {
        ClassRoster roster = choice().roster();
        List<String> expected = List.of("swordsman", "spearman", "mage", "rogue", "paladin", "archer");
        ctx.assertTrue(roster.ids().equals(expected), "classes " + roster.ids() + " should be " + expected);
        List<String> open = roster.classes().stream().filter(ClassDefinition::selectable).map(ClassDefinition::id).toList();
        ctx.assertTrue(open.equals(List.of("swordsman")), "only the swordsman should be selectable, got " + open);
        ctx.succeed();
    }

    @GameTest
    public void theScreenShowsEveryClassWithSomethingInItsHand(GameTestHelper ctx) {
        ClassView view = ClassSelection.current().view();
        ctx.assertTrue(view.classes().size() == 6, "six classes, got " + view.classes().size());
        for (ClassView.Entry entry : view.classes()) {
            ctx.assertTrue(!entry.weapon().isEmpty(), entry.id() + " names an item that does not exist as its weapon");
            ctx.assertTrue(entry.outfit().size() == choice().roster().get(entry.id()).orElseThrow().show().outfit().size(),
                    entry.id() + " names an item that does not exist in its outfit");
        }
        ctx.succeed();
    }

    @GameTest
    public void choosingTheSwordsmanStoresItAndGivesTheKitOnce(GameTestHelper ctx) {
        MinecraftServer server = ctx.getLevel().getServer();
        UUID player = UUID.randomUUID();
        ClassChoice choice = choice();

        ClassChoice.Result first = choice.choose(server, player, "swordsman");
        ctx.assertTrue(first.outcome() == ClassChoice.Outcome.CHOSEN, "first pick should be CHOSEN, got " + first.outcome());
        ctx.assertTrue(choice.classOf(server, player).equals(Optional.of("swordsman")), "the pick should be stored");
        ctx.assertTrue(!first.kit().isEmpty(), "the swordsman kit should not be empty");
        ItemStack weapon = first.kit().getFirst();
        ctx.assertTrue(ItemMarks.classWeapon(weapon).equals(Optional.of("swordsman")),
                "the first kit stack should be the swordsman's class weapon, got " + weapon);
        ctx.assertTrue(PlayerProfiles.of(server).get(player).kitGiven(),
                "the kit should be recorded as given in the profile");

        ClassChoice.Result second = choice.choose(server, player, "swordsman");
        ctx.assertTrue(second.outcome() == ClassChoice.Outcome.ALREADY_CHOSEN, "second pick should be ALREADY_CHOSEN, got " + second.outcome());
        ctx.assertTrue(second.kit().isEmpty(), "a second pick must not hand out the kit again");

        ctx.assertTrue(choice.reset(server, player), "reset should forget the pick");
        ctx.assertTrue(choice.classOf(server, player).isEmpty(), "after reset there should be no class");
        ClassChoice.Result again = choice.choose(server, player, "swordsman");
        ctx.assertTrue(again.outcome() == ClassChoice.Outcome.CHOSEN && !again.kit().isEmpty(),
                "after reset the pick and kit should work again");
        choice.reset(server, player);
        ctx.succeed();
    }

    @GameTest
    public void lockedAndUnknownClassesAreRefusedAndNothingIsStored(GameTestHelper ctx) {
        MinecraftServer server = ctx.getLevel().getServer();
        UUID player = UUID.randomUUID();
        ClassChoice.Result locked = choice().choose(server, player, "mage");
        ctx.assertTrue(locked.outcome() == ClassChoice.Outcome.LOCKED, "mage should be LOCKED, got " + locked.outcome());
        ClassChoice.Result unknown = choice().choose(server, player, "bard");
        ctx.assertTrue(unknown.outcome() == ClassChoice.Outcome.UNKNOWN, "bard should be UNKNOWN, got " + unknown.outcome());
        ctx.assertTrue(locked.kit().isEmpty() && unknown.kit().isEmpty(), "a refused pick must not hand out items");
        ctx.assertTrue(choice().classOf(server, player).isEmpty(), "a refused pick must not be stored");
        ctx.succeed();
    }

    @GameTest
    public void profilesSurviveSaving(GameTestHelper ctx) {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        PlayerProfiles before = new PlayerProfiles(Map.of(
                a, PlayerProfile.EMPTY.withClass("swordsman").withKitGiven(true),
                b, PlayerProfile.EMPTY.withClass("swordsman").withMoney("gold", 70).withUnlock("weapon_max")
                        .withSection(WeaponState.SECTION, new WeaponState(3, true))));
        Tag saved = PlayerProfiles.CODEC.encodeStart(NbtOps.INSTANCE, before).getOrThrow();
        PlayerProfiles after = PlayerProfiles.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
        ctx.assertTrue(after.get(a).equals(before.get(a)) && after.get(b).equals(before.get(b)),
                "saved profiles should read back the same: " + saved);
        ctx.assertTrue(saved.toString().contains("version"), "saved profiles should carry their version: " + saved);
        ctx.succeed();
    }
}
