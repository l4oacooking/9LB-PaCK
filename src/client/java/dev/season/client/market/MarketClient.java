package dev.season.client.market;

import dev.season.Season;
import dev.season.client.ClientNet;
import dev.season.client.phone.PhoneApps;
import dev.season.client.ui.SeasonScreen;
import dev.season.market.Market;
import dev.season.market.MarketNet;
import dev.season.market.StallBlock;
import dev.season.market.StallEntity;
import dev.season.market.StallMenu;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.world.inventory.AbstractContainerMenu;

public final class MarketClient implements ClientModInitializer {
	@Override public void onInitializeClient() {
		BlockEntityRendererRegistry.register(Market.DISPLAY_ENTITY, DisplayRenderer::new);
		BlockEntityRendererRegistry.register(Market.STALL_ENTITY, StallRenderer::new);
		// The awning's edge and the lamp have holes.
		BlockRenderLayerMap.putBlock(Market.STALL, ChunkSectionLayer.CUTOUT);
		PhoneApps.add(MarketNet.APP, "Market", Season.id("textures/gui/app/market.png"), 20, MarketApp::new, () -> MarketData.offers);
		StallBlock.open = pos -> { Minecraft mc = Minecraft.getInstance(); if (mc.level.getBlockEntity(pos) instanceof StallEntity be) mc.setScreen(new BuyScreen(be)); };

		ClientNet.on(MarketNet.State.TYPE, m -> { MarketData.set(m); if (Minecraft.getInstance().screen instanceof MarketPage p) p.changed(); });
		ClientNet.on(MarketNet.Mine.TYPE, m -> { MarketData.offers = m.offers(); MarketData.balance = m.balance(); });
		ClientNet.on(MarketNet.Compare.TYPE, m -> MarketData.compare = m);
		ClientNet.on(MarketNet.Answer.TYPE, m -> {
			if (Minecraft.getInstance().screen instanceof StockScreen s) s.say(m.text(), m.bad());
			else if (Minecraft.getInstance().screen instanceof MarketPage p) p.note(m.text(), m.bad());
			else if (Minecraft.getInstance().screen instanceof SeasonScreen s) s.say(m.text(), m.bad());
		});
		ClientNet.on(MarketNet.Stock.TYPE, MarketClient::stock);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(MarketData::clear));
	}

	/** Puts our menu in place of the plain chest that was just opened, with everything that is already in it. Messages of the server find it by its number. */
	private static void stock(MarketNet.Stock m) {
		Minecraft mc = Minecraft.getInstance();
		AbstractContainerMenu chest = mc.player.containerMenu;
		if (chest.containerId != m.menu()) return;
		StallMenu mine = new StallMenu(m.menu(), mc.player.getInventory(), m.at());
		mine.initializeContents(chest.getStateId(), chest.getItems(), chest.getCarried());
		mc.player.containerMenu = mine;
		mc.setScreen(new StockScreen(mine, mc.player.getInventory()));
	}
}
