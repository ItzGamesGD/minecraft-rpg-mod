package dev.itzgamesgd.rpgmod.gametest.playloop;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.gear.SmithingScreen;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.AABB;

/**
 * One lap of the game with nothing handed out: hunt goblins with the sword until the first smithing is paid for, have it
 * done by the smith, and need fewer blows afterwards.
 */
final class LapStep implements PlayLoopStep {
    private static final int GROUND = PlayLoop.FLOOR_Y + 1;
    private static final int MOST_KILLS = 30;

    @Override
    public String id() {
        return "lap";
    }

    @Override
    public String description() {
        return "한 바퀴: 고블린을 잡아 모은 재료와 돈으로 대장장이에게 강화하고, 같은 고블린을 더 빨리 잡는다";
    }

    @Override
    public void run(PlayLoop loop) {
        loop.command("difficulty easy");
        loop.command("tp @a 0.5 " + GROUND + " 0.5 0 12");
        loop.client().runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
        int before = blowsToKill(loop, "fight");
        loop.shot("reward");
        int kills = 1;
        while (!enough(loop) && kills < MOST_KILLS) {
            blowsToKill(loop, null);
            kills++;
        }
        if (!enough(loop)) throw new AssertionError(MOST_KILLS + " kills should be plenty for the first smithing");

        loop.command("execute as @a at @s positioned ~ ~ ~2 rotated 180 0 run rpgmod npc summon royal_smith");
        loop.command("tp @a 0.5 " + GROUND + " 0.5 0 0");
        loop.connection().waitForClientboundPackets();
        loop.client().waitTicks(20);
        loop.client().getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        loop.client().waitFor(c -> c.gui.screen() != null);
        ScreenClicks.click(loop.client(), "검을 강화할게요");
        loop.client().waitFor(c -> c.gui.screen() instanceof SmithingScreen);
        loop.shot("smith");
        ScreenClicks.click(loop.client(), "+1 강화");
        loop.connection().waitForServerboundPackets();
        loop.client().waitTicks(4);
        loop.client().getInput().pressKey(InputConstants.KEY_ESCAPE);
        loop.client().waitFor(c -> c.gui.screen() == null);
        loop.command("kill @e[type=minecraft:mannequin]");

        loop.command("tp @a 0.5 " + GROUND + " 0.5 0 12");
        int after = blowsToKill(loop, null);
        loop.shot("stronger");
        loop.command("difficulty peaceful");
        System.out.println("RPG_PLAYLOOP_LAP kills " + kills + ", blows " + before + " then " + after);
        if (after >= before) throw new AssertionError("+1 should save a blow, " + before + " before and " + after + " after");
    }

    /** The cost of +1 in data/rpgmod/smithing/swordsman.json. */
    private static boolean enough(PlayLoop loop) {
        return loop.server().computeOnServer(s -> {
            ServerPlayer player = PlayLoop.player(s);
            return PlayerProfiles.of(s).get(player.getUUID()).money(Currencies.GOLD) >= 50 && Materials.count(player.getInventory(), "iron_scrap") >= 5;
        });
    }

    /** Kills a goblin that stands still with real clicks at full strength, and counts them. */
    private static int blowsToKill(PlayLoop loop, String shot) {
        loop.server().runOnServer(s -> {
            Goblin goblin = Goblins.type(Goblin.Kind.MOSSEAR).spawn(PlayLoop.player(s).level(), new BlockPos(0, GROUND, 2), EntitySpawnReason.COMMAND);
            goblin.setNoAi(true);
            goblin.snapTo(0.5, GROUND, 2.6, 180, 0);
            goblin.setYBodyRot(180);
            goblin.setYHeadRot(180);
        });
        loop.connection().waitForClientboundPackets();
        for (int blows = 1; blows <= 10; blows++) {
            loop.client().waitTicks(14);
            loop.client().getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            loop.client().waitTicks(2);
            loop.connection().waitForServerboundPackets();
            if (blows == 1 && shot != null) loop.shot(shot);
            boolean dead = loop.server().computeOnServer(s -> PlayLoop.player(s).level()
                    .getEntitiesOfClass(Goblin.class, new AABB(-3, 95, -3, 4, 110, 8), g -> g.isAlive()).isEmpty());
            if (dead) {
                loop.connection().waitForClientboundPackets();
                return blows;
            }
        }
        throw new AssertionError("ten blows should be enough for a goblin");
    }
}
