package dev.itzgamesgd.rpgmod.gear.rune;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.CombatLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.RuneLookup;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.rule.Effect;
import dev.itzgamesgd.rpgmod.core.rule.RuleContext;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import dev.itzgamesgd.rpgmod.core.vfx.GrowthEffect;
import dev.itzgamesgd.rpgmod.core.vfx.GrowthVfx;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/**
 * The runes players own (decision 0050): getting, wearing, merging and throwing them away. The worn one says which
 * skills are in the slots and what the class weapon looks like. Content gives them with {@code rpgmod:give_rune}, or
 * rarely with {@code rpgmod:find_rune}, whose chance rises with every miss.
 */
public final class Runes implements RuneLookup {
    public enum Outcome {
        DONE, NOT_OWNED, FIGHTING,
        /** The player's class has no use for it. */
        OTHER_CLASS,
        /** The weapon has to break through first to carry this grade. */
        TOO_HIGH,
        /** It takes two, or it is the highest grade. */
        NOT_ENOUGH, HIGHEST,
        /** The worn one stays until it is taken off. */
        WORN,
        /** A rune goes on the weapon in the hand. */
        NOT_HELD;

        /** Translation key of what the player reads. */
        public String key() {
            return "message.rpgmod.rune." + name().toLowerCase(Locale.ROOT);
        }
    }

    private final CombatLookup combat;
    private final ToIntFunction<ServerPlayer> grades;
    private final RuneWindow window;
    private final DataFolder<Rune> runes = DataFolders.register("runes", (id, json) -> Rune.parse(json), Runes::check);
    /** Told whenever what a player wears may have changed, so that their weapon shows it. */
    private Consumer<ServerPlayer> changed = player -> { };

