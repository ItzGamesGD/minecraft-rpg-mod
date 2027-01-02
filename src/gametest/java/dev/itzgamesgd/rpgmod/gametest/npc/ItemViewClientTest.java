package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.combat.ClassScreen;
import dev.itzgamesgd.rpgmod.client.ui.NoticeHud;
import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.core.item.Keepsakes;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.gametest.ui.SkillInputs;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.rune.Runes;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;

/**
 * Decision 0092: the swords, the violet stone, the waypoint and the class armor as models, in the hand, on the body, in the
 * windows and on the ground. Opt-in with {@code -Drpgmod.itemview=true}, one of its parts with
 * {@code -Drpgmod.itemview.part=swords|classes|stone|hold|grip|blades}. {@code grip} is only what
 * the player sees of their own hand, at rest, in a swing and in every skill of a rune, {@code hold} shows how things lie in the hand, those of
 * {@code -Drpgmod.itemview.hold=<item model>,<item model>} beside each other.
 */
public final class ItemViewClientTest implements FabricClientGameTest {
    private static final List<String> RUNES = List.of("fire_1", "fire_2", "lightning_1", "lightning_2", "wind_1", "wind_2", "ice_1", "ice_2");

    private ClientGameTestContext context;
    private TestDedicatedServerContext server;
    private TestDedicatedServerConnection connection;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.itemview")) {
            System.out.println("RPG_ITEMVIEW_SKIPPED (set -Drpgmod.itemview=true to run)");
            return;
        }
        this.context = context;
        String part = System.getProperty("rpgmod.itemview.part", "");
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "peaceful");
             TestDedicatedServerConnection joined = started.connect()) {
            server = started;
            connection = joined;
            context.waitFor(c -> c.player != null && c.level != null);
            run("time set 6000", "weather clear", "gamerule show_advancement_messages false");
            if (part.isEmpty() || part.equals("classes")) classes();
            run("execute as @a run rpgmod class choose swordsman", "rpgmod unlock give @a first_skill");
            context.waitTicks(40);
            if (part.isEmpty() || part.equals("swords")) swords();
            if (part.equals("hold")) hold(System.getProperty("rpgmod.itemview.hold", "minecraft:iron_sword,rpgmod:swordsman_sword").split(","));
            if (part.equals("grip")) grip();
            if (part.equals("blades")) blades(System.getProperty("rpgmod.itemview.hold", String.join(",", RUNES)).split(","));
            if (part.isEmpty() || part.equals("stone")) stone();
            System.out.println("RPG_ITEMVIEW_COMPLETE");
        }
    }

    /** The figure of every class in the window, then what it wears on someone who stands, runs and sneaks. */
    private void classes() {
        for (String name : new String[] {"기사", "성기사", "도적"}) {
            server.runOnServer(s -> RpgScreens.open(RpgWorldView.player(s), ClassSelection.current().screen(), ClassSelection.current().view()));
            context.waitFor(c -> c.gui.screen() instanceof ClassScreen);
            context.waitTicks(5);
            ScreenClicks.click(context, name);
            context.waitTicks(5);
            context.runOnClient(c -> c.gui.toastManager().clear());
            context.waitTicks(1);
            context.takeScreenshot("class-" + switch (name) { case "기사" -> "knight"; case "성기사" -> "paladin"; default -> "rogue"; });
            context.runOnClient(c -> c.gui.setScreen(null));
            context.waitTicks(5);
        }
        for (String id : new String[] {"swordsman", "paladin", "rogue"}) {
            server.runOnServer(s -> {
                ServerPlayer player = RpgWorldView.player(s);
                player.getInventory().clearContent();
                var shown = ClassSelection.current().view().classes().stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
                player.setItemInHand(InteractionHand.MAIN_HAND, shown.weapon().copy());
                for (ItemStack piece : shown.outfit()) player.setItemSlot(player.getEquipmentSlotForItem(piece), piece.copy());
            });
            context.waitTicks(20);
            context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
            shot("worn-" + id + "-front");
            context.getInput().holdKeyFor(options -> options.keyShift, 8);
            context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            context.getInput().holdKey(options -> options.keyUp);
            context.waitTicks(9);
            context.takeScreenshot("worn-" + id + "-walking");
            context.getInput().releaseKey(options -> options.keyUp);
            context.getInput().holdKey(options -> options.keyShift);
            context.waitTicks(8);
            context.takeScreenshot("worn-" + id + "-sneaking");
            context.getInput().releaseKey(options -> options.keyShift);
            context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
            shot("worn-" + id + "-hand");
        }
        server.runOnServer(s -> RpgWorldView.player(s).getInventory().clearContent());
    }

    private void swords() {
        for (int tier = 0; tier < 2; tier++) sword(tier, "");
        server.runOnServer(s -> {
            for (String rune : RUNES) GearModule.runes().give(RpgWorldView.player(s), rune);
        });
        for (int tier = 0; tier < 2; tier++) {
            // The better runes need the better sword.
            for (String rune : RUNES) if (tier == 1 || rune.endsWith("1")) sword(tier, rune);
        }
        run("execute as @a run rpgmod smith set 3", "execute as @a run rpgmod smith crack");
        context.waitTicks(25);
        shot("sword-cracked");
        context.getInput().pressKey(options -> options.keyAttack);
        context.waitTicks(3);
        context.takeScreenshot("sword-cracked-swing");
    }

    /** In the hand, then in the hand of someone else. */
    private void sword(int tier, String rune) {
        server.runOnServer(s -> {
            ServerPlayer player = RpgWorldView.player(s);
            GearModule.smithing().set(player, new WeaponState(tier, 0, false));
            if (rune.isEmpty()) return;
            Runes.Outcome worn = GearModule.runes().wear(player, rune);
            if (worn != Runes.Outcome.DONE) throw new AssertionError(rune + ": " + worn);
        });
        context.waitTicks(25);
        String name = (tier == 0 ? "sword-e" : "sword-d") + (rune.isEmpty() ? "" : "-" + rune);
        shot(name);
        context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        context.waitTicks(5);
        shot(name + "-third");
        context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
    }

    /** In a row of figures from the side and from the front, then in the player's own hand, still and in the middle of a strike. */
    private void hold(String[] models) {
        run("execute at @p run fill ~-12 ~ ~-8 ~12 ~6 ~16 minecraft:air", "execute at @p run fill ~-12 ~-1 ~-8 ~12 ~-1 ~16 minecraft:smooth_stone", "execute as @p at @s run tp @s ~ ~ ~ 0 0",
                "effect give @p minecraft:night_vision infinite 0 true");
        for (int turn : new int[] {90, 180, 0}) {
            for (int i = 0; i < models.length; i++) {
                double x = ((models.length - 1) / 2.0 - i) * 1.5;
                run("execute at @p run summon minecraft:mannequin ~" + x + " ~ ~" + (1.6 + models.length * 0.5) + " {Rotation:[" + turn + "f,0f],immovable:1b,hide_description:1b,equipment:{mainhand:{id:\"minecraft:diamond_sword\",count:1,components:{\"minecraft:item_model\":\"" + models[i] + "\"}}}}");
            }
            context.waitTicks(20);
            shot("hold-row-" + turn);
            server.runOnServer(s -> RpgWorldView.player(s).level().getEntitiesOfClass(Mannequin.class, RpgWorldView.player(s).getBoundingBox().inflate(30)).forEach(figure -> figure.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true)));
            for (int tick = 1; tick <= 6; tick++) {
                context.waitTick();
                context.takeScreenshot("hold-row-" + turn + "-strike-" + tick);
            }
            run("kill @e[type=minecraft:mannequin]");
            context.waitTicks(5);
        }
        // The game's own things swing as the game has them, the class weapon in a way of its own.
        for (int tier = 0; tier < 2; tier++) {
            WeaponState state = new WeaponState(tier, 0, false);
            server.runOnServer(s -> GearModule.smithing().set(RpgWorldView.player(s), state));
            held("hold-own-" + tier);
        }
        context.getInput().pressKey(InputConstants.KEY_K);
        context.waitTicks(10);
        shot("hold-window");
        context.runOnClient(c -> c.gui.setScreen(null));
        context.waitTicks(5);
        for (String model : models) {
            run("item replace entity @p weapon.mainhand with minecraft:diamond_sword[minecraft:item_model=\"" + model + "\"]");
            held("hold-" + model.substring(model.indexOf(':') + 1).replace('/', '-'));
        }
    }

    /** What lives on the blades of these runes' swords (decision 0103): some moments of each, in a row, in the player's hand and in a window. */
    private void blades(String[] runes) {
        run("execute at @p run fill ~-12 ~ ~-8 ~12 ~6 ~16 minecraft:air", "execute at @p run fill ~-12 ~-1 ~-8 ~12 ~-1 ~16 minecraft:smooth_stone", "execute as @p at @s run tp @s ~ ~ ~ 0 0");
        // With an empty hand, or the player's own sword would hide some of them.
        context.getInput().pressKey(InputConstants.KEY_9);
        for (int turn : new int[] {180, 90}) {
            for (int i = 0; i < runes.length; i++) {
                double x = ((runes.length - 1) / 2.0 - i) * 1.6;
                run("execute at @p run summon minecraft:mannequin ~" + x + " ~ ~" + (1.2 + runes.length * 0.45) + " {Rotation:[" + turn + "f,0f],immovable:1b,hide_description:1b,equipment:{mainhand:{id:\"minecraft:diamond_sword\",count:1,components:{\"minecraft:item_model\":\"rpgmod:swordsman_sword_" + runes[i] + "\"}}}}");
            }
            context.waitTicks(20);
            shot("blades-row-" + turn);
            for (int moment = 1; moment < 4; moment++) {
                context.waitTicks(3);
                context.takeScreenshot("blades-row-" + turn + "-" + moment);
            }
            if (turn == 90) {
                run("time set 18000");
                shot("blades-row-night");
                run("time set 6000");
            }
            run("kill @e[type=minecraft:mannequin]");
            context.waitTicks(5);
        }
        context.getInput().pressKey(InputConstants.KEY_1);
        for (String rune : runes) {
            run("item replace entity @p weapon.mainhand with minecraft:diamond_sword[minecraft:item_model=\"rpgmod:swordsman_sword_" + rune + "\"]");
            context.waitTicks(15);
            shot("blade-" + rune);
            for (int moment = 1; moment < 4; moment++) {
                context.waitTicks(3);
                context.takeScreenshot("blade-" + rune + "-" + moment);
            }
            for (int tick = 1; tick <= Integer.getInteger("rpgmod.itemview.moving", 0); tick++) {
                context.waitTick();
                context.takeScreenshot("blade-" + rune + "-moving-" + tick);
            }
            context.getInput().pressKey(options -> options.keyAttack);
            for (int tick = 1; tick <= 4; tick++) {
                context.waitTick();
                context.takeScreenshot("blade-" + rune + "-strike-" + tick);
            }
            for (CameraType camera : new CameraType[] {CameraType.THIRD_PERSON_BACK, CameraType.THIRD_PERSON_FRONT}) {
                context.runOnClient(c -> c.options.setCameraType(camera));
                context.waitTicks(10);
                String from = camera == CameraType.THIRD_PERSON_BACK ? "back" : "front";
                context.takeScreenshot("blade-" + rune + "-" + from);
                // Tick after tick, for a moving picture.
                for (int tick = 1; tick <= Integer.getInteger("rpgmod.itemview.moving", 0); tick++) {
                    context.waitTick();
                    context.takeScreenshot("blade-" + rune + "-" + from + "-moving-" + tick);
                }
            }
            context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
        }
        run("clear @a");
        for (String rune : runes) run("give @a minecraft:firework_star[minecraft:item_model=\"rpgmod:swordsman_sword_" + rune + "\"]");
        context.waitTicks(10);
        context.getInput().pressKey(options -> options.keyInventory);
        context.waitFor(c -> c.gui.screen() instanceof InventoryScreen);
        context.waitTicks(10);
        context.takeScreenshot("blades-window");
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
    }

    /** How the sword rests, swings, goes through each rune's skills, and takes a rune in first person. */
    private void grip() {
        run("execute at @p run fill ~-12 ~ ~-8 ~12 ~6 ~16 minecraft:air", "execute at @p run fill ~-12 ~-1 ~-8 ~12 ~-1 ~16 minecraft:smooth_stone", "execute as @p at @s run tp @s ~ ~ ~ 0 0",
                "rpgmod level set @p 5", "gamemode creative @p");
        for (String rune : System.getProperty("rpgmod.itemview.hold", "-,fire_2").split(",")) {
            boolean plain = rune.equals("-");
            server.runOnServer(s -> {
                ServerPlayer player = RpgWorldView.player(s);
                GearModule.smithing().set(player, new WeaponState(plain ? 0 : 1, 0, false));
                if (plain) return;
                GearModule.runes().give(player, rune);
                GearModule.runes().wear(player, rune);
            });
            if (!plain) frames("grip-" + rune + "-takes", 9, 4);
            context.waitTicks(30);
            shot("grip-" + rune);
            context.getInput().pressKey(options -> options.keyAttack);
            frames("grip-" + rune + "-cut", 5, 1);
            for (int slot = 0; slot < 3; slot++) {
                run("rpgmod skills reset @p", "execute as @a run rpgmod mana 200");
                context.waitTicks(10);
                SkillInputs.press(context, slot);
                frames("grip-" + rune + "-skill-" + (slot + 1), 7, 2);
                context.waitTicks(30);
            }
        }
    }

    private void frames(String name, int many, int every) {
        for (int i = 1; i <= many; i++) {
            context.waitTicks(every);
            context.takeScreenshot(name + "-" + i);
        }
    }

    private void held(String name) {
        for (CameraType camera : CameraType.values()) {
            context.runOnClient(c -> c.options.setCameraType(camera));
            context.waitTicks(15);
            String from = name + "-" + camera.ordinal();
            shot(from);
            context.getInput().pressKey(options -> options.keyAttack);
            for (int tick = 1; tick <= 5; tick++) {
                context.waitTick();
                context.takeScreenshot(from + "-strike-" + tick);
            }
        }
        context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
    }

    private void stone() {
        server.runOnServer(s -> {
            Keepsakes.give(RpgWorldView.player(s), "violet_stone");
            for (String item : new String[] {"knight_helmet", "paladin_mace", "paladin_shield", "swordsman_sword_ascended"}) {
                RpgWorldView.command(s, "give @a minecraft:firework_star[minecraft:item_model=\"rpgmod:" + (item.endsWith("ascended") ? "swordsman_sword" : item) + "\"]");
            }
            RpgWorldView.command(s, "execute as @a run rpgmod smith set 0");
        });
        context.waitTicks(20);
        context.getInput().pressKey(options -> options.keyInventory);
        context.waitFor(c -> c.gui.screen() instanceof InventoryScreen);
        context.waitTicks(10);
        context.runOnClient(c -> c.gui.toastManager().clear());
        context.waitTicks(1);
        context.takeScreenshot("inventory");
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        server.runOnServer(s -> {
            ServerPlayer player = RpgWorldView.player(s);
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.setItemInHand(InteractionHand.MAIN_HAND, Keepsakes.stack("violet_stone"));
            System.out.println("RPG_ITEMVIEW stone on " + BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()));
        });
        context.waitTicks(20);
        shot("stone-hand");
        waypoint();
    }

    private void waypoint() {
        var village = server.computeOnServer(s -> new RpgWorld().anchor(s, "forest_village").orElseThrow());
        server.runOnServer(s -> {
            RpgWorldView.player(s).getInventory().clearContent();
            // Past the story of the forest, so that nobody comes running into the pictures.
            for (int i = 0; i < 120; i++) RpgWorldView.command(s, "rpgmod quest skip @p");
        });
        RpgWorldView.go(server, connection, village.column(0, 7), 0, village.yaw(180), 4);
        // It is put there when someone comes near.
        context.waitTicks(60);
        for (int i = 0; i < 4; i++) {
            shot("waypoint-" + i);
            context.waitTicks(17);
        }
        run("time set 18000");
        shot("waypoint-night");
    }

    private void shot(String name) {
        // Notices would lie over what is to be seen.
        context.runOnClient(c -> {
            c.gui.toastManager().clear();
            NoticeHud.INSTANCE.show(Optional.empty());
        });
        RpgWorldView.shot(context, connection, name);
    }

    private void run(String... commands) {
        server.runOnServer(s -> {
            for (String command : commands) RpgWorldView.command(s, command);
        });
    }
}
