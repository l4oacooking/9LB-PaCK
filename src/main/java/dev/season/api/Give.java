package dev.season.api;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Hands things to players. Nothing gets lost when they are offline, in a tournament, dead or have full pockets: it waits for them and comes as soon as there is room.
 * Nothing is ever thrown on the ground, where somebody else could take it.
 */
public final class Give {
	private static final Store<Map<UUID, List<ItemStack>>> WAITING = new Store<>("waiting_items", Codec.unboundedMap(UUIDUtil.STRING_CODEC, ItemStack.CODEC.listOf()), Map::of);
	/** When somebody was told last that their pockets are full, in ticks. */
	private static final Map<UUID, Integer> TOLD = new HashMap<>();
	private static final int TELL = 1200;

	private Give() {}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 != 0 || WAITING.get(server).isEmpty()) return;
			for (ServerPlayer p : server.getPlayerList().getPlayers()) {
				List<ItemStack> mine = WAITING.get(server).get(p.getUUID());
				if (mine == null || !ready(p)) continue;
				List<ItemStack> rest = new ArrayList<>();
				boolean some = false;
				for (ItemStack s : mine) {
					ItemStack left = now(p, s);
					some |= left.getCount() != s.getCount();
					if (!left.isEmpty()) rest.add(left);
				}
				if (some) put(server, p.getUUID(), rest);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> TOLD.clear());
	}

	private static boolean ready(ServerPlayer p) { return p.isAlive() && !p.isSpectator() && !Away.is(p); }

	/** As much as fits goes into the pockets. Returns the rest. */
	private static ItemStack now(ServerPlayer p, ItemStack stack) {
		ItemStack left = stack.copy();
		p.getInventory().add(left);
		return left;
	}

	/** Into the inventory. What does not fit waits until there is room, and so does everything while they are in a tournament or dead. */
	public static void to(ServerPlayer player, ItemStack stack) {
		if (stack.isEmpty()) return;
		MinecraftServer server = player.level().getServer();
		ItemStack left = ready(player) ? now(player, stack) : stack;
		if (left.isEmpty()) return;
		later(server, player.getUUID(), left);
		if (!ready(player)) return;
		Integer told = TOLD.get(player.getUUID());
		if (told != null && server.getTickCount() - told < TELL) return;
		TOLD.put(player.getUUID(), server.getTickCount());
		Notify.send(player, "", "Your pockets are full", "The rest comes when there is room");
	}

	/** Also for somebody who is offline: they get it when they are back. */
	public static void to(MinecraftServer server, UUID player, ItemStack stack) {
		ServerPlayer p = Players.online(server, player);
		if (p != null) to(p, stack); else later(server, player, stack);
	}

	/** How many things still wait for somebody. */
	public static int waiting(MinecraftServer server, UUID player) { return WAITING.get(server).getOrDefault(player, List.of()).stream().mapToInt(ItemStack::getCount).sum(); }

	private static void later(MinecraftServer server, UUID player, ItemStack stack) {
		if (stack.isEmpty()) return;
		List<ItemStack> mine = new ArrayList<>(WAITING.get(server).getOrDefault(player, List.of()));
		// A saved stack may not be larger than what fits into one slot.
		for (ItemStack rest = stack.copy(); !rest.isEmpty(); ) mine.add(rest.split(rest.getMaxStackSize()));
		put(server, player, mine);
	}

	private static void put(MinecraftServer server, UUID player, List<ItemStack> mine) {
		Map<UUID, List<ItemStack>> all = new HashMap<>(WAITING.get(server));
		if (mine.isEmpty()) all.remove(player); else all.put(player, List.copyOf(mine));
		WAITING.set(server, all);
	}
}
