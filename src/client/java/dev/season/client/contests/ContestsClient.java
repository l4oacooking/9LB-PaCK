package dev.season.client.contests;

import dev.season.Season;
import dev.season.client.ClientNet;
import dev.season.client.phone.PhoneApps;
import dev.season.contests.Contests;
import dev.season.contests.Msg;
import dev.season.contests.ScreenBlockEntity;
import dev.season.contests.StageBlockEntity;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.SpecialGuiElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** The app "Contests", the vote, the showcase screens and the fireworks. */
public final class ContestsClient implements ClientModInitializer {
	@Override public void onInitializeClient() {
		Contests.client = new Contests.Client() {
			@Override public void stage(BlockPos at) { Minecraft mc = Minecraft.getInstance(); if (mc.level != null && mc.level.getBlockEntity(at) instanceof StageBlockEntity be) mc.setScreen(new PlateScreen(be)); }
			@Override public void screen(BlockPos at) { Minecraft mc = Minecraft.getInstance(); if (mc.level != null && mc.level.getBlockEntity(at) instanceof ScreenBlockEntity be) mc.setScreen(new ShowcaseScreen(be)); }
		};
		ClientNet.on(Msg.State.TYPE, Live::set);
		ClientNet.on(Msg.Said.TYPE, m -> {
			if (m.open() != 0) { ContestsScreen.opened(); if (Minecraft.getInstance().screen instanceof ContestsScreen) Minecraft.getInstance().setScreen(new ContestPage(m.open())); }
			if (!m.text().isEmpty()) Live.say(m.text(), m.bad());
		});
		ClientNet.on(Msg.Party.TYPE, m -> Fireworks.party(m.at()));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> { Live.clear(); Fireworks.clear(); }));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> { Live.tick(); Fireworks.tick(); });
		PhoneApps.add(Contests.APP, "Contests", Season.id("textures/gui/app/contests.png"), 80, ContestsScreen::new, Live::badge);
		SpecialGuiElementRegistry.register(c -> new LargeThing(c.vertexConsumers()));
		BlockEntityRendererRegistry.register(Contests.SCREEN_ENTITY, ScreenRenderer::new);
		BlockEntityRendererRegistry.register(Contests.STAGE_ENTITY, c -> new PlateRenderer<StageBlockEntity>());
		BlockEntityRendererRegistry.register(Contests.TROPHY_ENTITY, c -> new PlateRenderer<dev.season.contests.TrophyBlockEntity>());
	}
}
