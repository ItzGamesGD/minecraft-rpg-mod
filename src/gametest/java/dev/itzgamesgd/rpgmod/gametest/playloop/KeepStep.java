package dev.itzgamesgd.rpgmod.gametest.playloop;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.gear.bound.BoundItems;
import net.minecraft.client.gui.screens.DeathScreen;

/** The class weapon stays (decision 0025): the drop key and death, as a real client does them. */
final class KeepStep implements PlayLoopStep {
    @Override
    public String id() {
        return "keep";
    }

    @Override
    public String description() {
        return "무기 귀속: Q로 버리거나 죽어도 직업 무기는 남는다";
    }

    @Override
    public void run(PlayLoop loop) {
        loop.client().runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
        loop.client().waitTicks(4);
        expectSword(loop, "before");
        loop.client().getInput().pressKey(InputConstants.KEY_Q);
        loop.client().waitTicks(10);
        loop.connection().waitForClientboundPackets();
        expectSword(loop, "after Q");
        loop.shot("drop-key");

        loop.command("kill @a");
        loop.client().waitForScreen(DeathScreen.class);
        loop.client().runOnClient(c -> {
            c.player.respawn();
            c.gui.setScreen(null);
        });
        loop.client().waitFor(c -> c.player != null && c.player.isAlive() && c.gui.screen() == null);
        loop.client().waitTicks(20);
        loop.connection().waitForClientboundPackets();
        expectSword(loop, "after death");
        loop.shot("after-death");
    }

    /** On the server and on the client's copy, which the player actually sees. */
    private static void expectSword(PlayLoop loop, String when) {
        boolean server = loop.server().computeOnServer(s -> BoundItems.isBound(PlayLoop.player(s).getInventory().getItem(0)));
        boolean client = loop.client().computeOnClient(c -> BoundItems.isBound(c.player.getInventory().getItem(0)));
        if (!server || !client) throw new AssertionError(when + ": the sword should be in slot 1, server " + server + ", client " + client);
    }
}
