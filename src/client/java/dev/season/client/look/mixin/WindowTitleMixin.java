package dev.season.client.look.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The name of the pack on the window. "Minecraft" stays behind it, because recorders like Medal look for that word. */
@Mixin(Minecraft.class)
abstract class WindowTitleMixin {
	@Inject(method = "createTitle", at = @At("RETURN"), cancellable = true)
	private void season$name(CallbackInfoReturnable<String> title) { title.setReturnValue("9LB PaCK by L4oa - " + title.getReturnValue()); }
}