    /**
     * @param grades the highest grade a player's weapon can carry
     * @param held   the class weapon in a player's hand
     */
    public Runes(CombatLookup combat, ToIntFunction<ServerPlayer> grades, Function<ServerPlayer, Optional<ItemStack>> held) {
        this.combat = combat;
        this.grades = grades;
        window = new RuneWindow(this, combat, held);
        Rules.effect("rpgmod:give_rune", fields -> new Give(this, fields.text("rune")));
        Rules.effect("rpgmod:find_rune", fields -> new Find(this, fields.list("from").stream().map(JsonElement::getAsString).toList(),
                fields.number("at_first", 0, 1), fields.number("rise", 0, 1)));
        Rules.effect("rpgmod:teach_merging", fields -> ctx -> teachMerging(ctx.player()));
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> RuneCommands.register(dispatcher, this));
    }

    public RuneWindow window() {
        return window;
    }

    @Override
    public void open(ServerPlayer player) {
        window.open(player);
    }

    public void whenChanged(Consumer<ServerPlayer> listener) {
        changed = listener;
    }

    private static void check(SortedMap<Identifier, Rune> files, Consumer<String> problem) {
        files.forEach((id, rune) -> {
            rune.mergesInto().ifPresent(next -> {
                Rune into = files.get(RpgIds.id(next));
                if (into == null) problem.accept(id + " merges into unknown rune " + next);
                else if (into.grade() != rune.grade() + 1) problem.accept(id + " of grade " + rune.grade() + " merges into grade " + into.grade());
            });
            rune.classes().forEach((classId, each) -> {
                if (!DataFolders.has("classes", RpgIds.id(classId))) problem.accept(id + " is for unknown class " + classId);
                each.skills().stream().filter(skill -> !DataFolders.has("skills", skill)).forEach(skill -> problem.accept(id + " has unknown skill " + skill));
            });
        });
    }

    public Optional<Rune> rune(String id) {
        return runes.get(RpgIds.id(id));
    }

    /** Every rune there is, for commands. */
    List<String> ids() {
        return runes.all().keySet().stream().map(Identifier::getPath).toList();
    }

    /** For the window: every owned rune, the higher grades last. */
    List<Map.Entry<String, Rune>> owned(ServerPlayer player) {
        return state(player).owned().keySet().stream().flatMap(id -> rune(id).map(rune -> Map.entry(id, rune)).stream())
                .sorted(Map.Entry.comparingByKey()).toList();
    }

    private static PlayerProfile profile(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
    }

    /** The picture of the one on the weapon. */
    public Optional<Identifier> wornIcon(ServerPlayer player) {
        return state(player).worn().flatMap(this::rune).map(Rune::icon);
    }

    RuneState state(ServerPlayer player) {
        return profile(player).section(RuneState.SECTION);
    }

    private void change(ServerPlayer player, UnaryOperator<RuneState> change) {
        PlayerProfiles.of(player.level().getServer()).update(player.getUUID(),
                p -> p.withSection(RuneState.SECTION, change.apply(p.section(RuneState.SECTION))));
        changed.accept(player);
    }

    /** The rune as the player's class has it. Empty if it is not for them. */
    Optional<Rune.ForClass> forClass(ServerPlayer player, Rune rune) {
        return profile(player).classId().map(rune.classes()::get);
    }

    /** The worn rune as the player's class has it. Empty as well while the weapon cannot carry it any more. */
    public Optional<Rune.ForClass> worn(ServerPlayer player) {
        return state(player).worn().filter(id -> wearable(player, id) == Outcome.DONE).flatMap(this::rune).flatMap(rune -> forClass(player, rune));
    }

    @Override
    public List<Identifier> skills(ServerPlayer player) {
        return worn(player).map(Rune.ForClass::skills).orElse(List.of());
    }

    @Override
    public String looks(ServerPlayer player) {
        return worn(player).isEmpty() ? "" : state(player).worn().flatMap(this::rune).flatMap(Rune::looks).orElse("");
    }

    /** Whether the player could wear it, owned or not, or why not. */
    Outcome wearable(ServerPlayer player, String id) {
        Rune rune = rune(id).orElse(null);
        if (rune == null) return Outcome.NOT_OWNED;
        if (forClass(player, rune).isEmpty()) return Outcome.OTHER_CLASS;
        return rune.grade() > grades.applyAsInt(player) ? Outcome.TOO_HIGH : Outcome.DONE;
    }

    /** Puts it on in place of the one before, or takes it off if it is the worn one. Never in a fight. */
    public Outcome wear(ServerPlayer player, String id) {
        RuneState state = state(player);
        if (state.count(id) == 0) return Outcome.NOT_OWNED;
        if (combat.fighting(player)) return Outcome.FIGHTING;
        if (state.worn().filter(id::equals).isPresent()) {
            String element = rune(id).flatMap(Rune::looks).orElse("");
            change(player, s -> s.wear(Optional.empty()));
            GrowthVfx.sendRune(player, GrowthEffect.Kind.RUNE_UNEQUIP, element);
            return Outcome.DONE;
        }
        Outcome outcome = wearable(player, id);
        if (outcome == Outcome.DONE) {
            String element = rune(id).flatMap(Rune::looks).orElse("");
            change(player, s -> s.wear(Optional.of(id)));
            GrowthVfx.sendRune(player, GrowthEffect.Kind.RUNE_EQUIP, element);
        }
        return outcome;
    }

    /** Two of it become one of the next grade, for good. Not before the weapon could carry that one, or two good runes would become a useless one. */
    public Outcome merge(ServerPlayer player, String id) {
        RuneState state = state(player);
        Optional<String> into = rune(id).flatMap(Rune::mergesInto);
        if (state.count(id) == 0) return Outcome.NOT_OWNED;
        if (into.isEmpty()) return Outcome.HIGHEST;
        if (state.count(id) < 2) return Outcome.NOT_ENOUGH;
        if (combat.fighting(player)) return Outcome.FIGHTING;
        Outcome next = wearable(player, into.get());
        if (next == Outcome.TOO_HIGH) return next;
        change(player, s -> s.merge(id, into.get(), next == Outcome.DONE));
        String element = rune(into.get()).flatMap(Rune::looks).or(() -> rune(id).flatMap(Rune::looks)).orElse("");
        GrowthVfx.sendRune(player, GrowthEffect.Kind.RUNE_COMBINE, element);
        return Outcome.DONE;
    }

    /** Throws one away, for good. */
    public Outcome discard(ServerPlayer player, String id) {
        RuneState state = state(player);
        if (state.count(id) == 0) return Outcome.NOT_OWNED;
        if (state.count(id) == 1 && state.worn().filter(id::equals).isPresent()) return Outcome.WORN;
        change(player, s -> s.add(id, -1));
        return Outcome.DONE;
    }

    /** Gives one and says so. */
    public void give(ServerPlayer player, String id) {
        change(player, s -> s.add(id, 1));
        Notices.card(player, Notice.Look.DONE, Component.translatable("message.rpgmod.rune.found", name(id)), Component.translatable("message.rpgmod.rune.found.how", Component.keybind("key.rpgmod.runes")));
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1, 0.8F);
    }

    /** Said once the weapon can carry what two of them become (decision 0079). */
    private static void teachMerging(ServerPlayer player) {
        Notices.card(player, Notice.Look.LESSON, Component.translatable("message.rpgmod.rune.merge_open"), Component.translatable("message.rpgmod.rune.merge_open.how"),
                Component.translatable("message.rpgmod.rune.merge_open.where", Component.keybind("key.rpgmod.status")));
    }

    private Component name(String id) {
        return rune(id).<Component>map(rune -> Component.translatable(rune.name())).orElse(Component.literal(id));
    }

    /** For operators and tests. */
    public void clear(ServerPlayer player) {
        change(player, s -> RuneState.NONE);
    }

    private record Give(Runes runes, String rune) implements Effect {
        @Override
        public void apply(RuleContext ctx) {
            runes.give(ctx.player(), rune);
            ctx.gained(runes.name(rune));
        }

        @Override
        public Optional<Component> describe() {
            return Optional.of(runes.name(rune));
        }

        @Override
        public void check(Consumer<String> problem) {
            if (runes.rune(rune).isEmpty()) problem.accept("gives unknown rune " + rune);
        }
    }

    /**
     * One of these, each as likely, or most of the time nothing. Never before the player has had their first.
     *
     * @param atFirst the chance right after one was found
     * @param rise    added to it for every time in a row there was nothing, wherever that was
     */
    private record Find(Runes runes, List<String> from, double atFirst, double rise) implements Effect {
        @Override
        public void apply(RuleContext ctx) {
            ServerPlayer player = ctx.player();
            // The first one is the story's to give, and with it what one does with them (decision 0104).
            if (!runes.state(player).begun()) return;
            int misses = runes.state(player).misses();
            boolean found = player.getRandom().nextDouble() < atFirst + misses * rise;
            runes.change(player, s -> s.missed(found ? 0 : misses + 1));
            if (!found) return;
            String rune = from.get(player.getRandom().nextInt(from.size()));
            runes.give(player, rune);
            ctx.gained(runes.name(rune));
        }

        @Override
        public Optional<Component> describe() {
            return Optional.of(Component.translatable("reward.rpgmod.rune.sometimes"));
        }

        @Override
        public void check(Consumer<String> problem) {
            from.stream().filter(id -> runes.rune(id).isEmpty()).forEach(id -> problem.accept("gives unknown rune " + id));
        }
    }
}
