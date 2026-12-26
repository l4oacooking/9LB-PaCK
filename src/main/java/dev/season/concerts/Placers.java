package dev.season.concerts;

import dev.season.Season;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Remembers who placed a chest, barrel or anything else that holds things, so that a truck never drives off with somebody else's chests.
 * There is no event for placing a block, so two are put together: a player clicks with a block in the hand, and right then a chest appears there.
 */
public final class Placers {
	private static final AttachmentType<UUID> PLACER = AttachmentRegistry.createPersistent(Season.id("concerts_placer"), UUIDUtil.STRING_CODEC);
	private record Click(Level level, BlockPos at, BlockPos beside, UUID player) {}
	private static final List<Click> CLICKS = new ArrayList<>();
	private record Placed(BlockEntity chest, UUID player) {}
	private static final List<Placed> NEW = new ArrayList<>();

	private Placers() {}

	static void init() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!level.isClientSide() && player.getItemInHand(hand).getItem() instanceof BlockItem) CLICKS.add(new Click(level, hit.getBlockPos().immutable(), hit.getBlockPos().relative(hit.getDirection()), player.getUUID()));
			return InteractionResult.PASS;
		});
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((be, level) -> {
			if (be instanceof Container) for (Click c : CLICKS) if (c.level == level && (c.at.equals(be.getBlockPos()) || c.beside.equals(be.getBlockPos()))) NEW.add(new Placed(be, c.player));
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (Placed p : NEW) if (!p.chest.isRemoved() && of(p.chest) == null) set(p.chest, p.player);
			NEW.clear();
			CLICKS.clear();
		});
	}

	/** Who placed it, or null if nobody knows. */
	public static UUID of(BlockEntity chest) { return ((AttachmentTarget) chest).getAttached(PLACER); }
	public static void set(BlockEntity chest, UUID player) { ((AttachmentTarget) chest).setAttached(PLACER, player); }
}
