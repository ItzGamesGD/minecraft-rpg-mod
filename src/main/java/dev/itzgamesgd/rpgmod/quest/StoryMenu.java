package dev.itzgamesgd.rpgmod.quest;

import com.google.gson.JsonElement;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.StartLookup;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.rule.Effect;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.core.ui.Fades;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * For whoever tests the story (decision 0080): goes straight to any part of it, and keeps how one was to come back to.
 * Operators only. {@code /rpgmod story} opens the window, {@code /rpgmod story <quest> [<stage>]} goes there,
 * {@code /rpgmod save <1-3>} and {@code /rpgmod load <1-3>} are what its buttons do.
 *
 * <p>To get somewhere the player starts over, and every stage before it ends with all it gives. What the story does not
 * hand out itself, but whoever has come that far has, is in {@code data/rpgmod/checkpoints/<quest>.json}:
 * {@code {"effects": [{"type": "rpgmod:reach_level", "level": 4}]}}, carried out as that quest begins.
 */
public final class StoryMenu {
    /** The window's actions. The argument is {@code <quest>/<stage>}, or the number of the place. */
    public static final String GO = "go", SAVE = "save", LOAD = "load";
    /** Someone turns up this many blocks from whom they come to. */
    private static final int BESIDE = 3;

    private final Quests quests;
    private final PlaceLookup places;
    private final Supplier<Optional<StartLookup>> start;
    private final DataFolder<List<Effect>> checkpoints = DataFolders.register("checkpoints", (id, json) -> parse(json), (files, problem) -> files.forEach((id, effects) -> {
        if (!DataFolders.has("quests", id)) problem.accept(id + " is for a quest that does not exist");
        Rules.check(effects, text -> problem.accept(id + " " + text));
    }));
    private final ScreenType<StoryView> window = RpgScreens.register(RpgIds.id("story"), StoryView.CODEC, this::pressed);

    StoryMenu(Quests quests, PlaceLookup places, Supplier<Optional<StartLookup>> start) {
        this.quests = quests;
        this.places = places;
        this.start = start;
    }

    private static List<Effect> parse(JsonElement json) {
        Fields fields = Fields.of(json, "checkpoint");
        List<Effect> effects = Rules.effects(fields.list("effects"), "effects");
        fields.end();
        return effects;
    }

    /** For the client, to say how it is drawn. */
    public ScreenType<StoryView> window() {
        return window;
    }

    // ---- going there

    /** False, and nothing changes, if there is no such stage, or away from the overworld. */
    public boolean go(ServerPlayer player, String quest, int stage) {
        Quest goal = quests.files().get(RpgIds.id(quest));
        if (goal == null || stage < 0 || stage >= goal.stages().size() || away(player)) return false;
        RpgScreens.close(player);
        List<Quest.Stage> before = new ArrayList<>();
        Notices.quietly(player, () -> {
            start.get().orElseThrow().startOver(player);
            String begun = "";
            for (Quests.Current now = quests.next(player).orElse(null); now != null; now = quests.next(player).orElse(null)) {
                if (!now.quest().getPath().equals(begun)) {
                    checkpoints.get(now.quest()).ifPresent(effects -> Rules.apply(effects, player));
                    quests.accept(player, now.quest());
                }
                begun = now.quest().getPath();
                if (begun.equals(quest) && now.index() == stage) break;
                now.stage().when().ifPresent(when -> when.fulfil(player));
                // Nobody has to go along to where they do not stay.
                quests.end(player, now, effect -> !(effect instanceof Trip));
                before.add(now.stage());
            }
        });
        rested(player);
        place(player, before, goal.stages().get(stage));
        Notices.card(player, Notice.Look.PLACE, Component.translatable(goal.name()), Component.translatable(goal.stages().get(stage).text()));
        return true;
    }

    /** In a dungeon or a training room, which are gone once their player has left, or fallen. */
    private static boolean away(ServerPlayer player) {
        return player.level() != player.level().getServer().overworld() || !player.isAlive();
    }

    private static void rested(ServerPlayer player) {
        player.removeAllEffects();
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
    }

