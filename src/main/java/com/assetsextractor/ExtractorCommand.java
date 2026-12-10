package com.assetsextractor;

import com.assetsextractor.export.EntityExporter;
import com.assetsextractor.export.PackModels;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

import java.nio.file.Path;

/**
 * {@code /assetsextractor}, a client command for resource pack authors:
 * <ul>
 * <li>{@code export entity}: writes the model and the texture of the mob you look at into a zip (also a ready resource pack)</li>
 * <li>{@code export armor}, {@code export item}: planned, not in this version</li>
 * </ul>
 */
public final class ExtractorCommand {
	private ExtractorCommand() {}

	public static void register(RegisterClientCommandsEvent event) {
		final CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

		dispatcher.register(Commands.literal("assetsextractor")
				.executes(ExtractorCommand::help)
				.then(Commands.literal("help").executes(ExtractorCommand::help))
				.then(Commands.literal("check").executes(context -> check()))
				.then(Commands.literal("export")
						.then(Commands.literal("entity").executes(context -> exportEntity()))
						.then(Commands.literal("armor").executes(context -> notYet("armor")))
						.then(Commands.literal("item").executes(context -> notYet("item")))));
	}

	private static void say(Component component) {
		final Minecraft mc = Minecraft.getInstance();

		if (mc.player != null)
			mc.player.sendSystemMessage(component);
	}

	private static void say(String key, ChatFormatting color, Object... args) {
		say(Component.translatable(key, args).withStyle(color));
	}

	/** A chat line that opens the file or folder when clicked */
	private static Component link(Component text, Path path) {
		return text.copy().withStyle(style -> style.withColor(ChatFormatting.AQUA).withUnderlined(true)
				.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, path.toAbsolutePath().toString()))
				.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(path.toAbsolutePath().toString()))));
	}

	private static int help(CommandContext<CommandSourceStack> context) {
		say("assets_extractor.cmd.help.title", ChatFormatting.GOLD);
		say("assets_extractor.cmd.help.entity", ChatFormatting.GRAY);
		say("assets_extractor.cmd.help.check", ChatFormatting.GRAY);
		say("assets_extractor.cmd.help.armor", ChatFormatting.GRAY);
		say("assets_extractor.cmd.help.item", ChatFormatting.GRAY);

		return 1;
	}

	private static int notYet(String what) {
		say("assets_extractor.cmd.notyet", ChatFormatting.YELLOW, what);

		return 0;
	}

	/** {@code check}: does the mob you look at have a model file in a resource pack, and what happened when it was applied */
	private static int check() {
		final Entity target = Minecraft.getInstance().crosshairPickEntity;

		if (target == null) {
			say("assets_extractor.cmd.export.noentity", ChatFormatting.RED);

			return 0;
		}

		final ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
		final PackModels.Status status = PackModels.status(id);

		if (!status.fileFound()) {
			say("assets_extractor.cmd.check.nofile", ChatFormatting.YELLOW, id.toString(), status.expectedPath());

			return 0;
		}

		if (status.lines().isEmpty()) {
			say("assets_extractor.cmd.check.notapplied", ChatFormatting.YELLOW, id.toString());

			return 0;
		}

		say("assets_extractor.cmd.check.found", ChatFormatting.GREEN, id.toString());

		for (String line : status.lines())
			say(Component.literal(line).withStyle(line.startsWith("Warning") || line.startsWith("NOT") || line.startsWith("Failed") ? ChatFormatting.YELLOW : ChatFormatting.GRAY));

		return 1;
	}

	private static int exportEntity() {
		final Entity target = Minecraft.getInstance().crosshairPickEntity;

		if (target == null) {
			say("assets_extractor.cmd.export.noentity", ChatFormatting.RED);

			return 0;
		}

		try {
			final EntityExporter.Result result = EntityExporter.export(target);

			say("assets_extractor.cmd.export.done", ChatFormatting.GREEN, result.id, result.parts, result.cubes);
			say("assets_extractor.cmd.export.format", ChatFormatting.AQUA, result.modelType, result.modelClass);

			if (result.textureCopied)
				say("assets_extractor.cmd.export.texture", ChatFormatting.GRAY, result.texture);
			else
				say("assets_extractor.cmd.export.notexture", ChatFormatting.YELLOW, result.texture);

			say("assets_extractor.cmd.export.file", ChatFormatting.AQUA, result.modelFile);

			if (result.warnings > 0)
				say("assets_extractor.cmd.export.warnings", ChatFormatting.YELLOW, result.warnings);

			say(link(Component.translatable("assets_extractor.cmd.export.open", result.file.getFileName().toString()), result.file.getParent()));

			return 1;
		}
		catch (EntityExporter.ExportException ex) {
			say(ex.key, ChatFormatting.RED, ex.args);

			return 0;
		}
		catch (RuntimeException ex) {
			Extractor.LOGGER.error("Export failed", ex);
			say("assets_extractor.cmd.export.failed", ChatFormatting.RED, String.valueOf(ex));

			return 0;
		}
	}
}
