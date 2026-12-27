package dev.season.client.look;

import dev.season.Season;
import net.caffeinemc.mods.sodium.api.config.ConfigEntryPoint;
import net.caffeinemc.mods.sodium.api.config.structure.ConfigBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Our page in the video settings, which are Sodium's in both packs. Only Sodium loads this class, so the mod also works without it. */
public final class VideoSettings implements ConfigEntryPoint {
	@Override public void registerConfigLate(ConfigBuilder make) {
		if (!Borderless.possible()) return;
		make.registerOwnModOptions().addPage(make.createOptionPage().setName(Component.literal("Borderless")).addOptionGroup(make.createOptionGroup().addOption(
			make.createBooleanOption(Season.id("borderless")).setName(Component.literal("Borderless Full Screen"))
				.setTooltip(Component.literal("The game fills the whole screen, but it is still a window: you can switch to other programs without a black screen. F11 turns it on and off too."))
				.setDefaultValue(true).setStorageHandler(() -> Minecraft.getInstance().options.save()).setBinding(Borderless::set, Borderless::active))));
	}
}
