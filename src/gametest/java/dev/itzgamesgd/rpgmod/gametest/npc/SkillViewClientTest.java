package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.combat.skill.SkillHud;
import dev.itzgamesgd.rpgmod.client.combat.status.StatusScreen;
import dev.itzgamesgd.rpgmod.combat.fight.Effect;
import dev.itzgamesgd.rpgmod.combat.skill.SkillMotion;
import dev.itzgamesgd.rpgmod.combat.skill.Skills;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.gametest.ui.SkillInputs;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.rune.Runes;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.Vec3;

/** Decisions 0049 and 0101 in a real world: the skills by their keys and from all sides, what comes before them, and their page. Opt-in with {@code -Drpgmod.skillview=true}. */
public final class SkillViewClientTest implements FabricClientGameTest {
    private static final SkillMotion[] MOTIONS = {
            new SkillMotion(0, SkillMotion.Kind.SMASH, List.of(8), 16), new SkillMotion(0, SkillMotion.Kind.SWEEP, List.of(5), 15), new SkillMotion(0, SkillMotion.Kind.CALL, List.of(14), 26),
            new SkillMotion(0, SkillMotion.Kind.THRUST, List.of(6), 14), new SkillMotion(0, SkillMotion.Kind.SCOOP, List.of(7), 18), new SkillMotion(0, SkillMotion.Kind.WHIRL, List.of(7, 14), 26),
            new SkillMotion(0, SkillMotion.Kind.PLANT, List.of(8, 18), 34), new SkillMotion(0, SkillMotion.Kind.KINDLE, List.of(9), 18), new SkillMotion(0, SkillMotion.Kind.DOUBLE, List.of(5, 10), 16),
            new SkillMotion(0, SkillMotion.Kind.RISE, List.of(3), 24), new SkillMotion(0, SkillMotion.Kind.DIVE, List.of(14), 14), new SkillMotion(0, SkillMotion.Kind.LAND, List.of(1), 12)};
    private ClientGameTestContext context;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.skillview")) {
            System.out.println("RPG_SKILLVIEW_SKIPPED (set -Drpgmod.skillview=true to run)");
            return;
        }
        this.context = context;
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "normal");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(6));
            run(server, "execute as @a run rpgmod class choose swordsman", "rpgmod unlock give @a first_skill", "execute at @p run fill ~-6 ~ ~-3 ~6 ~4 ~12 minecraft:air",
                    "execute at @p run fill ~-6 ~-1 ~-3 ~6 ~-1 ~12 minecraft:grass_block", "execute as @p at @s run tp @s ~ ~ ~ 0 12");
            RpgWorldView.shot(context, connection, "skillview-01-level-1");
            // One step a block high in the way of the leap.
            run(server, "execute at @p run fill ~-6 ~ ~3 ~6 ~ ~12 minecraft:grass_block", "rpgmod level give @p 1000", "execute as @a run rpgmod mana 200");
            run(server, "execute at @p run summon rpgmod:mossear_goblin ~ ~1 ~4.6 {NoAI:1b,Rotation:[180f,0f]}");
            context.waitTicks(20);
            Vec3 from = context.computeOnClient(c -> c.player.position());
            SkillInputs.press(context, 0);
            frames("skillview-02-leap", 4, 3);
            context.waitTicks(16);
            Vec3 to = context.computeOnClient(c -> c.player.position());
            System.out.println("RPG_SKILLVIEW_LEAP from " + from + " to " + to);
            if (to.z - from.z < 2 || to.z - from.z > 4.2 || to.y - from.y != 1) throw new AssertionError("up to the goblin and one step up, went from " + from + " to " + to);
            if (swapped(context)) throw new AssertionError("the sword has changed hands");

            // "bodies", a rune such as "fire_1", "looks" or "keys" of {@code -Drpgmod.skillview.part}, or both.
            String part = System.getProperty("rpgmod.skillview.part", "");
            if (part.equals("bodies")) {
                bodies(server, from);
                System.out.println("RPG_SKILLVIEW_COMPLETE");
                return;
            }
            if (part.matches("(fire|lightning|wind|ice)_\\d")) {
                rune(server, from, part);
                System.out.println("RPG_SKILLVIEW_COMPLETE");
                return;
            }
            if (!part.equals("keys")) for (CameraType camera : new CameraType[] {CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_BACK, CameraType.THIRD_PERSON_FRONT}) {
                context.runOnClient(c -> c.options.setCameraType(camera));
                String how = switch (camera) {
                    case FIRST_PERSON -> "own";
                    case THIRD_PERSON_BACK -> "back";
                    default -> "front";
                };
                for (int slot = 0; slot < 3; slot++) {
                    run(server, "kill @e[type=rpgmod:mossear_goblin]", "kill @e[type=item]", "rpgmod skills reset @p", "execute as @a run rpgmod mana 200",
                            "execute as @p at @s run tp @s " + from.x + " " + (from.y + 1) + " " + (from.z + 5) + " 0 14");
                    if (slot == 2) goblins(server, 0, 3, 2.5, 3.5, -2.5, 3, -2, -1.5);
                    else goblins(server, 0, slot == 0 ? 4 : 2.6, 2, 3, -2, 3);
                    context.waitTicks(20);
                    SkillInputs.press(context, slot);
                    frames("skillview-" + how + "-" + (slot + 1), slot == 2 ? 9 : 6, 2);
                    context.waitTicks(30);
                }
            }
            context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
            if (part.equals("looks")) {
                System.out.println("RPG_SKILLVIEW_COMPLETE");
                return;
            }

            // A door is opened, and nothing leaps at it.
            run(server, "kill @e[type=rpgmod:mossear_goblin]", "rpgmod skills reset @p", "execute as @a run rpgmod mana 200", "execute at @p run setblock ~ ~ ~2 minecraft:oak_door[facing=south,half=lower]",
                    "execute at @p run setblock ~ ~1 ~2 minecraft:oak_door[facing=south,half=upper]");
            context.waitTicks(20);
            Vec3 before = context.computeOnClient(c -> c.player.position());
            SkillInputs.press(context, 0);
            context.waitTicks(15);
            context.takeScreenshot("skillview-door");
            boolean open = context.computeOnClient(c -> c.level.getBlockState(c.player.blockPosition().south(2)).getValue(DoorBlock.OPEN));
            if (!open || context.computeOnClient(c -> c.player.position()).distanceTo(before) > 0.1) throw new AssertionError("the door should open and nobody leap");
            // Nor at whoever may be talked with.
            run(server, "execute at @p run fill ~ ~ ~2 ~ ~1 ~2 minecraft:air", "execute at @p run summon minecraft:villager ~ ~ ~2 {NoAI:1b}");
            context.waitTicks(20);
            SkillInputs.press(context, 0);
            context.waitTicks(15);
            if (context.computeOnClient(c -> c.gui.screen() != null)) context.setScreen(() -> null);
            if (server.computeOnServer(s -> !ready(s, 0))) throw new AssertionError("a click on a villager is no skill");
            run(server, "kill @e[type=minecraft:villager]");
            // With something else in the hand both keys are the game's again.
            context.getInput().pressKey(InputConstants.KEY_2);
            run(server, "item replace entity @p hotbar.1 with minecraft:torch 3");
            context.waitTicks(5);
            context.getInput().pressKey(InputConstants.KEY_F);
            context.waitTicks(5);
            if (!context.computeOnClient(c -> c.player.getOffhandItem().is(Items.TORCH))) throw new AssertionError("F changes hands without the weapon");
            context.getInput().pressKey(InputConstants.KEY_F);
            context.waitTicks(5);
            context.getInput().pressKey(InputConstants.KEY_1);
            context.waitTicks(5);
            // On keys of its own the first does not ask what is there.
            context.runOnClient(c -> {
                KeyMapping.get("key.rpgmod.skill.1").setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_Z));
                KeyMapping.get("key.rpgmod.skill.3").setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_C));
                KeyMapping.resetMapping();
            });
            context.waitTicks(5);
            context.takeScreenshot("skillview-other-keys");
            for (int slot = 0; slot < 3; slot++) {
                run(server, "rpgmod skills reset @p", "execute as @a run rpgmod mana 200");
                context.waitTicks(25);
                context.getInput().pressKey(new int[] {InputConstants.KEY_Z, InputConstants.KEY_F, InputConstants.KEY_C}[slot]);
                context.waitTicks(4);
                int pressed = slot;
                if (server.computeOnServer(s -> ready(s, pressed))) throw new AssertionError("skill " + (slot + 1) + " on its other key");
            }
            context.runOnClient(c -> {
                for (int slot = 1; slot <= 3; slot++) KeyMapping.get("key.rpgmod.skill." + slot).setKey(KeyMapping.get("key.rpgmod.skill." + slot).getDefaultKey());
                KeyMapping.resetMapping();
            });
            context.waitTicks(40);

            run(server, "execute as @a run rpgmod mana 10");
            context.waitTicks(8);
            context.takeScreenshot("skillview-no-mana");
            int slots = context.computeOnClient(c -> SkillHud.INSTANCE.shown().orElseThrow().slots().size());
            if (slots != 3) throw new AssertionError("three skills beside the hotbar, not " + slots);

            context.getInput().pressKey(InputConstants.KEY_K);
            context.waitFor(c -> c.gui.screen() instanceof StatusScreen);
            ScreenClicks.click(context, "스킬");
            ScreenClicks.click(context, "+");
            context.waitTicks(10);
            context.takeScreenshot("skillview-page");
            System.out.println("RPG_SKILLVIEW_COMPLETE");
        }
    }

    private static boolean ready(MinecraftServer s, int slot) {
        ServerPlayer player = RpgWorldView.player(s);
        return Skills.current().bar(player).orElseThrow().slots().get(slot).readyAt() <= player.level().getGameTime();
    }

    private static boolean swapped(ClientGameTestContext context) {
        return context.computeOnClient(c -> !c.player.getOffhandItem().isEmpty());
    }

    /** As it goes on: so many pictures, this many ticks apart. */
    private void frames(String name, int many, int apart) {
        for (int i = 1; i <= many; i++) {
            context.takeScreenshot(name + "-" + i);
            context.waitTicks(apart);
        }
    }

    /** Decision 0102: the three skills of a rune, from the eyes and from behind, and two blows after each that waits in the sword. */
    private void rune(TestDedicatedServerContext server, Vec3 from, String rune) {
        run(server, "kill @e[type=rpgmod:mossear_goblin]", "execute as @a run rpgmod smith set 0 2", "execute as @p at @s run fill ~-6 ~ ~2 ~6 ~ ~12 minecraft:air",
                // Nothing overhead for whoever leaps up.
                "execute as @p at @s run fill ~-6 ~3 ~-6 ~6 ~14 ~14 minecraft:air", "execute as @p at @s run tp @s " + from.x + " " + (from.y + 1) + " " + (from.z + 5) + " 0 14");
        server.runOnServer(s -> {
            ServerPlayer player = RpgWorldView.player(s);
            GearModule.runes().give(player, rune);
            RpgWorldView.command(s, "rpgmod level set @p 10");
        });
        // Whoever fights may not change it.
        context.waitTicks(130);
        server.runOnServer(s -> {
            if (GearModule.runes().wear(RpgWorldView.player(s), rune) != Runes.Outcome.DONE) throw new AssertionError("cannot wear " + rune);
        });
        for (CameraType camera : new CameraType[] {CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_BACK}) {
            context.runOnClient(c -> c.options.setCameraType(camera));
            String how = camera == CameraType.FIRST_PERSON ? "own" : "back";
            for (int slot = 0; slot < 3; slot++) {
                run(server, "kill @e[type=rpgmod:mossear_goblin]", "kill @e[type=item]", "rpgmod skills reset @p", "execute as @a run rpgmod mana 200",
                        "execute as @p at @s run tp @s " + from.x + " " + (from.y + 1) + " " + (from.z + 5) + " 0 14");
                goblins(server, 0, 3, 2.2, 3.6, -2.2, 3.8, 0.8, 6.5, -2.5, -1.5);
                // So that they are still there to burn and to be held.
                run(server, "execute as @e[type=rpgmod:mossear_goblin] run attribute @s minecraft:max_health base set 400",
                        "execute as @e[type=rpgmod:mossear_goblin] run data merge entity @s {Health:400f,CustomNameVisible:0b}");
                // Wind has to be able to move them.
                if (rune.startsWith("wind")) run(server, "execute as @e[type=rpgmod:mossear_goblin] run attribute @s minecraft:movement_speed base set 0",
                        "execute as @e[type=rpgmod:mossear_goblin] run data merge entity @s {NoAI:0b}");
                context.waitTicks(rune.startsWith("wind") ? 5 : 25);
                SkillInputs.press(context, slot);
                boolean twice = slot == 2 && rune.equals("wind_1");
                frames("skillview-" + rune + "-" + how + "-" + (slot + 1), twice ? 5 : 14, 2);
                if (twice) {
                    // The second press, looking at them from above.
                    context.runOnClient(c -> c.player.setXRot(48));
                    SkillInputs.press(context, slot);
                    frames("skillview-" + rune + "-" + how + "-again", 14, 2);
                }
                if (slot == 0 && rune.equals("fire_2") || slot == 1 && (rune.equals("lightning_1") || rune.equals("ice_1"))) for (int blow = 1; blow <= 2; blow++) {
                    context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                    frames("skillview-" + rune + "-" + how + "-" + (slot + 1) + "-blow-" + blow, 6, 2);
                    context.waitTicks(6);
                }
                context.waitTicks(40);
            }
        }
        context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
    }

    /** Four figures that go through each motion, from the front, both sides and behind. */
    private void bodies(TestDedicatedServerContext server, Vec3 from) {
        run(server, "kill @e[type=rpgmod:mossear_goblin]", "execute as @p at @s run tp @s " + from.x + " " + (from.y + 1) + " " + (from.z + 5) + " 0 10");
        for (int i = 0; i < 4; i++) {
            run(server, "execute at @p run summon minecraft:mannequin ~" + (3 - 2 * i) + " ~ ~4 {immovable:1b,hide_description:1b,CustomNameVisible:0b,Rotation:[" + (180 + 90 * i) + "f,0f],Tags:[\"body\"]}");
        }
        run(server, "execute as @e[tag=body] run item replace entity @s weapon.mainhand from entity @p weapon.mainhand", "clear @p");
        context.getInput().pressKey(InputConstants.KEY_F1);
        context.waitTicks(20);
        for (SkillMotion motion : MOTIONS) {
            server.runOnServer(s -> {
                ServerPlayer player = RpgWorldView.player(s);
                for (Entity body : player.level().getEntities(player, player.getBoundingBox().inflate(9), e -> e.entityTags().contains("body"))) {
                    ServerPlayNetworking.send(player, new SkillMotion(body.getId(), motion.kind(), motion.strikes(), motion.ticks()));
                }
            });
            if (motion.kind() == SkillMotion.Kind.THRUST) {
                context.waitTicks(motion.strikes().getFirst());
                server.runOnServer(s -> {
                    ServerPlayer player = RpgWorldView.player(s);
                    for (Entity body : player.level().getEntities(player, player.getBoundingBox().inflate(9), e -> e.entityTags().contains("body"))) {
                        for (Effect.Kind kind : new Effect.Kind[] {Effect.Kind.THRUST, Effect.Kind.RUSH, Effect.Kind.PIERCE}) {
                            new Effect(kind, body.getId(), body.getId(), body.getEyePosition().add(0, -0.45, 0), body.getYRot(), 0, 0, 4.4F, 1.2F, 0xFF8A3C, kind == Effect.Kind.PIERCE ? "ring_fire" : kind.name().toLowerCase(java.util.Locale.ROOT) + "_fire").show(player.level());
                        }
                    }
                });
            }
            frames("skillview-body-" + motion.kind().name().toLowerCase(java.util.Locale.ROOT), motion.ticks() / 2 + 1, 2);
            context.waitTicks(15);
        }
    }

    /** Standing still, at these places beside and ahead of the player. */
    private static void goblins(TestDedicatedServerContext server, double... places) {
        for (int i = 0; i < places.length; i += 2) {
            run(server, "execute at @p run summon rpgmod:mossear_goblin ~" + places[i] + " ~ ~" + places[i + 1] + " {NoAI:1b,Rotation:[180f,0f]}");
        }
    }

    private static void run(TestDedicatedServerContext server, String... commands) {
        server.runOnServer(s -> {
            for (String command : commands) RpgWorldView.command(s, command);
        });
    }
}
