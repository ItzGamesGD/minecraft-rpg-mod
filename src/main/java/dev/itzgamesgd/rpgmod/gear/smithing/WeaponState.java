package dev.itzgamesgd.rpgmod.gear.smithing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import net.minecraft.util.ExtraCodecs;

/**
 * How far a player's class weapon has come. It is kept in the profile, and the item only shows it, so losing or copying
 * the item changes nothing. The first smithing is also the repair: any step up mends a cracked weapon (decision 0020). A crack is seen and spoken of, but costs no attack (decision 0058).
 *
 * @param tier  counted from 0; a breakthrough leads to the next one's level 0 (decision 0051)
 * @param level within the tier
 */
public record WeaponState(int tier, int level, boolean cracked) {
    public static final WeaponState NEW = new WeaponState(0, false);

    public static final Codec<WeaponState> CODEC = RecordCodecBuilder.create(i -> i.group(
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("tier", 0).forGetter(WeaponState::tier),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("level", 0).forGetter(WeaponState::level),
            Codec.BOOL.optionalFieldOf("cracked", false).forGetter(WeaponState::cracked)).apply(i, WeaponState::new));

    public static final ProfileSection<WeaponState> SECTION = new ProfileSection<>("weapon", CODEC, NEW);

    /** Of the first tier. */
    public WeaponState(int level, boolean cracked) {
        this(0, level, cracked);
    }
}
