package dev.itzgamesgd.rpgmod.gametest.playloop;

import dev.itzgamesgd.rpgmod.RpgMod;
import dev.itzgamesgd.rpgmod.RpgModules;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.GameType;

/** Joined the world: the mod is loaded with every feature module, the gray platform is built, first look. */
final class JoinWorldStep implements PlayLoopStep {
    @Override
    public String id() {
        return "join";
    }

    @Override
    public String description() {
        return "접속 직후: 모드와 기능 모듈이 켜졌는지 확인하고 회색 시험장에 선다";
    }

    @Override
    public void run(PlayLoop loop) {
        if (!FabricLoader.getInstance().isModLoaded(RpgIds.MOD_ID)) {
            throw new AssertionError(RpgIds.MOD_ID + " is not loaded in the play loop client");
        }
        List<String> expected = RpgModules.all().stream().map(RpgModule::id).toList();
        if (!RpgMod.initializedModuleIds().equals(expected)) {
            throw new AssertionError("initialized modules " + RpgMod.initializedModuleIds() + " should be " + expected);
        }
        loop.command("time set 6000");
        loop.command("gamerule advance_time false");
        loop.command("gamerule spawn_mobs false");
        loop.command("weather clear");
        loop.server().runOnServer(s -> PlayLoop.player(s).setGameMode(GameType.SURVIVAL));
        loop.buildPlatform();
        loop.teleportToPlatform(0.0F);
        loop.client().waitTicks(20);
        loop.shot("spawn");
    }
}
