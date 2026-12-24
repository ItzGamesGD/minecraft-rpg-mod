package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.combat.classes.ClassChoice;
import dev.itzgamesgd.rpgmod.combat.classes.ClassDefinition;
import dev.itzgamesgd.rpgmod.combat.status.Vitals;
import dev.itzgamesgd.rpgmod.core.GrowthLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolder;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.LevelGained;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.ui.HudType;
import dev.itzgamesgd.rpgmod.core.ui.RpgHuds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * The skills of a player's class (decision 0049): which are in the slots, casting them, and the points that make them
 * stronger. The client only says that a slot's key was pressed.
 */
public final class Skills {
    /** Points one slot can take. */
    static final int MAX_POINTS = 5;
    private static final int EVERY_TICKS = 5;
    private static volatile Skills current;

    public enum Outcome { CAST, NOT_NOW, NO_SKILL, CLOSED, NO_WEAPON, COOLING_DOWN, NO_MANA }

    private static final class State {
        private final long[] readyAt = new long[ClassDefinition.MOST_SKILLS];
        private SkillCast cast;
        private Optional<SkillBar> shown = Optional.empty();
    }

    /** @param level the level that opens it */
    private record Slot(Skill skill, int level) {
    }

    private final ClassChoice classes;
    private final GrowthLookup growth;
    private final Vitals vitals;
    private final DataFolder<Skill> skills = DataFolders.register("skills", (id, json) -> Skill.parse(json), this::check);
    private final HudType<SkillBar> hud = RpgHuds.register(RpgIds.id("skills"), SkillBar.CODEC);
    private final Map<UUID, State> states = new HashMap<>();

    private Skills(ClassChoice classes, GrowthLookup growth, Vitals vitals) {
        this.classes = classes;
        this.growth = growth;
        this.vitals = vitals;
    }

