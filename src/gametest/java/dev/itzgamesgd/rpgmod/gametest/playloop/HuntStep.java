package dev.itzgamesgd.rpgmod.gametest.playloop;

import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;

/** Hunting (decision 0023): kill stand-in mobs and get money and materials until the next smithing is affordable. */
final class HuntStep implements PlayLoopStep {
    private static final int MOST_KILLS = 60;

    @Override
    public String id() {
        return "hunt";
    }

    @Override
    public String description() {
        return "재료 얻기: 몹을 잡아 돈과 쇳조각을 받고 첫 강화를 할 수 있을 만큼 모은다";
    }

    @Override
    public void run(PlayLoop loop) {
        // The loop runs in peaceful, where hostile mobs cannot appear.
        loop.command("difficulty easy");
        kill(loop);
        loop.client().waitTicks(6);
        loop.shot("reward");
        int kills = 1;
        while (!enough(loop) && kills < MOST_KILLS) {
            kill(loop);
            kills++;
        }
        loop.command("difficulty peaceful");
        if (!enough(loop)) throw new AssertionError(MOST_KILLS + " kills should be plenty for the first smithing");
        System.out.println("RPG_PLAYLOOP_HUNT kills until the first smithing: " + kills);
        loop.connection().waitForClientboundPackets();
        loop.client().setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
        loop.client().waitForScreen(InventoryScreen.class);
        loop.client().waitTicks(4);
        loop.shot("materials");
        loop.client().setScreen(() -> null);
        loop.client().waitTicks(4);
    }

    /** The cost of +1 in data/rpgmod/smithing/swordsman.json. */
    private static boolean enough(PlayLoop loop) {
        return loop.server().computeOnServer(s -> {
            ServerPlayer player = PlayLoop.player(s);
            return PlayerProfiles.of(s).get(player.getUUID()).money() >= 50 && Materials.count(player.getInventory(), "iron_scrap") >= 5;
        });
    }

    /** Hits as the player, on the server: this step is about the reward, not the fight. */
    private static void kill(PlayLoop loop) {
        loop.server().runOnServer(s -> {
            ServerPlayer player = PlayLoop.player(s);
            var zombie = EntityTypes.ZOMBIE.spawn(player.level(), new BlockPos(0, PlayLoop.FLOOR_Y + 1, 4), EntitySpawnReason.COMMAND);
            zombie.hurtServer(player.level(), player.level().damageSources().playerAttack(player), 1000);
        });
        loop.connection().waitForClientboundPackets();
        loop.client().waitTicks(1);
    }
}
