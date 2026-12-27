package dev.itzgamesgd.rpgmod.gametest.ui;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.core.ui.Notice;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;

/** News on their way to the client (decision 0065). */
public final class NoticeGameTests {
    @GameTest
    public void everyLookArrivesAsItWasSentAndEmptyLinesAreLeftOut(GameTestHelper ctx) {
        RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, ctx.getLevel().registryAccess());
        for (Notice.Look look : Notice.Look.values()) {
            Notice sent = new Notice(look, look == Notice.Look.DANGER, Component.literal("title"),
                    List.of(Component.empty(), Component.translatable("some.key", 3)), 40, look == Notice.Look.LEVEL ? Optional.of(RpgIds.id(RpgSounds.LEVEL_UP.path())) : Optional.empty());
            ctx.assertTrue(sent.lines().size() == 1, "what gives nothing has no line, but there are " + sent.lines().size());
            Notice got = Notice.CODEC.parse(ops, Notice.CODEC.encodeStart(ops, sent).getOrThrow()).getOrThrow();
            ctx.assertTrue(got.equals(sent), "sent " + sent + ", got " + got);
        }
        ctx.succeed();
    }
}
