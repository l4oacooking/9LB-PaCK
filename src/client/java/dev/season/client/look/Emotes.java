package dev.season.client.look;

import dev.season.Season;
import java.lang.reflect.Method;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Emotecraft's emotes (X) and Groovebox's dances (J) both move the same arms and legs. So one ends as soon as the window of the other opens.
 * Both are found by name, because neither is there when this mod is built, and either may be missing.
 */
public final class Emotes implements ClientModInitializer {
	private static final String WHEEL = "io.github.kosmx.emotes.arch.screen.ingame.FastMenuScreen", DANCES = "dev.groovebox.client.dance.DanceScreen";

	@Override public void onInitializeClient() {
		FabricLoader loader = FabricLoader.getInstance();
		if (!loader.isModLoaded("emotecraft") || !loader.isModLoaded("groovebox")) return;
		try {
			Method stop = Class.forName("io.github.kosmx.emotes.api.events.client.ClientEmoteAPI").getMethod("stopEmote");
			Class<?> dances = Class.forName("dev.groovebox.dance.Dances"), want = Class.forName("dev.groovebox.dance.Dances$Want");
			CustomPacketPayload still = (CustomPacketPayload) want.getConstructor(int.class, float.class).newInstance(dances.getField("STOP").getInt(null), 0f);
			ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
				String name = screen.getClass().getName();
				if (mc.player == null) return;
				if (name.equals(WHEEL) && ClientPlayNetworking.canSend(still.type())) ClientPlayNetworking.send(still);
				else if (name.equals(DANCES)) try { stop.invoke(null); } catch (ReflectiveOperationException e) { Season.LOG.warn("The emote goes on", e); }
			});
		} catch (ReflectiveOperationException | RuntimeException e) { Season.LOG.warn("Emotes and dances do not know of each other", e); }
	}
}
