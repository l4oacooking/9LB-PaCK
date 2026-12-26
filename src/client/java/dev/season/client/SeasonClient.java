package dev.season.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.season.Season;
import dev.season.client.phone.Banners;
import dev.season.client.phone.HomeScreen;
import dev.season.phone.PhoneItem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;

public class SeasonClient implements ClientModInitializer {
	/** All keys of the mod are in this group of the controls menu. */
	public static final KeyMapping.Category KEYS = KeyMapping.Category.register(Season.id("main"));

	/** @param key a constant of {@link InputConstants}. Taken in the user's setup: W A S D Q E T P X V L G R F I K O H Y N Z J. */
	public static KeyMapping key(String name, int key) { return KeyBindingHelper.registerKeyBinding(new KeyMapping("key.season." + name, key, KEYS)); }

	@Override public void onInitializeClient() {
		KeyMapping phone = key("phone", InputConstants.KEY_U);
		PhoneItem.open = HomeScreen::open;
		Banners.init();
		ClientTickEvents.END_CLIENT_TICK.register(mc -> { while (phone.consumeClick()) if (mc.screen == null && mc.player != null) HomeScreen.open(); });
	}
}
