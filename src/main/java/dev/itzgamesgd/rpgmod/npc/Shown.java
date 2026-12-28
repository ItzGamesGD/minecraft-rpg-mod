package dev.itzgamesgd.rpgmod.npc;

import com.mojang.math.Transformation;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Variant;
import net.minecraft.world.entity.decoration.Mannequin;
import org.joml.Vector3f;

/**
 * What the story shows: people, seats, horses, blocks, items and words that no save keeps and that, if they are one player's
 * own, nobody else sees (decisions 0057 and 0081). So everyone meets the world as far as their own story has come.
 */
final class Shown {
    private Shown() {
    }

    private static boolean to(Optional<UUID> only, ServerPlayer player) {
        return only.isEmpty() || only.get().equals(player.getUUID());
    }

    static Optional<Variant> color(String name) {
        return Arrays.stream(Variant.values()).filter(color -> color.getSerializedName().equals(name)).findFirst();
    }

    static final class Person extends Mannequin {
        private final Optional<UUID> only;

        Person(ServerLevel level, Optional<UUID> only) {
            super(EntityTypes.MANNEQUIN, level);
            this.only = only;
        }

        @Override
        public boolean broadcastToPlayer(ServerPlayer player) {
            return to(only, player) && super.broadcastToPlayer(player);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }

    /** A block at any size, or an empty one to sit on. */
    static final class Block extends Display.BlockDisplay {
        private final Optional<UUID> only;

        Block(ServerLevel level, Optional<UUID> only) {
            super(EntityTypes.BLOCK_DISPLAY, level);
            this.only = only;
        }

        @Override
        public boolean broadcastToPlayer(ServerPlayer player) {
            return to(only, player) && super.broadcastToPlayer(player);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }

    static final class Item extends Display.ItemDisplay {
        private final Optional<UUID> only;

        Item(ServerLevel level, Optional<UUID> only) {
            super(EntityTypes.ITEM_DISPLAY, level);
            this.only = only;
        }

        @Override
        public boolean broadcastToPlayer(ServerPlayer player) {
            return to(only, player) && super.broadcastToPlayer(player);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }

    /** It stands where it is put. */
    static final class Steed extends Horse {
        private final Optional<UUID> only;

        Steed(ServerLevel level, Optional<UUID> only, String color) {
            super(EntityTypes.HORSE, level);
            this.only = only;
            color(color).ifPresent(variant -> setComponent(DataComponents.HORSE_VARIANT, variant));
            setNoAi(true);
            setSilent(true);
            setPermanentlyInvulnerable(true);
            setPersistenceRequired();
        }

        @Override
        public boolean broadcastToPlayer(ServerPlayer player) {
            return to(only, player) && super.broadcastToPlayer(player);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }

    /** What the hand meets. */
    static final class Touch extends Interaction {
        private final Optional<UUID> only;

        Touch(ServerLevel level, Optional<UUID> only, float width, float height) {
            super(EntityTypes.INTERACTION, level);
            this.only = only;
            setWidth(width);
            setHeight(height);
            setResponse(true);
        }

        @Override
        public boolean broadcastToPlayer(ServerPlayer player) {
            return to(only, player) && super.broadcastToPlayer(player);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }

    /** Words written on something. */
    static final class Words extends Display.TextDisplay {
        private final Optional<UUID> only;

        Words(ServerLevel level, Optional<UUID> only, Component text, float size) {
            super(EntityTypes.TEXT_DISPLAY, level);
            this.only = only;
            setText(text);
            setBackgroundColor(0);
            setLineWidth(1000);
            setTransformation(new Transformation(null, null, new Vector3f(size), null));
        }

        /** The name of something, over it: it faces whoever looks. */
        static Words over(ServerLevel level, Optional<UUID> only, Component name) {
            Words words = new Words(level, only, name, 1);
            words.setBackgroundColor(INITIAL_BACKGROUND);
            words.setBillboardConstraints(BillboardConstraints.CENTER);
            return words;
        }

        @Override
        public boolean broadcastToPlayer(ServerPlayer player) {
            return to(only, player) && super.broadcastToPlayer(player);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }
}
