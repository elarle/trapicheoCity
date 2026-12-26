package com.trapicheocity.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.trapicheocity.item.ModItems;
import com.trapicheocity.network.CityPayloads;
import com.trapicheocity.worldgen.city.asset.Facing;
import com.trapicheocity.worldgen.city.asset.HeightReference;
import com.trapicheocity.worldgen.city.config.ChunkTypeId;
import com.trapicheocity.worldgen.city.config.CityConfigManager;
import com.trapicheocity.worldgen.city.config.CityEditorConfig;
import com.trapicheocity.worldgen.city.config.PlacementRule;
import com.trapicheocity.worldgen.city.config.StructureDef;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

public final class CityCommands {
    private CityCommands() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register(CityCommands::register);
    }

    private static int addRule(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx) {
        PlacementRule rule = new PlacementRule(
                StringArgumentType.getString(ctx, "id"),
                ChunkTypeId.valueOf(StringArgumentType.getString(ctx, "chunkType").toUpperCase()),
                StringArgumentType.getString(ctx, "structure"),
                IntegerArgumentType.getInteger(ctx, "u"),
                IntegerArgumentType.getInteger(ctx, "v"),
                HeightReference.valueOf(StringArgumentType.getString(ctx, "heightRef").toUpperCase()),
                IntegerArgumentType.getInteger(ctx, "y"),
                Facing.valueOf(StringArgumentType.getString(ctx, "facing").toUpperCase()),
                true);
        CityConfigManager.update(ctx.getSource().getLevel(), cfg -> cfg.withRule(rule));
        ctx.getSource().sendSuccess(() -> Component.literal("Saved rule " + rule.id()), true);
        return 1;
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context, Commands.CommandSelection selection) {
        dispatcher.register(Commands.literal("trapicheocity")
                .requires(src -> src.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
                .then(Commands.literal("give")
                        .then(Commands.literal("set_structure").executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            player.addItem(ModItems.SET_STRUCTURE.getDefaultInstance());
                            ctx.getSource().sendSuccess(() -> Component.literal("Gave Set Structure stick"), false);
                            return 1;
                        }))
                        .then(Commands.literal("mesa_builder").executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            player.addItem(ModItems.MESA_BUILDER.getDefaultInstance());
                            ctx.getSource().sendSuccess(() -> Component.literal("Gave Mesa Builder"), false);
                            return 1;
                        })))
                .then(Commands.literal("config")
                        .then(Commands.literal("dump").executes(ctx -> {
                            CityEditorConfig cfg = CityConfigManager.get(ctx.getSource().getServer());
                            ctx.getSource().sendSuccess(() -> Component.literal("City config: structures=" + cfg.structures().size() + " rules=" + cfg.rules().size()), false);
                            ctx.getSource().sendSuccess(() -> Component.literal(CityPayloads.toJson(cfg)), false);
                            return 1;
                        }))
                        .then(Commands.literal("reset").executes(ctx -> {
                            CityEditorConfig next = CityConfigManager.update(ctx.getSource().getLevel(), c -> CityEditorConfig.defaults());
                            ctx.getSource().sendSuccess(() -> Component.literal("Reset city config to defaults (" + next.rules().size() + " rules)"), true);
                            return 1;
                        })))
                .then(Commands.literal("structure")
                        .then(Commands.literal("list").executes(ctx -> {
                            CityEditorConfig cfg = CityConfigManager.get(ctx.getSource().getServer());
                            for (StructureDef def : cfg.structures()) {
                                ctx.getSource().sendSuccess(() -> Component.literal("- " + def.id() + " -> " + def.templateId() + " facing=" + def.authoredFacing().getName()), false);
                            }
                            return cfg.structures().size();
                        }))
                        .then(Commands.literal("add")
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .then(Commands.argument("template", StringArgumentType.greedyString()).executes(ctx -> {
                                            String id = StringArgumentType.getString(ctx, "id");
                                            String template = StringArgumentType.getString(ctx, "template");
                                            Identifier templateId = Identifier.parse(template.contains(":") ? template : "trapicheocity:" + template);
                                            StructureDef def = new StructureDef(id, templateId, BlockPos.ZERO, Direction.NORTH, true);
                                            CityConfigManager.update(ctx.getSource().getLevel(), cfg -> cfg.withStructure(def));
                                            ctx.getSource().sendSuccess(() -> Component.literal("Registered structure " + id + " -> " + templateId), true);
                                            return 1;
                                        })))))
                .then(Commands.literal("rule")
                        .then(Commands.literal("list").executes(ctx -> {
                            CityEditorConfig cfg = CityConfigManager.get(ctx.getSource().getServer());
                            for (PlacementRule rule : cfg.rules()) {
                                ctx.getSource().sendSuccess(() -> Component.literal("- " + rule.id() + " " + rule.chunkType() + " " + rule.structureId() + " u=" + rule.u() + " v=" + rule.v() + " y=" + rule.heightReference() + "+" + rule.yOffset() + " " + rule.facing()), false);
                            }
                            return cfg.rules().size();
                        }))
                        .then(Commands.literal("remove")
                                .then(Commands.argument("id", StringArgumentType.word()).executes(ctx -> {
                                    String id = StringArgumentType.getString(ctx, "id");
                                    CityConfigManager.update(ctx.getSource().getLevel(), cfg -> cfg.withoutRule(id));
                                    ctx.getSource().sendSuccess(() -> Component.literal("Removed rule " + id), true);
                                    return 1;
                                })))
                        .then(Commands.literal("add")
                                .then(Commands.argument("id", StringArgumentType.word())
                                        .then(Commands.argument("chunkType", StringArgumentType.word())
                                                .then(Commands.argument("structure", StringArgumentType.word())
                                                        .then(Commands.argument("u", IntegerArgumentType.integer(0, 15))
                                                                .then(Commands.argument("v", IntegerArgumentType.integer(0, 15))
                                                                        .executes(ctx -> {
                                                                            PlacementRule rule = new PlacementRule(
                                                                                    StringArgumentType.getString(ctx, "id"),
                                                                                    ChunkTypeId.valueOf(StringArgumentType.getString(ctx, "chunkType").toUpperCase()),
                                                                                    StringArgumentType.getString(ctx, "structure"),
                                                                                    IntegerArgumentType.getInteger(ctx, "u"),
                                                                                    IntegerArgumentType.getInteger(ctx, "v"),
                                                                                    HeightReference.GROUND, 0, Facing.INWARDS, true);
                                                                            CityConfigManager.update(ctx.getSource().getLevel(), cfg -> cfg.withRule(rule));
                                                                            ctx.getSource().sendSuccess(() -> Component.literal("Saved rule " + rule.id()), true);
                                                                            return 1;
                                                                        }))))))))
        );
    }
}
