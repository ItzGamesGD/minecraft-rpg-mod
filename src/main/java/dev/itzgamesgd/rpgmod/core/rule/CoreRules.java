package dev.itzgamesgd.rpgmod.core.rule;

import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.item.Keepsakes;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.item.Supplies;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import dev.itzgamesgd.rpgmod.core.ui.Notices;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** The parts that need only the profile and the materials. */
final class CoreRules {
    private CoreRules() {
    }

    static void register() {
        Rules.condition("rpgmod:all_of", fields -> new AllOf(conditions(fields)));
        Rules.condition("rpgmod:any_of", fields -> new AnyOf(conditions(fields)));
        Rules.condition("rpgmod:not", fields -> new Not(Rules.condition(fields.get("condition"), fields.at("condition"))));
        Rules.condition("rpgmod:unlocked", fields -> new Unlocked(fields.text("unlock")));
        Rules.effect("rpgmod:give_money", fields -> new GiveMoney(fields.optionalText("currency").orElse(Currencies.GOLD), Amount.parse(fields.get("amount"), fields.at("amount"))));
        Rules.effect("rpgmod:give_material", fields -> new GiveMaterial(fields.text("material"), Amount.parse(fields.get("amount"), fields.at("amount"))));
        Rules.effect("rpgmod:give_supply", fields -> new GiveSupply(fields.text("supply"), Amount.parse(fields.get("amount"), fields.at("amount"))));
        Rules.effect("rpgmod:give_keepsake", fields -> new GiveKeepsake(fields.text("keepsake")));
        Rules.effect("rpgmod:take_keepsake", fields -> new TakeKeepsake(fields.text("keepsake"), fields.optionalText("message").orElse("message.rpgmod.keepsake.given")));
        Rules.effect("rpgmod:unlock", fields -> new Unlock(fields.text("unlock"), fields.optionalText("message")));
    }

    private static List<Condition> conditions(Fields fields) {
        List<Condition> conditions = new ArrayList<>();
        fields.list("conditions").forEach(c -> conditions.add(Rules.condition(c, fields.at("conditions") + "[" + conditions.size() + "]")));
        return List.copyOf(conditions);
    }

