package dev.itzgamesgd.rpgmod.combat.pack;

import com.mojang.brigadier.CommandDispatcher;
import dev.itzgamesgd.rpgmod.core.HuntLookup;
import dev.itzgamesgd.rpgmod.core.TrailLookup;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * The packs beside the roads (decision 0035): reads {@code packs}, finds their spots and has the {@link PackKeeper} look
 * after them. For operators, {@code /rpgmod packs} lists them and {@code /rpgmod packs refill} brings the fallen back.
 */
public final class Packs implements HuntLookup {
    private static final int EVERY_TICKS = 20;

    private final DataFolder<Pack> folder = DataFolders.register("packs", (id, json) -> Pack.parse(json), Packs::check);
    private final PackKeeper keeper = new PackKeeper();
    private final TrailLookup trails;

    private Packs(TrailLookup trails) {
        this.trails = trails;
    }

    /** Called once by the combat module. */
    public static HuntLookup install(TrailLookup trails) {
        Packs packs = new Packs(trails);
        ServerTickEvents.END_SERVER_TICK.register(packs::tick);
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> packs.keeper.loaded(entity));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof Mob mob && !mob.level().isClientSide()) packs.keeper.fell(mob, packs.folder.all());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> packs.keeper.clear());
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> packs.commands(dispatcher));
        return packs;
    }

    @Override
    public Optional<BlockPos> nearest(ServerPlayer player, Predicate<EntityType<?>> wanted, BlockPos around, int within) {
        MinecraftServer server = player.level().getServer();
        if (player.level() != server.overworld()) return Optional.empty();
        PackMemory memory = PackMemory.of(server);
        List<BlockPos> found = new ArrayList<>();
        folder.all().forEach((id, pack) -> {
            BlockPos home = trails.column(server, pack.trail(), pack.at(), pack.side()).orElse(null);
            if (home == null || Math.hypot(home.getX() - around.getX(), home.getZ() - around.getZ()) > within) return;
            boolean left = false;
            for (int i = 0; i < pack.members().size() && !left; i++) {
                left = !memory.hasFallen(id.toString(), i) && BuiltInRegistries.ENTITY_TYPE.getOptional(pack.members().get(i)).filter(wanted).isPresent();
            }
            if (!left) return;
            // Where they are, once they are there; they may have run after someone.
            List<Mob> standing = keeper.standing(id.toString()).stream().filter(mob -> wanted.test(mob.getType())).toList();
            if (standing.isEmpty()) found.add(home);
            else standing.forEach(mob -> found.add(mob.blockPosition()));
        });
        return found.stream().min(Comparator.comparingDouble(at -> Math.hypot(at.getX() - player.getX(), at.getZ() - player.getZ())));
    }

    private static void check(SortedMap<Identifier, Pack> packs, Consumer<String> problem) {
        packs.forEach((id, pack) -> pack.members().stream().distinct().filter(mob -> !BuiltInRegistries.ENTITY_TYPE.containsKey(mob))
                .forEach(mob -> problem.accept(id + " has unknown mob " + mob)));
    }

    private void tick(MinecraftServer server) {
        keeper.sweep();
        if (server.getTickCount() % EVERY_TICKS != 0) return;
        ServerLevel level = server.overworld();
        // Not up to the game rule for monsters: that is off in an 'RPG' world, for the game's own (decision 0042).
        List<Vec3> players = level.getDifficulty() == Difficulty.PEACEFUL ? List.of() : level.getPlayers(p -> !p.isSpectator()).stream().map(p -> p.position()).toList();
        keeper.keepOnly(folder.all().keySet());
        for (Map.Entry<Identifier, Pack> entry : folder.all().entrySet()) {
            Pack pack = entry.getValue();
            Optional<BlockPos> road = trails.column(server, pack.trail(), pack.at(), 0);
            Optional<BlockPos> home = trails.column(server, pack.trail(), pack.at(), pack.side());
            if (road.isEmpty() || home.isEmpty()) continue;
            // Asking for the height of land that is not there would make it.
            boolean there = level.isPositionEntityTicking(road.get()) && level.isPositionEntityTicking(home.get());
            BlockPos walk = there ? level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, road.get()) : road.get();
            keeper.tend(level, entry.getKey().toString(), pack, walk, home.get(), there ? players : List.of());
        }
    }

    // ---- commands

    private void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("packs")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(c -> list(c.getSource()))
                .then(Commands.literal("refill").executes(c -> refill(c.getSource())))));
    }

    private int list(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        PackMemory memory = PackMemory.of(server);
        folder.all().forEach((id, pack) -> {
            String where = trails.column(server, pack.trail(), pack.at(), pack.side()).map(at -> "at " + at.getX() + " " + at.getZ())
                    .orElse("nowhere: this world has no such spot on a road " + pack.trail());
            int fallen = 0;
            for (int i = 0; i < pack.members().size(); i++) if (memory.hasFallen(id.toString(), i)) fallen++;
            String text = id + " " + where + ", " + pack.members().size() + " mobs, " + fallen + " fallen, "
                    + keeper.standing(id.toString()).size() + " in the world";
            source.sendSuccess(() -> Component.literal(text), false);
        });
        return folder.all().size();
    }

    private int refill(CommandSourceStack source) {
        PackMemory memory = PackMemory.of(source.getServer());
        folder.all().keySet().forEach(id -> memory.forget(id.toString()));
        source.sendSuccess(() -> Component.literal("The fallen of " + folder.all().size() + " packs come back once nobody is near."), true);
        return folder.all().size();
    }
}
