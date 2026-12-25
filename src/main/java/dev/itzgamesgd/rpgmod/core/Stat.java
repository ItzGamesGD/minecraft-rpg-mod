package dev.itzgamesgd.rpgmod.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** What a player's own body is made of (decision 0045), in the order windows list it. Points can go into each. */
public enum Stat {
    HEALTH, HEALTH_REGEN, ATTACK, DEFENSE, MANA, MANA_REGEN;

    public static final Codec<Stat> CODEC = Codec.STRING.comapFlatMap(
            id -> byId(id).map(DataResult::success).orElseGet(() -> DataResult.error(() -> "there is no stat " + id)), Stat::id);

    /** How it is written in files, saves and translation keys. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<Stat> byId(String id) {
        return Arrays.stream(values()).filter(stat -> stat.id().equals(id)).findFirst();
    }
}