    private static PlayerProfiles profiles(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer());
    }

    record AllOf(List<Condition> conditions) implements Condition {
        @Override
        public boolean test(ServerPlayer player) {
            return conditions.stream().allMatch(c -> c.test(player));
        }

        @Override
        public void fulfil(ServerPlayer player) {
            conditions.forEach(c -> c.fulfil(player));
        }

        @Override
        public void check(Consumer<String> problem) {
            conditions.forEach(c -> c.check(problem));
        }
    }

    record AnyOf(List<Condition> conditions) implements Condition {
        @Override
        public boolean test(ServerPlayer player) {
            return conditions.stream().anyMatch(c -> c.test(player));
        }

        @Override
        public void check(Consumer<String> problem) {
            conditions.forEach(c -> c.check(problem));
        }
    }

    record Not(Condition condition) implements Condition {
        @Override
        public boolean test(ServerPlayer player) {
            return !condition.test(player);
        }

        @Override
        public void check(Consumer<String> problem) {
            condition.check(problem);
        }
    }

    record Unlocked(String unlock) implements Condition {
        @Override
        public boolean test(ServerPlayer player) {
            return profiles(player).get(player.getUUID()).unlocks().contains(unlock);
        }

        @Override
        public void fulfil(ServerPlayer player) {
            profiles(player).update(player.getUUID(), p -> p.withUnlock(unlock));
        }
    }

    record Sometimes(double chance, Effect effect) implements Effect {
        @Override
        public void apply(RuleContext ctx) {
            if (ctx.player().getRandom().nextDouble() < chance) effect.apply(ctx);
        }

        @Override
        public void check(Consumer<String> problem) {
            effect.check(problem);
        }
    }

    record GiveMoney(String currency, Amount amount) implements Effect {
        @Override
        public void apply(RuleContext ctx) {
            ServerPlayer player = ctx.player();
            int money = amount.roll(player.getRandom());
            profiles(player).update(player.getUUID(), p -> p.addMoney(currency, money));
            ctx.gained(Component.translatable("message.rpgmod.hunting.material", Currencies.name(currency), money));
        }

        @Override
        public Optional<Component> describe() {
            return Optional.of(Component.translatable("message.rpgmod.hunting.material", Currencies.name(currency), amount.describe()));
        }

        @Override
        public void check(Consumer<String> problem) {
            if (!Currencies.exists(currency)) problem.accept("gives unknown currency " + currency);
        }
    }

    /** Straight into the player's pouch, not onto the ground, so nobody else picks it up. */
    record GiveMaterial(String material, Amount amount) implements Effect {
        @Override
        public void apply(RuleContext ctx) {
            ServerPlayer player = ctx.player();
            int count = amount.roll(player.getRandom());
            Materials.add(player, material, count);
            ctx.gained(Component.translatable("message.rpgmod.hunting.material", Materials.name(material), count));
        }

        @Override
        public Optional<Component> describe() {
            return Optional.of(Component.translatable("message.rpgmod.hunting.material", Materials.name(material), amount.describe()));
        }

        @Override
        public void check(Consumer<String> problem) {
            if (!Materials.exists(material)) problem.accept("gives unknown material " + material);
        }
    }

    /** Something to use, as an item. */
    record GiveSupply(String supply, Amount amount) implements Effect {
        @Override
        public void apply(RuleContext ctx) {
            int count = amount.roll(ctx.player().getRandom());
            Supplies.give(ctx.player(), supply, count);
            ctx.gained(Component.translatable("message.rpgmod.hunting.material", Supplies.name(supply), count));
        }

        @Override
        public Optional<Component> describe() {
            return Optional.of(Component.translatable("message.rpgmod.hunting.material", Supplies.name(supply), amount.describe()));
        }

        @Override
        public void check(Consumer<String> problem) {
            if (!Supplies.exists(supply)) problem.accept("gives unknown supply " + supply);
        }
    }

    /** Something of the story to carry. */
    record GiveKeepsake(String keepsake) implements Effect {
        @Override
        public void apply(RuleContext ctx) {
            Keepsakes.give(ctx.player(), keepsake);
            ctx.gained(Keepsakes.name(keepsake));
        }

        @Override
        public Optional<Component> describe() {
            return Optional.of(Keepsakes.name(keepsake));
        }

        @Override
        public void check(Consumer<String> problem) {
            if (!Keepsakes.exists(keepsake)) problem.accept("gives unknown keepsake " + keepsake);
        }
    }

    /** @param message what the card that names it says above */
    record TakeKeepsake(String keepsake, String message) implements Effect {
        @Override
        public void apply(RuleContext ctx) {
            if (Keepsakes.take(ctx.player(), keepsake)) Notices.card(ctx.player(), Notice.Look.PLACE, Component.translatable(message), Keepsakes.name(keepsake));
        }

        @Override
        public void check(Consumer<String> problem) {
            if (!Keepsakes.exists(keepsake)) problem.accept("takes unknown keepsake " + keepsake);
        }
    }

    /** @param message told once, when the player did not have it before */
    record Unlock(String unlock, Optional<String> message) implements Effect {
        @Override
        public void apply(RuleContext ctx) {
            PlayerProfiles profiles = profiles(ctx.player());
            PlayerProfile before = profiles.get(ctx.player().getUUID());
            if (before.unlocks().contains(unlock)) return;
            profiles.update(ctx.player().getUUID(), p -> p.withUnlock(unlock));
            message.ifPresent(text -> Notices.card(ctx.player(), Notice.Look.PLACE, Component.translatable(text)));
        }
    }
}
