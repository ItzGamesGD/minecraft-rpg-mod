package dev.itzgamesgd.rpgmod.core.vfx;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.itzgamesgd.rpgmod.core.GrowthParticles;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Dev commands for previewing growth VFX and switching smithing screen proposals:
 * <ul>
 *   <li>{@code /rpgmod ui smithing <default|a|b|c|d|e>}</li>
 *   <li>{@code /rpgmod vfx growth <name>}</li>
 * </ul>
 */
public final class GrowthVfxCommands {
    private static final List<String> PROPOSALS = List.of("default", "a", "b", "c", "d", "e");
    private static final List<String> GROWTH_NAMES = List.of(
            "enhance_spark", "breakthrough_ring", "rune_infuse",
            "rune_infuse_fire", "rune_infuse_lightning", "rune_unequip", "rune_combine", "level_up");

    private static final SuggestionProvider<CommandSourceStack> PROPOSAL_SUGGESTIONS =
            (ctx, builder) -> SharedSuggestionProvider.suggest(PROPOSALS, builder);
    private static final SuggestionProvider<CommandSourceStack> GROWTH_SUGGESTIONS =
            (ctx, builder) -> SharedSuggestionProvider.suggest(GROWTH_NAMES, builder);

    private GrowthVfxCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("rpgmod")
                .then(Commands.literal("ui")
                        .then(Commands.literal("smithing")
                                .then(Commands.argument("proposal", StringArgumentType.word())
                                        .suggests(PROPOSAL_SUGGESTIONS)
                                        .executes(GrowthVfxCommands::setSmithingProposal))))
                .then(Commands.literal("vfx")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("growth")
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .suggests(GROWTH_SUGGESTIONS)
                                        .executes(GrowthVfxCommands::playGrowth)))));
    }

    private static int setSmithingProposal(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String proposal = StringArgumentType.getString(ctx, "proposal").toLowerCase(Locale.ROOT);
        if (!PROPOSALS.contains(proposal)) {
            ctx.getSource().sendFailure(Component.translatable("command.rpgmod.ui.smithing.unknown", proposal));
            return 0;
        }
        if (ServerPlayNetworking.canSend(player, SmithingUiStylePayload.TYPE)) {
            ServerPlayNetworking.send(player, new SmithingUiStylePayload(proposal));
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("command.rpgmod.ui.smithing.set", proposal.toUpperCase(Locale.ROOT)), false);
        return 1;
    }

    private static int playGrowth(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String name = StringArgumentType.getString(ctx, "name").toLowerCase(Locale.ROOT);
        GrowthEffect.Kind kind;
        int color;
        String variant = "";
        switch (name) {
            case "enhance", "enhance_spark" -> {
                kind = GrowthEffect.Kind.ENHANCE;
                color = GrowthVfx.gradeColor(1);
            }
            case "breakthrough", "breakthrough_ring" -> {
                kind = GrowthEffect.Kind.BREAKTHROUGH;
                color = GrowthVfx.gradeColor(3);
            }
            case "rune_infuse" -> {
                kind = GrowthEffect.Kind.RUNE_EQUIP;
                color = GrowthParticles.elementColor("");
            }
            case "rune_infuse_fire" -> {
                kind = GrowthEffect.Kind.RUNE_EQUIP;
                variant = "fire";
                color = GrowthParticles.elementColor("fire");
            }
            case "rune_infuse_lightning" -> {
                kind = GrowthEffect.Kind.RUNE_EQUIP;
                variant = "lightning";
                color = GrowthParticles.elementColor("lightning");
            }
            case "rune_unequip" -> {
                kind = GrowthEffect.Kind.RUNE_UNEQUIP;
                color = GrowthParticles.elementColor("");
            }
            case "rune_combine" -> {
                kind = GrowthEffect.Kind.RUNE_COMBINE;
                variant = "fire";
                color = GrowthParticles.elementColor("fire");
            }
            case "level_up" -> {
                kind = GrowthEffect.Kind.LEVEL_UP;
                color = 0xFFD36B;
            }
            default -> {
                ctx.getSource().sendFailure(Component.translatable("command.rpgmod.vfx.growth.unknown", name));
                return 0;
            }
        }
        GrowthVfx.send(player, kind, color, variant);
        GrowthVfx.playPreviewSound(player, kind, variant);
        ctx.getSource().sendSuccess(() -> Component.translatable("command.rpgmod.vfx.growth.played", name), false);
        return 1;
    }
}
