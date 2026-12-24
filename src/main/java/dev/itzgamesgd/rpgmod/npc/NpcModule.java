package dev.itzgamesgd.rpgmod.npc;

import dev.itzgamesgd.rpgmod.core.NpcLookup;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

/** NPCs placed in villages and the hub, and their dialogues (decision 0026). */
public final class NpcModule implements RpgModule {
    private static volatile Npcs npcs;

    @Override
    public String id() {
        return "npc";
    }

    @Override
    public void initialize(RpgServices services) {
        Npcs people = new Npcs(services.require(PlaceLookup.class));
        npcs = people;
        services.register(NpcLookup.class, people);
        ServerTickEvents.END_SERVER_TICK.register(people::tick);
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> people.register(dispatcher));
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            // Tags are not sent to clients, so only the server can tell who this is.
            if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer server)) return InteractionResult.PASS;
            return Npcs.idOf(entity).filter(id -> people.talk(server, id)).isPresent() ? InteractionResult.SUCCESS
                    : InteractionResult.PASS;
        });
    }

    /** The installed npcs, for tests. */
    public static Npcs npcs() {
        return npcs;
    }
}
