package dev.season.client.arena.mixin;

import java.util.Map;
import java.util.UUID;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How many bars Minecraft shows at the top of the screen. The game tells nobody, and what the mod draws there has to stay clear of them. */
@Mixin(BossHealthOverlay.class)
public interface BossBars {
	@Accessor("events") Map<UUID, LerpingBossEvent> season$arena$all();
}
