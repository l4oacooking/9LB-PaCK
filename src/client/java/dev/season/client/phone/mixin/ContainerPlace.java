package dev.season.client.phone.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where the window with the slots is. It moves when the recipe book opens. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerPlace {
	@Accessor("leftPos") int season$left();
	@Accessor("topPos") int season$top();
}