    /** To where whoever has just ended the stage before stands. Somebody turns up on the way to its target and not there. */
    private void place(ServerPlayer player, List<Quest.Stage> all, Quest.Stage goal) {
        ServerLevel level = player.level();
        Quest.Stage before = all.isEmpty() ? null : all.getLast();
        Optional<Effect> trip = before == null ? Optional.empty() : before.effects().stream().filter(effect -> effect instanceof Trip).findFirst();
        if (trip.isPresent()) {
            Rules.apply(List.of(trip.get()), player);
            return;
        }
        BlockPos spot = before == null ? level.getRespawnData().pos() : spot(player, before.event().equals(Quest.SCENE_BEGUN) ? goal.target() : before.target())
                // Whoever is to get somewhere is not there yet, but still where the story was last.
                .or(() -> goal.event().equals(Quest.PLACE_ENTERED) ? all.reversed().stream().flatMap(stage -> spot(player, stage.target()).stream()).findFirst() : Optional.empty())
                .or(() -> spot(player, goal.target())).orElse(player.blockPosition());
        BlockPos to = quests.column(player, goal.target()).orElse(spot);
        BlockPos at = before != null && before.target() instanceof Quest.Target.Npc(String id) ? quests.indoors(level, id).map(floor -> beside(player, level, floor)).orElseGet(() -> onTheStreet(player, level, spot)) : onTheStreet(player, level, spot);
        float yaw = (float) Math.toDegrees(Mth.atan2(at.getX() - to.getX(), to.getZ() - at.getZ()));
        player.stopRiding();
        player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), yaw, 0, true);
        player.resetFallDistance();
        Fades.show(player, 0, 20, 20);
    }

    /** The column of what a stage points at, or the way in for a whole place. Empty for what moves about. */
    private Optional<BlockPos> spot(ServerPlayer player, Quest.Target target) {
        return switch (target) {
            case Quest.Target.Place(String id) -> places.entrance(player.level().getServer(), id);
            case Quest.Target.Find(String id) -> quests.finds().place(id).flatMap(place -> places.entrance(player.level().getServer(), place));
            case Quest.Target.Escort escort -> Optional.empty();
            default -> quests.column(player, target);
        };
    }

    /** In the same room as whoever stands there, on its floor. */
    private static BlockPos beside(ServerPlayer player, ServerLevel level, BlockPos feet) {
        level.getChunk(feet);
        for (int turn = 0; turn < 8; turn++) {
            BlockPos at = feet.offset(Mth.floor(BESIDE * Math.cos(turn * Math.PI / 4) + 0.5), 0, Mth.floor(BESIDE * Math.sin(turn * Math.PI / 4) + 0.5));
            if (!level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty() && level.noCollision(player.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(at)))) return at;
        }
        return feet;
    }

    /** Out on the street beside whoever stands there: not on the roof above them, nor in the water or a tree. */
    private static BlockPos onTheStreet(ServerPlayer player, ServerLevel level, BlockPos spot) {
        BlockPos best = null;
        for (int far = BESIDE; far <= 2 * BESIDE; far++) {
            for (int turn = 0; turn < 8; turn++) {
                BlockPos column = spot.offset(Mth.floor(far * Math.cos(turn * Math.PI / 4) + 0.5), 0, Mth.floor(far * Math.sin(turn * Math.PI / 4) + 0.5));
                // Without its chunk every column is as low as the world.
                level.getChunk(column);
                BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
                boolean room = level.getFluidState(at.below()).isEmpty() && level.noCollision(player.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(at)));
                if (room && (best == null || at.getY() < best.getY())) best = at;
            }
        }
        return best == null ? level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spot) : best;
    }

    // ---- saving

    /** False, and nothing changes, away from the overworld. */
    public boolean save(ServerPlayer player, int place) {
        if (away(player)) return false;
        StorySaves.of(player.level().getServer()).save(player, place);
        return true;
    }

    /** False, and nothing changes, if there is nothing in that place, or away from the overworld. */
    public boolean load(ServerPlayer player, int place) {
        if (away(player) || StorySaves.of(player.level().getServer()).get(player, place).isEmpty()) return false;
        RpgScreens.close(player);
        StorySaves.of(player.level().getServer()).load(player, place);
        rested(player);
        Fades.show(player, 0, 20, 20);
        return true;
    }

    // ---- the window

    /** What the window shows this player now. */
    public StoryView view(ServerPlayer player) {
        List<StoryView.Entry> entries = quests.inOrder().stream().map(file -> new StoryView.Entry(file.getKey().getPath(), file.getValue().name(),
                file.getValue().stages().stream().map(Quest.Stage::text).toList())).toList();
        List<Component> saves = new ArrayList<>();
        StorySaves kept = StorySaves.of(player.level().getServer());
        for (int place = 1; place <= StorySaves.PLACES; place++) {
            saves.add(kept.get(player, place).map(save -> quests.next(save.profile()).<Component>map(at -> Component.translatable(at.stage().text()))
                    .orElse(Component.translatable("screen.rpgmod.story.over"))).orElse(Component.empty()));
        }
        Optional<Quests.Current> now = quests.next(player);
        return new StoryView(entries, saves, now.map(at -> at.quest().getPath()).orElse(""), now.map(Quests.Current::index).orElse(-1));
    }

    private void pressed(ServerPlayer player, String action, String argument) {
        // The window is only opened for operators, but someone may have ceased to be one.
        if (!Commands.LEVEL_GAMEMASTERS.check(player.permissions())) return;
        try {
            Component said = switch (action) {
                case GO -> gone(player, argument.substring(0, argument.indexOf('/')), Integer.parseInt(argument.substring(argument.indexOf('/') + 1)));
                case SAVE -> saved(player, Integer.parseInt(argument));
                case LOAD -> loaded(player, Integer.parseInt(argument));
                default -> null;
            };
            if (said != null) player.sendOverlayMessage(said);
            if (action.equals(SAVE)) RpgScreens.open(player, window, view(player));
        } catch (NumberFormatException | IndexOutOfBoundsException broken) {
            // Nothing the window itself sends.
        }
    }

    private Component gone(ServerPlayer player, String quest, int stage) {
        return Component.translatable(go(player, quest, stage) ? "message.rpgmod.story.gone" : away(player) ? "message.rpgmod.story.away" : "message.rpgmod.story.unknown");
    }

    private Component saved(ServerPlayer player, int place) {
        if (place < 1 || place > StorySaves.PLACES) return Component.translatable("message.rpgmod.story.nothing", place);
        return Component.translatable(save(player, place) ? "message.rpgmod.story.saved" : "message.rpgmod.story.away", place);
    }

    private Component loaded(ServerPlayer player, int place) {
        return Component.translatable(load(player, place) ? "message.rpgmod.story.loaded" : away(player) ? "message.rpgmod.story.away" : "message.rpgmod.story.nothing", place);
    }

    // ---- commands

    private interface Doing {
        Component run(ServerPlayer player);
    }

    private static int say(CommandContext<CommandSourceStack> c, Doing doing) throws CommandSyntaxException {
        Component said = doing.run(c.getSource().getPlayerOrException());
        c.getSource().sendSuccess(() -> said, false);
        return 1;
    }

    void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("rpgmod")
                .then(Commands.literal("story").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(c -> RpgScreens.open(c.getSource().getPlayerOrException(), window, view(c.getSource().getPlayerOrException())) ? 1 : 0)
                        .then(Commands.argument("quest", StringArgumentType.word())
                                .suggests((c, builder) -> SharedSuggestionProvider.suggest(quests.inOrder().stream().map(Map.Entry::getKey).map(Identifier::getPath), builder))
                                .executes(c -> say(c, player -> gone(player, StringArgumentType.getString(c, "quest"), 0)))
                                .then(Commands.argument("stage", IntegerArgumentType.integer(1))
                                        .suggests((c, builder) -> SharedSuggestionProvider.suggest(IntStream.rangeClosed(1, Optional.ofNullable(quests.files().get(RpgIds.id(StringArgumentType.getString(c, "quest"))))
                                                .map(quest -> quest.stages().size()).orElse(0)).mapToObj(String::valueOf), builder))
                                        .executes(c -> say(c, player -> gone(player, StringArgumentType.getString(c, "quest"), IntegerArgumentType.getInteger(c, "stage") - 1))))))
                .then(Commands.literal("save").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("place", IntegerArgumentType.integer(1, StorySaves.PLACES)).executes(c -> say(c, player -> saved(player, IntegerArgumentType.getInteger(c, "place"))))))
                .then(Commands.literal("load").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("place", IntegerArgumentType.integer(1, StorySaves.PLACES)).executes(c -> say(c, player -> loaded(player, IntegerArgumentType.getInteger(c, "place")))))));
    }
}
