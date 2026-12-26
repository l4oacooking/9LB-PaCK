package dev.season.client.look.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.realmsclient.gui.screens.RealmsNotificationsScreen;
import dev.season.client.look.StartScreen;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** What Minecraft draws around its buttons goes where {@link StartScreen} wants it. Where one of these does not fit, because another program has its own start screen, nothing changes. */
@Mixin(TitleScreen.class)
abstract class TitleScreenMixin {
	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/TitleScreen;renderPanorama(Lnet/minecraft/client/gui/GuiGraphics;F)V"))
	private void season$panel(TitleScreen me, GuiGraphics g, float partial, Operation<Void> panorama) {
		panorama.call(me, g, partial);
		StartScreen.panel(me, g);
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/LogoRenderer;renderLogo(Lnet/minecraft/client/gui/GuiGraphics;IF)V"))
	private void season$logo(LogoRenderer logo, GuiGraphics g, int width, float alpha, Operation<Void> draw) { if (!StartScreen.ours(this)) draw.call(logo, g, width, alpha); }

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/SplashRenderer;render(Lnet/minecraft/client/gui/GuiGraphics;ILnet/minecraft/client/gui/Font;F)V"))
	private void season$splash(SplashRenderer splash, GuiGraphics g, int width, Font font, float alpha, Operation<Void> draw) {
		if (StartScreen.ours(this)) StartScreen.splash(g, width, () -> draw.call(splash, g, width, font, alpha));
		else draw.call(splash, g, width, font, alpha);
	}

	/** The little signs for news of Realms sit where its button was. */
	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/realmsclient/gui/screens/RealmsNotificationsScreen;render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"))
	private void season$realms(RealmsNotificationsScreen news, GuiGraphics g, int x, int y, float partial, Operation<Void> draw) { if (!StartScreen.ours(this)) draw.call(news, g, x, y, partial); }
}
