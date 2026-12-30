package dev.season.arena.mixin;

import dev.season.arena.Mirror;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProgressListener;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The copy of the world is left out when all worlds are saved, and maps drawn in it are not the real ones. */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin implements Mirror.Works {
	private boolean season$arena() { return Mirror.is((Level) (Object) this); }

	@Inject(method = "save", at = @At("HEAD"), cancellable = true, require = 1)
	private void season$arenaNoSave(ProgressListener progress, boolean flush, boolean skip, CallbackInfo ci) { if (season$arena()) ci.cancel(); }

	@Inject(method = "tickRateManager", at = @At("HEAD"), cancellable = true, require = 1)
	private void season$arenaStill(CallbackInfoReturnable<TickRateManager> ci) {
		TickRateManager still = Mirror.still((Level) (Object) this);
		if (still != null) ci.setReturnValue(still);
	}

	@Inject(method = "getMapData", at = @At("HEAD"), cancellable = true)
	private void season$arenaMap(MapId id, CallbackInfoReturnable<MapItemSavedData> ci) { if (season$arena()) ci.setReturnValue(Mirror.map((ServerLevel) (Object) this, id)); }

	@Inject(method = "setMapData", at = @At("HEAD"), cancellable = true)
	private void season$arenaMap(MapId id, MapItemSavedData data, CallbackInfo ci) { if (season$arena()) { Mirror.map((ServerLevel) (Object) this, id, data); ci.cancel(); } }

	@Inject(method = "getFreeMapId", at = @At("HEAD"), cancellable = true)
	private void season$arenaNewMap(CallbackInfoReturnable<MapId> ci) { if (season$arena()) ci.setReturnValue(Mirror.newMap((ServerLevel) (Object) this)); }
}
