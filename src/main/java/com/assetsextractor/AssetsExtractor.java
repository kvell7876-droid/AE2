package com.assetsextractor;

import com.assetsextractor.export.PackModels;

import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = Extractor.MODID, dist = Dist.CLIENT)
public final class AssetsExtractor {
	public AssetsExtractor(IEventBus modBus, ModContainer container) {
		NeoForge.EVENT_BUS.addListener(ExtractorCommand::register);
		NeoForge.EVENT_BUS.addListener(PackModels::onRenderLiving);
		modBus.addListener(AssetsExtractor::registerReloadListeners);

		Extractor.LOGGER.info("AssetsExtractor {} loaded", container.getModInfo().getVersion());
	}

	private static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
		event.registerReloadListener((ResourceManagerReloadListener) manager -> PackModels.clear());
	}
}
