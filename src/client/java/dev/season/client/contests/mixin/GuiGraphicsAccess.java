package dev.season.client.contests.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.state.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The list of what is drawn in this frame. The game has no way to put a large picture of a thing into it, and Fabric only registers who draws it. */
@Mixin(GuiGraphics.class)
public interface GuiGraphicsAccess {
	@Accessor("guiRenderState") GuiRenderState season$contests$list();
}