    /** Called once by the combat module. */
    public static Skills install(ClassChoice classes, GrowthLookup growth, Vitals vitals) {
        Skills skills = new Skills(classes, growth, vitals);
        current = skills;
        PayloadTypeRegistry.serverboundPlay().register(SkillPress.TYPE, SkillPress.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SkillPress.TYPE, (press, context) -> skills.press(context.player(), press.slot()));
        ServerTickEvents.END_SERVER_TICK.register(skills::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> skills.states.remove(listener.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> skills.states.clear());
        RpgEvents.listen(LevelGained.class, skills::learned);
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("rpgmod")
                .then(Commands.literal("skills").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("reset").then(Commands.argument("players", EntityArgument.players()).executes(c -> {
                            var players = EntityArgument.getPlayers(c, "players");
                            players.forEach(skills::reset);
                            c.getSource().sendSuccess(() -> Component.translatable("message.rpgmod.skill.reset", players.size()), true);
                            return players.size();
                        }))))));
        return skills;
    }

    /** The installed skills, for the client, which draws them, and for tests. */
    public static Skills current() {
        return current;
    }

    public HudType<SkillBar> hud() {
        return hud;
    }

    private void check(SortedMap<Identifier, Skill> files, Consumer<String> problem) {
        files.forEach((id, skill) -> skill.parts().forEach(part -> part.check(text -> problem.accept(id + " " + text))));
        for (ClassDefinition each : classes.roster().classes()) {
            each.skills().stream().filter(s -> !files.containsKey(s.skill())).forEach(s -> problem.accept("class " + each.id() + " has unknown skill " + s.skill()));
        }
    }

    /** In the order of the keys. */
    private List<Slot> slots(ServerPlayer player) {
        List<Slot> slots = new ArrayList<>();
        vitals.classOf(player).ifPresent(c -> c.skills().forEach(s -> skills.get(s.skill()).ifPresent(skill -> slots.add(new Slot(skill, s.level())))));
        return slots;
    }

    private SkillPoints spent(ServerPlayer player) {
        SkillPoints points = PlayerProfiles.of(player.level().getServer()).get(player.getUUID()).section(SkillPoints.SECTION);
        // An operator may have taken levels away.
        return points.spent() > growth.of(player).skillPoints() ? SkillPoints.NONE : points;
    }

    /** Points that are not spent, as long as there is a skill they could go into. */
    public int points(ServerPlayer player) {
        SkillPoints spent = spent(player);
        List<Slot> slots = slots(player);
        for (int i = 0; i < slots.size(); i++) {
            if (open(player, slots.get(i)) && spent.in(i) < MAX_POINTS) return growth.of(player).skillPoints() - spent.spent();
        }
        return 0;
    }

    private boolean open(ServerPlayer player, Slot slot) {
        return growth.of(player).level() >= slot.level();
    }

    /** Puts one free point into a slot. False if there is none, or the slot is closed or full. */
    public boolean spend(ServerPlayer player, int slot) {
        List<Slot> slots = slots(player);
        SkillPoints spent = spent(player);
        if (slot < 0 || slot >= slots.size() || !open(player, slots.get(slot)) || spent.in(slot) >= MAX_POINTS || points(player) == 0) return false;
        PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), p -> p.withSection(SkillPoints.SECTION, spent.more(slot)));
        return true;
    }

    /** For operators: every point free and every skill ready. */
    private void reset(ServerPlayer player) {
        PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), p -> p.withSection(SkillPoints.SECTION, SkillPoints.NONE));
        states.remove(player.getUUID());
    }

    private State state(ServerPlayer player) {
        return states.computeIfAbsent(player.getUUID(), id -> new State());
    }

    /** Casts the skill in the slot if everything it needs is there, and says what is missing if not. */
    public Outcome press(ServerPlayer player, int slot) {
        Outcome outcome = cast(player, slot);
        switch (outcome) {
            case CLOSED -> player.sendOverlayMessage(Component.translatable("message.rpgmod.skill.closed", slots(player).get(slot).level()));
            case NO_WEAPON, NO_MANA -> player.sendOverlayMessage(Component.translatable("message.rpgmod.skill." + outcome.name().toLowerCase(Locale.ROOT)));
            default -> { }
        }
        return outcome;
    }

    private Outcome cast(ServerPlayer player, int slot) {
        State state = state(player);
        if (player.isDeadOrDying() || player.isSpectator() || player.isSleeping() || player.isPassenger() || state.cast != null) return Outcome.NOT_NOW;
        List<Slot> slots = slots(player);
        if (slot < 0 || slot >= slots.size()) return Outcome.NO_SKILL;
        if (!open(player, slots.get(slot))) return Outcome.CLOSED;
        // Its strength is the weapon's, so it has to be in the hand.
        if (!ItemMarks.classWeapon(player.getMainHandItem()).equals(classes.classOf(player.level().getServer(), player.getUUID()))) return Outcome.NO_WEAPON;
        long now = player.level().getGameTime();
        if (now < state.readyAt[slot]) return Outcome.COOLING_DOWN;
        Skill skill = slots.get(slot).skill();
        if (!vitals.spendMana(player, skill.mana())) return Outcome.NO_MANA;
        state.readyAt[slot] = now + skill.cooldownTicks();
        state.cast = new SkillCast(skill, player.getAttributeValue(Attributes.ATTACK_DAMAGE) * skill.power(spent(player).in(slot)));
        player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getAttackAnimation(), true);
        show(player, state);
        return Outcome.CAST;
    }

    private void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            State state = state(player);
            if (state.cast != null && (player.isDeadOrDying() || !state.cast.run(player))) state.cast = null;
            if (server.getTickCount() % EVERY_TICKS == 0) show(player, state);
        }
    }

    private void show(ServerPlayer player, State state) {
        Optional<SkillBar> now = bar(player);
        if (!now.equals(state.shown) && RpgHuds.show(player, hud, now)) state.shown = now;
    }

    /** What is beside the hotbar. Empty without a class, or with one that has no skills yet. */
    public Optional<SkillBar> bar(ServerPlayer player) {
        List<Slot> slots = slots(player);
        if (slots.isEmpty()) return Optional.empty();
        State state = state(player);
        List<SkillBar.Slot> shown = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            shown.add(new SkillBar.Slot(slot.skill().icon(), slot.skill().mana(), slot.skill().cooldownTicks(), state.readyAt[i], open(player, slot) ? 0 : slot.level()));
        }
        return Optional.of(new SkillBar(shown));
    }

    /** For the status window. {@code attack} is the player's, with the class weapon. */
    public SkillsView view(ServerPlayer player, double attack) {
        SkillPoints spent = spent(player);
        List<Slot> slots = slots(player);
        List<SkillsView.Slot> shown = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            Skill skill = slot.skill();
            shown.add(new SkillsView.Slot(skill.name(), skill.icon(), skill.mana(), skill.cooldownTicks() / 20.0, attack * skill.damage(spent.in(i)),
                    spent.in(i), MAX_POINTS, open(player, slot) ? 0 : slot.level()));
        }
        return new SkillsView(points(player), shown);
    }

    private void learned(LevelGained gained) {
        ServerPlayer player = gained.player();
        List<Slot> slots = slots(player);
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            if (slot.level() <= gained.before() || slot.level() > gained.now()) continue;
            player.sendSystemMessage(Component.translatable("message.rpgmod.skill.learned", Component.translatable(slot.skill().name()),
                    Component.keybind("key.rpgmod.skill_" + (i + 1))));
        }
        int points = points(player);
        if (points > 0) player.sendSystemMessage(Component.translatable("message.rpgmod.skill.points", points, Component.keybind("key.rpgmod.status")));
    }
}
