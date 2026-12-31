package dev.itzgamesgd.rpgmod.combat.classes;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import dev.itzgamesgd.rpgmod.core.StartLookup;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The start flow (decision 0017): a player who has not picked a class sees the class selection screen shortly after
 * joining, picks, and gets the class kit. The screen (decision 0027) only asks; the server decides. It comes back until
 * a class is picked.
 */
public final class ClassSelection implements StartLookup {
    /** The screen's one action. Its argument is the class id. */
    public static final String CHOOSE = "choose";
    /** Ticks after the player appears before the screen opens, so it does not open over the loading screen. */
    static final int OPEN_DELAY_TICKS = 40;

    private static final Logger LOGGER = LoggerFactory.getLogger(RpgIds.MOD_ID + "/classes");
    private static volatile ClassSelection current;

    private final ClassChoice choice = new ClassChoice(LOGGER);
    private final ScreenType<ClassView> screen = RpgScreens.register(RpgIds.id("class_select"), ClassView.CODEC, this::pressed);
    /** Players the screen has opened for since they joined. */
    private final Set<UUID> shown = new HashSet<>();

    private ClassSelection() {
    }

    /** Registers the start flow's events and commands. Called once by the combat module. */
    public static ClassSelection install(RpgServices services) {
        ClassSelection selection = new ClassSelection();
        current = selection;
        ServerLifecycleEvents.SERVER_STARTED.register(server -> selection.shown.clear());
        ServerTickEvents.END_SERVER_TICK.register(selection::tick);
        ServerPlayerEvents.JOIN.register(player -> ClassArmor.restore(player, selection.choice()));
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
                ClassCommands.register(dispatcher, selection));
        return selection;
    }

    /** The installed start flow, for tests. */
    public static ClassSelection current() {
        return current;
    }

    public ClassChoice choice() {
        return choice;
    }

    /** Whether the screen opened by itself for this player since they joined. Server thread only; for tests. */
    public boolean wasShown(UUID player) {
        return shown.contains(player);
    }

    /**
     * Whether the screen opens by itself on joining. On by default. The region capture ({@code -Drpgmod.regions=true})
     * turns it off so the screen does not cover its photos; {@code -Drpgmod.classSelect.autoOpen=true|false} overrides.
     */
    static boolean autoOpen() {
        String set = System.getProperty("rpgmod.classSelect.autoOpen");
        if (set != null) return Boolean.parseBoolean(set);
        return !Boolean.getBoolean("rpgmod.regions");
    }

    private void tick(MinecraftServer server) {
        if (server.getTickCount() % 10 != 0) return;
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        Set<UUID> online = new HashSet<>();
        for (ServerPlayer player : players) online.add(player.getUUID());
        shown.retainAll(online);
        if (!autoOpen()) return;
        PlayerProfiles profiles = PlayerProfiles.of(server);
        for (ServerPlayer player : players) {
            if (player.tickCount < OPEN_DELAY_TICKS || RpgScreens.isOpen(player, screen)) continue;
            if (profiles.get(player.getUUID()).classId().isPresent()) continue;
            if (open(player)) shown.add(player.getUUID());
        }
    }

    /** For the client, to say how it is drawn. */
    public ScreenType<ClassView> screen() {
        return screen;
    }

    /** Opens the class selection screen for the player. False if their client cannot show it. */
    boolean open(ServerPlayer player) {
        return RpgScreens.open(player, screen, view());
    }

    /** The screen's contents, the same for everyone. */
    public ClassView view() {
        return new ClassView(choice.roster().classes().stream().map(c -> new ClassView.Entry(c.id(), c.name(), c.selectable(),
                weapon(c.show()),
                c.show().outfit().stream().map(ClassSelection::piece).filter(stack -> !stack.isEmpty()).toList(),
                c.show().health(), c.show().mana(), c.show().stats())).toList());
    }

    private static ItemStack weapon(ClassDefinition.Show show) {
        ItemStack weapon = show.weapon().map(ClassSelection::item).orElse(ItemStack.EMPTY);
        if (!weapon.isEmpty()) show.weaponModel().ifPresent(model -> weapon.set(DataComponents.ITEM_MODEL, model));
        return weapon;
    }

    private static ItemStack piece(ClassDefinition.Piece piece) {
        ItemStack stack = item(piece.item());
        if (stack.isEmpty()) return stack;
        piece.model().ifPresent(model -> stack.set(DataComponents.ITEM_MODEL, model));
        Equippable goes = stack.get(DataComponents.EQUIPPABLE);
        if (goes != null) piece.worn().ifPresent(look -> stack.set(DataComponents.EQUIPPABLE,
                Equippable.builder(goes.slot()).setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID, look)).build()));
        return stack;
    }

    private static ItemStack item(Identifier id) {
        return BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    private void pressed(ServerPlayer player, String action, String classId) {
        if (!action.equals(CHOOSE)) return;
        if (choose(player, classId).outcome() == ClassChoice.Outcome.LOCKED) return;
        RpgScreens.close(player, screen);
    }

    /** Records the pick, hands out the kit and tells the player, whichever way they asked. */
    ClassChoice.Result choose(ServerPlayer player, String classId) {
        ClassChoice.Result result = choice.choose(player.level().getServer(), player.getUUID(), classId);
        if (result.outcome() == ClassChoice.Outcome.CHOSEN) {
            give(player, result.kit());
            Notices.card(player, Notice.Look.LESSON, Component.translatable("message.rpgmod.class.chosen", name(classId)),
                    Component.translatable("message.rpgmod.status.hint", Component.keybind("key.rpgmod.status")));
        }
        return result;
    }

    @Override
    public void startOver(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        String classId = choice.classOf(server, player.getUUID()).orElseGet(() -> choice.roster().classes().stream().filter(ClassDefinition::selectable).findFirst().orElseThrow().id());
        PlayerProfiles.of(server).reset(player.getUUID());
        player.getInventory().clearContent();
        give(player, choice.choose(server, player.getUUID(), classId).kit());
    }

    Component name(String classId) {
        return choice.roster().get(classId).<Component>map(d -> Component.translatable(d.name())).orElse(Component.literal(classId));
    }

    /** Hands the kit to the player: the weapon into an empty main hand, armor onto empty armor slots, the rest into the
     * inventory (dropped at the player's feet if it is full). */
    public static void give(ServerPlayer player, List<ItemStack> kit) {
        for (int i = 0; i < kit.size(); i++) {
            ItemStack stack = kit.get(i).copy();
            if (i == 0 && player.getMainHandItem().isEmpty()) {
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                continue;
            }
            EquipmentSlot slot = player.getEquipmentSlotForItem(stack);
            if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR && player.getItemBySlot(slot).isEmpty()) {
                player.setItemSlot(slot, stack);
                continue;
            }
            if (!player.getInventory().add(stack) && !stack.isEmpty()) {
                // Through the player's own drop, so that a bound weapon stays theirs while it lies there (decision 0025).
                player.drop(stack, false, Prediction.SERVER_ONLY);
            }
        }
    }
}
