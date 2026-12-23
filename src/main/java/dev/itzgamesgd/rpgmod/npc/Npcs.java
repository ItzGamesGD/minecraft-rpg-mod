package dev.itzgamesgd.rpgmod.npc;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.interact.Interactions;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;

/**
 * The people of the world (decision 0026): a still, unhurtable figure with a name and a dialogue. It carries its id as
 * an entity tag, which is saved with it, so there is exactly one at its place however often the server restarts.
 */
public final class Npcs {
    /** How close, in blocks, a player has to be to talk and to keep using what was opened. */
    public static final double REACH = 8.0;
    private static final String TAG = "rpgmod.npc.";
    private static final int CHECK_EVERY_TICKS = 40;

    private final PlaceLookup places;
    private final DataFolder<NpcDefinition> npcs = DataFolders.register("npcs", (id, json) -> NpcDefinition.parse(json), (files, problem) ->
            files.forEach((file, npc) -> {
                if (!DataFolders.has("dialogues", npc.dialogue())) problem.accept(file + " says unknown dialogue " + npc.dialogue());
            }));
    private final DataFolder<Dialogue> dialogues = DataFolders.register("dialogues", (id, json) -> Dialogue.parse(json), (files, problem) ->
            files.forEach((file, dialogue) -> dialogue.options().forEach(option -> {
                if (!Interactions.exists(option.action())) problem.accept(file + " offers unknown action " + option.action());
            })));

    Npcs(PlaceLookup places) {
        this.places = places;
    }

    /** The npc an entity is, if it is one. */
    public static Optional<String> idOf(Entity entity) {
        return entity.entityTags().stream().filter(t -> t.startsWith(TAG)).map(t -> t.substring(TAG.length())).findFirst();
    }

    /** Makes sure the npc stands at its place, if that part of the world is loaded. */
    void tick(MinecraftServer server) {
        if (server.getTickCount() % CHECK_EVERY_TICKS != 0) return;
        ServerLevel level = server.overworld();
        npcs.all().forEach((file, npc) -> places.anchor(server, npc.place()).ifPresent(anchor -> {
            BlockPos column = anchor.column(npc.dx(), npc.dz());
            if (!level.areEntitiesLoaded(ChunkPos.pack(column)) || !level.isPositionEntityTicking(column)) return;
            BlockPos at = column.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()));
            ensure(level, file.getPath(), at, anchor.yaw(npc.yaw()));
        }));
    }

    /** Exactly one of this npc around the column: spawns it if it is missing and removes any extra. */
    public void ensure(ServerLevel level, String id, BlockPos at, float yaw) {
        List<Mannequin> found = level.getEntitiesOfClass(Mannequin.class,
                new AABB(at).inflate(4, 16, 4), m -> idOf(m).filter(id::equals).isPresent());
        if (found.isEmpty()) spawn(level, id, at, yaw);
        else found.stream().skip(1).forEach(Entity::discard);
    }

    /** Puts a new one there, facing that way. Empty if there is no npc of that id. */
    public Optional<Mannequin> spawn(ServerLevel level, String id, BlockPos at, float yaw) {
        NpcDefinition npc = npcs.get(RpgIds.id(id)).orElse(null);
        if (npc == null) return Optional.empty();
        Mannequin figure = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.COMMAND);
        CompoundTag data = new CompoundTag();
        data.putBoolean("immovable", true);
        data.putBoolean("hide_description", true);
        data.putBoolean("Invulnerable", true);
        figure.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
        figure.setCustomName(Component.translatable(npc.name()));
        figure.setCustomNameVisible(true);
        figure.addTag(TAG + id);
        figure.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0.0F);
        figure.setYHeadRot(yaw);
        figure.setYBodyRot(yaw);
        level.addFreshEntity(figure);
        return Optional.of(figure);
    }

    /** Shows what the npc says. False if it has no readable dialogue. */
    boolean talk(ServerPlayer player, String id) {
        NpcDefinition npc = npcs.get(RpgIds.id(id)).orElse(null);
        Dialogue dialogue = npc == null ? null : dialogues.get(npc.dialogue()).orElse(null);
        if (dialogue == null) return false;
        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 0; i < dialogue.options().size(); i++) {
            buttons.add(new ActionButton(new CommonButtonData(Component.translatable(dialogue.options().get(i).label()), 160),
                    Optional.of(new StaticAction(new ClickEvent.RunCommand("rpgmod npc ask " + id + " " + i)))));
        }
        ActionButton leave = new ActionButton(new CommonButtonData(Component.translatable("dialog.rpgmod.npc.leave"), 160),
                Optional.empty());
        Dialog window = new MultiActionDialog(new CommonDialogData(Component.translatable(npc.name()), Optional.empty(), true,
                false, DialogAction.CLOSE, List.of(new PlainMessage(Component.translatable(dialogue.text()), 240)), List.of()),
                buttons, Optional.of(leave), 1);
        player.openDialog(Holder.direct(window));
        return true;
    }

    /** Runs what was picked in the dialogue, if the player is really next to that npc. */
    private boolean ask(ServerPlayer player, String id, int option) {
        NpcDefinition npc = npcs.get(RpgIds.id(id)).orElse(null);
        Dialogue dialogue = npc == null ? null : dialogues.get(npc.dialogue()).orElse(null);
        if (dialogue == null || option < 0 || option >= dialogue.options().size()) return false;
        Mannequin figure = nearby(player, id).orElse(null);
        if (figure == null) {
            player.sendOverlayMessage(Component.translatable("message.rpgmod.npc.too_far"));
            return false;
        }
        Identifier action = dialogue.options().get(option).action();
        return Interactions.run(action, player, () -> !figure.isRemoved() && figure.level() == player.level()
                && figure.distanceTo(player) <= REACH);
    }

    private static Optional<Mannequin> nearby(ServerPlayer player, String id) {
        return player.level().getEntitiesOfClass(Mannequin.class, player.getBoundingBox().inflate(REACH),
                m -> m.distanceTo(player) <= REACH && idOf(m).filter(id::equals).isPresent()).stream().findFirst();
    }

    /**
     * {@code /rpgmod npc ask <id> <option>} is what the dialogue's buttons run; anyone may, next to that npc.
     * {@code /rpgmod npc summon <id>} (operators) puts one where the command runs, for worlds without its place.
     */
    void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        Predicate<CommandSourceStack> operator = Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);
        dispatcher.register(Commands.literal("rpgmod").then(Commands.literal("npc")
                .then(Commands.literal("ask").then(Commands.argument("id", StringArgumentType.word())
                        .then(Commands.argument("option", IntegerArgumentType.integer(0)).executes(this::askCommand))))
                .then(Commands.literal("summon").requires(operator).then(Commands.argument("id", StringArgumentType.word())
                        .executes(this::summonCommand)))));
    }

    private int askCommand(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        return ask(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "id"),
                IntegerArgumentType.getInteger(c, "option")) ? 1 : 0;
    }

    private int summonCommand(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        String id = StringArgumentType.getString(c, "id");
        // The command's own position and facing, so that "execute positioned ... rotated ..." works.
        boolean spawned = spawn(player.level(), id, BlockPos.containing(c.getSource().getPosition()),
                c.getSource().getRotation().y).isPresent();
        if (!spawned) c.getSource().sendFailure(Component.translatable("message.rpgmod.npc.unknown", id));
        return spawned ? 1 : 0;
    }
}
