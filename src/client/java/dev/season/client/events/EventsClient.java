package dev.season.client.events;

import dev.season.Season;
import dev.season.client.ClientNet;
import dev.season.client.phone.PhoneApps;
import dev.season.events.Events;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;

public final class EventsClient implements ClientModInitializer {
	@Override public void onInitializeClient() {
		ClientNet.on(Events.Now.TYPE, Current::set);
		ClientNet.on(Events.Sheet.TYPE, m -> { Current.sheet = m; if (Minecraft.getInstance().screen instanceof NewsScreen s) s.changed(); });
		ClientNet.on(Events.Answer.TYPE, m -> { if (Minecraft.getInstance().screen instanceof NewsScreen s) s.say(m.text(), false); });
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(Current::forget));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> { if (mc.level != null && !mc.isPaused()) Current.tick(mc); });
		PhoneApps.add("news", "News", Season.id("textures/gui/app/news.png"), 90, NewsScreen::new, () -> Current.now.unread() ? 1 : 0);
		EntityRendererRegistry.register(Events.CRATE, CrateRenderer::new);
		EntityRendererRegistry.register(Events.CART, CartRenderer::new);
		WorldRenderEvents.BEFORE_ENTITIES.register(Star::draw);
		// Behind the boss bars, so that notices and everything else lie on top of it.
		HudElementRegistry.attachElementBefore(VanillaHudElements.BOSS_BAR, Season.id("events_compass"), (g, delta) -> Compass.draw(g, delta.getGameTimeDeltaPartialTick(false)));
	}
}
