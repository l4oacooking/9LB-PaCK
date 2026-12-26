package dev.season.client.museum;

import dev.season.Season;
import dev.season.client.ClientNet;
import dev.season.client.phone.PhoneApps;
import dev.season.client.ui.SeasonScreen;
import dev.season.museum.DeskBlock;
import dev.season.museum.Museum;
import dev.season.museum.MuseumNet;
import dev.season.museum.StandBlock;
import dev.season.museum.TreasureBlock;
import dev.season.museum.TreasureMenu;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.world.inventory.AbstractContainerMenu;

public final class MuseumClient implements ClientModInitializer {
	@Override public void onInitializeClient() {
		BlockEntityRendererRegistry.register(Museum.STAND, StandRenderer::new);
		// The glass is a few streaks of light with nothing between them.
		BlockRenderLayerMap.putBlock(Museum.CASE, ChunkSectionLayer.CUTOUT);
		PhoneApps.add(MuseumNet.APP, "Museum", Season.id("textures/gui/app/museum.png"), 100, MuseumScreen::new);
		DeskBlock.open = pos -> Minecraft.getInstance().setScreen(new DeskScreen(pos));
		StandBlock.open = pos -> { Minecraft mc = Minecraft.getInstance(); if (mc.level.getBlockState(pos).getBlock() instanceof StandBlock b) mc.setScreen(new StandScreen(pos, b.look)); };
		TreasureBlock.open = pos -> Minecraft.getInstance().setScreen(new BuriedScreen(pos));

		ClientNet.on(MuseumNet.State.TYPE, m -> { Live.set(m); if (Minecraft.getInstance().screen instanceof Watching w) w.changed(); });
		ClientNet.on(MuseumNet.Answer.TYPE, m -> {
			if (Minecraft.getInstance().screen instanceof TreasureScreen s) s.say(m.text(), m.bad());
			else if (Minecraft.getInstance().screen instanceof SeasonScreen s) s.say(m.text(), m.bad());
		});
		ClientNet.on(MuseumNet.Chest.TYPE, MuseumClient::chest);
		ClientNet.on(MuseumNet.Picture.TYPE, m -> {
			Minecraft mc = Minecraft.getInstance();
			Screen before = mc.screen;
			// Not over a menu that was opened in the meantime.
			Sheets.prepare(m, () -> { if (mc.screen == before || mc.screen == null) mc.setScreen(new MapScreen(m)); });
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> { Live.clear(); Sheets.clear(); }));
	}

	/** Puts our menu in place of the plain chest that was just opened, with everything that is already in it. Messages of the server find it by its number. */
	private static void chest(MuseumNet.Chest m) {
		Minecraft mc = Minecraft.getInstance();
		AbstractContainerMenu chest = mc.player.containerMenu;
		if (chest.containerId != m.menu()) return;
		TreasureMenu mine = new TreasureMenu(m.menu(), mc.player.getInventory(), m.at());
		mine.initializeContents(chest.getStateId(), chest.getItems(), chest.getCarried());
		mc.player.containerMenu = mine;
		mc.setScreen(new TreasureScreen(mine, mc.player.getInventory(), m.from(), new BuryScreen.Draft()));
	}
}
