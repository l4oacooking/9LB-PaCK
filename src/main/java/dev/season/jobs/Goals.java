package dev.season.jobs;

import dev.season.api.Prices;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.StatType;
import net.minecraft.stats.Stats;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;

/** What the words in {@link Kind#what()} mean in the game. */
public final class Goals {
	private static final int DEEP = -30, NEAR = 64;
	/** What the game itself does not count exactly enough: animals bred by kind, crops that were ripe, ores that cannot be put back. By player, since they joined. */
	private static final Map<UUID, Map<Object, Long>> COUNTED = new HashMap<>();
	/** The game's own number of bred animals when it was last looked at. */
	private static final Map<UUID, Integer> SEEN = new HashMap<>();

	private Goals() {}

	// ---- goods ----

	public static Item icon(Kind kind) { return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(kind.icon())); }

	/** Only plain things count: nobody hands in what has a name, an enchantment or a story by accident. */
	public static boolean plain(ItemStack stack) { return !stack.isEmpty() && stack.getComponentsPatch().isEmpty(); }

	public static boolean fits(Kind kind, ItemStack stack) {
		if (!kind.bring() || !plain(stack)) return false;
		if (kind.what().startsWith("#")) return stack.is(TagKey.create(Registries.ITEM, Identifier.parse(kind.what().substring(1))));
		Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
		if (!id.getNamespace().equals("minecraft")) return false;
		for (String s : kind.what().split(",")) if (s.equals(id.getPath())) return true;
		return false;
	}

	/** How many such things are in the pockets, without armour and offhand. */
	public static int carries(Inventory inventory, java.util.function.Predicate<ItemStack> which) {
		int n = 0;
		for (ItemStack s : inventory.getNonEquipmentItems()) if (which.test(s)) n += s.getCount();
		return n;
	}

	/** How many more of this fit into the pockets. */
	static int room(Inventory inventory, Item item) {
		int n = 0, most = item.getDefaultMaxStackSize();
		for (ItemStack s : inventory.getNonEquipmentItems()) n += s.isEmpty() ? most : plain(s) && s.is(item) ? Math.max(0, most - s.getCount()) : 0;
		return n;
	}

	/** Takes exactly this many out of the pockets, or nothing at all and says false. */
	static boolean take(ServerPlayer player, java.util.function.Predicate<ItemStack> which, int amount) {
		if (amount <= 0 || carries(player.getInventory(), which) < amount) return false;
		for (ItemStack s : player.getInventory().getNonEquipmentItems()) {
			if (amount == 0) break;
			if (!which.test(s)) continue;
			int n = Math.min(amount, s.getCount());
			s.shrink(n);
			amount -= n;
		}
		player.getInventory().setChanged();
		player.containerMenu.broadcastChanges();
		return true;
	}

	/** The bank's usual price of the dearest thing that will do, so that no job is ever a bad deal. */
	public static double bankPrice(Kind kind) { return kind.bring() ? named(BuiltInRegistries.ITEM, kind.what()).stream().mapToDouble(Prices::base).max().orElse(0) : 0; }

	// ---- things to do ----

	/**
	 * How much more the player has done since the last look, in the units of {@link Board.Job#progress}.
	 *
	 * @param last the numbers of the last look; a kind that is not in there starts counting now
	 */
	static long more(ServerPlayer p, Kind kind, Map<String, Long> last) {
		String[] parts = kind.what().split("/", 2);
		if (parts[0].equals("place")) return switch (parts[1]) {
			case "nether" -> p.level().dimension() == Level.NETHER;
			case "deep" -> p.level().dimension() == Level.OVERWORLD && p.getY() < DEEP;
			default -> false;
		} ? 1 : 0;
		long now = switch (parts[0]) {
			case "killed" -> sum(p, Stats.ENTITY_KILLED, parts[1]);
			case "mined" -> sum(p, Stats.BLOCK_MINED, parts[1]);
			case "used" -> sum(p, Stats.ITEM_USED, parts[1]);
			case "custom" -> sum(p, Stats.CUSTOM, parts[1]);
			case "bred" -> counted(p, BuiltInRegistries.ENTITY_TYPE, parts[1]);
			case "ore", "ripe" -> counted(p, BuiltInRegistries.BLOCK, parts[1]);
			default -> 0;
		};
		Long before = last.put(kind.id(), now);
		return before == null ? 0 : Math.max(0, now - before);
	}

	private static <T> long sum(ServerPlayer p, StatType<T> type, String names) {
		long n = 0;
		for (T t : named(type.getRegistry(), names)) n += p.getStats().getValue(type, t);
		return n;
	}

	private static long counted(ServerPlayer p, Registry<?> registry, String names) {
		Map<Object, Long> mine = COUNTED.getOrDefault(p.getUUID(), Map.of());
		return named(registry, names).stream().mapToLong(t -> mine.getOrDefault(t, 0L)).sum();
	}

	private static void count(ServerPlayer p, Object what) { COUNTED.computeIfAbsent(p.getUUID(), u -> new HashMap<>()).merge(what, 1L, Long::sum); }

	/** Everything a list of ids and #tags names. */
	public static <T> List<T> named(Registry<T> registry, String names) {
		List<T> all = new ArrayList<>();
		for (String s : names.split(",")) {
			if (s.startsWith("#")) for (Holder<T> h : registry.getTagOrEmpty(tag(registry, s.substring(1)))) all.add(h.value());
			else registry.getOptional(Identifier.withDefaultNamespace(s)).ifPresent(all::add);
		}
		return all;
	}

	private static <T> TagKey<T> tag(Registry<T> registry, String name) {
		@SuppressWarnings("unchecked") ResourceKey<? extends Registry<T>> key = (ResourceKey<? extends Registry<T>>) registry.key();
		return TagKey.create(key, Identifier.parse(name));
	}

	/** Must run once in a while, so that animals which lay eggs instead do not confuse the count. */
	static void look(ServerPlayer p) { SEEN.put(p.getUUID(), bred(p)); }
	static void clear() { SEEN.clear(); COUNTED.clear(); }
	static void forget(UUID player) { SEEN.remove(player); COUNTED.remove(player); }
	private static int bred(ServerPlayer p) { return p.getStats().getValue(Stats.CUSTOM, Stats.ANIMALS_BRED); }

	/**
	 * A newborn animal comes into the world. The game has just counted one more bred animal for the player who fed the parents, which tells whose it is.
	 */
	static void born(Entity entity, net.minecraft.server.level.ServerLevel level) {
		if (!(entity instanceof AgeableMob child) || child.getAge() != AgeableMob.BABY_START_AGE) return;
		for (ServerPlayer p : level.players()) {
			Integer before = SEEN.get(p.getUUID());
			if (before == null || bred(p) <= before || p.distanceToSqr(entity) > NEAR * NEAR) continue;
			SEEN.put(p.getUUID(), bred(p));
			count(p, entity.getType());
			return;
		}
	}

	/** A block was broken by hand. Seedlings do not count, nor what silk touch lets one put back and mine again and again. */
	static void broke(ServerPlayer p, BlockState state) {
		if (p.preventsBlockDrops()) return;
		if (state.getBlock() instanceof CropBlock crop ? crop.isMaxAge(state) : !silk(p)) count(p, state.getBlock());
	}

	private static boolean silk(ServerPlayer p) { return EnchantmentHelper.getItemEnchantmentLevel(p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), p.getMainHandItem()) > 0; }
}
