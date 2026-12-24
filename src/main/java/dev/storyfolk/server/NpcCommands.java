package dev.storyfolk.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.storyfolk.core.NpcProfile;
import dev.storyfolk.entity.NpcEntity;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Comparator;
import java.util.List;

public final class NpcCommands {
    private NpcCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("storyfolk")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("reload").executes(context -> reload(context.getSource())))
                .then(Commands.literal("template")
                        .then(Commands.literal("save")
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .executes(NpcCommands::saveTemplate)))
                        .then(Commands.literal("spawn")
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .executes(NpcCommands::spawnTemplate)))
                        .then(Commands.literal("list").executes(context -> listTemplates(context.getSource()))))
                .then(Commands.literal("reset")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(NpcCommands::reset)))
                .then(Commands.literal("reputation")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("faction", StringArgumentType.word())
                                        .then(Commands.argument("value", IntegerArgumentType.integer(-1000, 1000))
                                                .executes(NpcCommands::reputation))))));
    }

    private static int reload(CommandSourceStack source) {
        List<String> errors = ContentManager.reload();
        errors.forEach(error -> source.sendFailure(Component.literal(error)));
        source.sendSuccess(() -> Component.translatable("storyfolk.reloaded",
                ContentManager.dialogues().size(), ContentManager.quests().size(),
                ContentManager.shops().size()), true);
        return errors.isEmpty() ? 1 : 0;
    }

    private static int saveTemplate(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        String name = StringArgumentType.getString(context, "name");
        NpcEntity npc = player.serverLevel()
                .getEntitiesOfClass(NpcEntity.class, player.getBoundingBox().inflate(5.0D)).stream()
                .min(Comparator.comparingDouble((NpcEntity e) -> e.distanceToSqr(player)))
                .orElse(null);
        if (npc == null) {
            context.getSource().sendFailure(Component.translatable("storyfolk.template.no_npc"));
            return 0;
        }
        if (!ContentManager.saveTemplate(name, npc.profile())) {
            context.getSource().sendFailure(Component.translatable("storyfolk.template.failed", name));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.translatable("storyfolk.template.saved", name), true);
        return 1;
    }

    private static int spawnTemplate(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        String name = StringArgumentType.getString(context, "name");
        NpcProfile profile = ContentManager.loadTemplate(name);
        if (profile == null) {
            context.getSource().sendFailure(Component.translatable("storyfolk.template.failed", name));
            return 0;
        }
        profile.work = null;
        profile.patrol.clear();
        profile.followPlayer = "";
        NpcEntity.spawn(player.serverLevel(), player.blockPosition(), player.getYRot() + 180.0F, profile);
        return 1;
    }

    private static int listTemplates(CommandSourceStack source) {
        String list = String.join(", ", ContentManager.templates());
        source.sendSuccess(() -> Component.literal(list.isEmpty() ? "-" : list), false);
        return 1;
    }

    private static int reset(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        StoryData.get(player.server).reset(player.getUUID());
        context.getSource().sendSuccess(() -> Component.translatable("storyfolk.reset",
                player.getGameProfile().getName()), true);
        return 1;
    }

    private static int reputation(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        String faction = StringArgumentType.getString(context, "faction");
        int value = IntegerArgumentType.getInteger(context, "value");
        StoryService.state(player).reputation.put(faction, value);
        StoryData.get(player.server).setDirty();
        context.getSource().sendSuccess(() -> Component.literal(faction + " = " + value), true);
        return 1;
    }
}
