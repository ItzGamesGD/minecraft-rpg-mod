package dev.itzgamesgd.rpgmod.zone;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.itzgamesgd.rpgmod.core.RegionLevelLookup;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import dev.itzgamesgd.rpgmod.zone.layout.Landmark;
import dev.itzgamesgd.rpgmod.zone.layout.RegionHit;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;

/**
 * Developer commands: {@code /rpgmod zone where} (region, region level, border distance, nearest place),
 * {@code /rpgmod zone list} (every region, landmark and place with its coordinates; for a place also whether it is built
 * or reserved, its height and which way it faces) and, for operators, {@code /rpgmod zone tp <place>}.
 */
final class ZoneCommands {
    private ZoneCommands() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher, RpgServices services) {
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("zone")
                .then(Commands.literal("where").executes(c -> where(c, services)))
                .then(Commands.literal("list").executes(ZoneCommands::list))
                .then(Commands.literal("tp").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("place", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        ZoneRegistry.of(c.getSource().getServer()).places().stream().map(ZoneRegistry.Place::id), b))
                                .executes(ZoneCommands::teleport)))));
    }

    private static int where(CommandContext<CommandSourceStack> c, RpgServices services) {
        CommandSourceStack source = c.getSource();
        MinecraftServer server = source.getServer();
        Vec3 pos = source.getPosition();
        Optional<RegionHit> hit = RpgWorld.hit(server, pos.x, pos.z);
        if (hit.isEmpty()) {
            source.sendSuccess(() -> Component.literal("This world is not the RPG world type: no regions."), false);
            return 0;
        }
        RegionHit h = hit.get();
        String region = h.inside() ? h.region() : "outside the map";
        OptionalInt level = h.inside()
                ? services.find(RegionLevelLookup.class).map(l -> l.levelOf(h.region())).orElse(OptionalInt.empty())
                : OptionalInt.empty();
        String levelText = level.isPresent() ? "level " + level.getAsInt() : "level not set";
        String near = ZoneRegistry.of(server).nearest((int) Math.floor(pos.x), (int) Math.floor(pos.z))
                .map(p -> ", nearest place " + p.id() + " (" + p.kind() + ") "
                        + Math.round(Math.sqrt(ZoneRegistry.dist2(p, (int) pos.x, (int) pos.z))) + " blocks")
                .orElse("");
        String text = "Region " + region + " (" + levelText + "), " + h.border().name().toLowerCase() + " border "
                + Math.round(h.borderDistance()) + " blocks" + near;
        source.sendSuccess(() -> Component.literal(text), false);
        return h.inside() ? 1 : 0;
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        CommandSourceStack source = c.getSource();
        MinecraftServer server = source.getServer();
        Optional<RegionLayout> layout = RpgWorld.layout(server);
        if (layout.isEmpty()) {
            source.sendSuccess(() -> Component.literal("This world is not the RPG world type: no regions."), false);
            return 0;
        }
        RegionLayout l = layout.get();
        source.sendSuccess(() -> Component.literal("Map radius " + l.radius() + ", center circle " + Math.round(l.centerRadius())), false);
        for (String id : l.regionIds()) {
            RegionLayout.Point p = l.middleOf(id);
            source.sendSuccess(() -> Component.literal(" region " + id + " middle " + p.blockX() + " " + p.blockZ()), false);
        }
        for (Landmark landmark : l.landmarks()) {
            RegionLayout.Point p = l.centerOf(landmark);
            source.sendSuccess(() -> Component.literal(" landmark " + landmark.id() + " at " + p.blockX() + " " + p.blockZ()
                    + " radius " + landmark.radius()), false);
        }
        for (ZoneRegistry.Place p : ZoneRegistry.of(server).places()) {
            source.sendSuccess(() -> Component.literal(" " + describe(server, l, p)), false);
        }
        return l.regionIds().size();
    }

    /** One line about a place: what stands on it, where, how high its ground is and which way it faces. */
    static String describe(MinecraftServer server, RegionLayout layout, ZoneRegistry.Place p) {
        String facing = layout.places().stream().filter(s -> s.id().equals(p.id())).map(s -> s.facing().id()).findFirst().orElse("north");
        return "place " + p.id() + " " + p.kind() + " " + (RpgWorld.builtPlaces(server).contains(p.id()) ? "built" : "reserved")
                + " at " + p.x() + " " + RpgWorld.ground(server.overworld(), p.x(), p.z()) + " " + p.z() + " radius " + p.radius() + " facing " + facing;
    }

    private static int teleport(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        CommandSourceStack source = c.getSource();
        String id = StringArgumentType.getString(c, "place");
        Entity who = source.getEntityOrException();
        Optional<ZoneRegistry.Place> place = ZoneRegistry.of(source.getServer()).place(id);
        if (place.isEmpty()) {
            source.sendFailure(Component.literal("No place is called " + id + "."));
            return 0;
        }
        ServerLevel level = source.getServer().overworld();
        BlockPos to = RpgWorld.standingSpot(level, place.get().x(), place.get().z(), place.get().radius());
        who.teleportTo(level, to.getX() + 0.5, to.getY(), to.getZ() + 0.5, Set.<Relative>of(), who.getYRot(), who.getXRot(), true);
        source.sendSuccess(() -> Component.literal("Moved to " + id + " at " + to.toShortString()), true);
        return 1;
    }
}
