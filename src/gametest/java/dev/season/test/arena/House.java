package dev.season.test.arena;

import dev.season.Season;
import dev.season.api.Furniture;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** A house in the test, with everything people have in theirs, and a way to compare all of it. */
final class House {
	/** No side effects: a block stays where it was put, whatever is around it. */
	private static final int QUIET = 2 | 16 | 512;
	/** Put down by nobody, or running by themselves so that they never look the same twice. */
	private static final Set<String> NOT = Set.of("minecraft:daylight_detector", "minecraft:piston", "minecraft:mob_spawner", "minecraft:trial_spawner", "minecraft:command_block", "minecraft:structure_block", "minecraft:jigsaw", "minecraft:test_block", "minecraft:test_instance_block", "minecraft:end_portal", "minecraft:end_gateway");

	final ServerLevel home;
	final BlockPos corner;

	House(ServerLevel home, BlockPos corner) { this.home = home; this.corner = corner; }

	/** The land stays loaded while nobody is there, so that everything on it can be compared at any time. */
	void stays() { ChunkPos.rangeClosed(new ChunkPos(at(-7, 0, -7)), new ChunkPos(at(15, 0, 15))).forEach(c -> home.setChunkForced(c.x, c.z, true)); }

	BlockPos at(int x, int y, int z) { return corner.offset(x, y, z); }

	// ---- things

	static ItemStack sword(ServerLevel level) {
		ItemStack s = new ItemStack(Items.DIAMOND_SWORD);
		s.set(DataComponents.CUSTOM_NAME, Component.literal("Grandma's sword"));
		s.set(DataComponents.DAMAGE, 123);
		s.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 4);
		return s;
	}
	/** A shulker box with things in it. */
	static ItemStack box(ServerLevel level) {
		ItemStack box = new ItemStack(Items.BLUE_SHULKER_BOX);
		box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.NETHERITE_INGOT, 7), sword(level), new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 2))));
		return box;
	}
	/** Something different in every place that takes something. Returns how many. */
	private static int fill(ServerLevel level, Container c) {
		List<ItemStack> kinds = new ArrayList<>(List.of(new ItemStack(Items.EMERALD), new ItemStack(Items.MUSIC_DISC_CAT), new ItemStack(Items.COAL), new ItemStack(Items.BOOK), new ItemStack(Items.POTION)));
		for (String id : List.of("groovebox:vinyl", "groovebox:vinyl_record")) BuiltInRegistries.ITEM.getOptional(Identifier.parse(id)).ifPresent(i -> kinds.add(new ItemStack(i)));
		int n = 0;
		for (int i = 0; i < c.getContainerSize(); i++) {
			ItemStack first = i == 0 ? sword(level) : i == 1 ? box(level) : null;
			if (first != null && c.canPlaceItem(i, first)) { c.setItem(i, first); n++; continue; }
			for (ItemStack k : kinds) if (c.canPlaceItem(i, k)) { c.setItem(i, k.copyWithCount(Math.min(k.getMaxStackSize(), 1 + i % 60))); n++; break; }
		}
		c.setChanged();
		return n;
	}

	/** One of every kind of block that keeps something, and everything from the mods whose blocks people have in their houses. */
	static List<Block> kinds() {
		Set<Block> all = new LinkedHashSet<>();
		for (BlockEntityType<?> type : BuiltInRegistries.BLOCK_ENTITY_TYPE) {
			if (NOT.contains(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type).toString())) continue;
			for (Block b : BuiltInRegistries.BLOCK) if (type.isValid(b.defaultBlockState())) { all.add(b); break; }
		}
		for (Block b : BuiltInRegistries.BLOCK) {
			Identifier id = BuiltInRegistries.BLOCK.getKey(b);
			boolean ours = id.getNamespace().equals(Season.ID) || id.getNamespace().equals("groovebox"), furniture = Furniture.is(id.getNamespace()) && (id.getPath().startsWith("oak_") || b instanceof EntityBlock && !id.getNamespace().equals("mcwfurnitures"));
			if (ours || furniture) all.add(b);
		}
		return List.copyOf(all);
	}

	/** Puts blocks into free places, layer by layer. Returns where each stands. */
	Map<BlockPos, Block> shelves(List<Block> blocks) {
		Map<BlockPos, Block> all = new LinkedHashMap<>();
		int n = 0;
		for (Block b : blocks) {
			BlockPos p = at(n % 8, 1 + n / 64, n / 8 % 8);
			n++;
			home.setBlock(p, b.defaultBlockState(), QUIET);
			if (home.getBlockEntity(p) instanceof Container c) fill(home, c);
			all.put(p, b);
		}
		return all;
	}

	/** Our own blocks, each put down by somebody as a player does it, with room around it for those that are more than one block. */
	Map<BlockPos, Block> put(List<Block> blocks, ServerPlayer owner) {
		Map<BlockPos, Block> all = new LinkedHashMap<>();
		int n = 0;
		for (Block b : blocks) {
			BlockPos p = at(n % 4 * 2, 1 + n / 16 * 3, n / 4 % 4 * 2);
			n++;
			BlockState s = b.defaultBlockState();
			home.setBlock(p, s, QUIET);
			b.setPlacedBy(home, p, s, owner, new ItemStack(b));
			all.put(p, b);
		}
		return all;
	}

	/** Four walls, a floor and a roof, and in it what people have. */
	void build(ServerPlayer owner) {
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) for (int y = 0; y < 6; y++) {
			boolean wall = x == 0 || x == 7 || z == 0 || z == 7;
			home.setBlock(at(x, y, z), (y == 0 || y == 5 ? Blocks.OAK_PLANKS : !wall ? Blocks.AIR : y == 2 && (x + z) % 3 == 1 ? Blocks.GLASS : Blocks.SPRUCE_PLANKS).defaultBlockState(), QUIET);
		}
		BlockState chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH);
		put(CHEST, chest);
		put(LEFT, chest.setValue(ChestBlock.TYPE, ChestType.RIGHT));
		put(RIGHT, chest.setValue(ChestBlock.TYPE, ChestType.LEFT));
		put(BARREL, Blocks.BARREL.defaultBlockState());
		put(ENDER, Blocks.ENDER_CHEST.defaultBlockState());
		put(BOX, Blocks.BLUE_SHULKER_BOX.defaultBlockState());
		put(FURNACE, Blocks.FURNACE.defaultBlockState());
		put(SIGN, Blocks.OAK_SIGN.defaultBlockState());
		((SignBlockEntity) home.getBlockEntity(at(SIGN))).setText(((SignBlockEntity) home.getBlockEntity(at(SIGN))).getFrontText().setMessage(0, Component.literal("Do not touch")), true);
		put(WOOL, Blocks.WHITE_WOOL.defaultBlockState());
		put(TNT, Blocks.TNT.defaultBlockState());
		BuiltInRegistries.BLOCK.getOptional(Identifier.parse("mcwfurnitures:oak_drawer")).ifPresent(b -> put(DRAWER, b.defaultBlockState()));
	}
	static final BlockPos CHEST = new BlockPos(1, 1, 1), LEFT = new BlockPos(3, 1, 1), RIGHT = new BlockPos(4, 1, 1), BARREL = new BlockPos(6, 1, 1), ENDER = new BlockPos(6, 1, 3), BOX = new BlockPos(6, 1, 5), FURNACE = new BlockPos(1, 1, 3), SIGN = new BlockPos(1, 1, 5),
		WOOL = new BlockPos(6, 1, 6), TNT = new BlockPos(1, 1, 6), DRAWER = new BlockPos(4, 1, 6), MIDDLE = new BlockPos(4, 1, 3);
	BlockPos at(BlockPos p) { return corner.offset(p); }
	private void put(BlockPos p, BlockState s) {
		home.setBlock(at(p), s, QUIET);
		if (home.getBlockEntity(at(p)) instanceof Container c) fill(home, c);
	}

	/** Animals, villagers, pets and things that stand and hang around. */
	List<Entity> creatures(ServerPlayer owner) {
		List<Entity> all = new ArrayList<>();
		BlockPos c = at(0, 1, 0);
		int n = 0;
		for (EntityType<?> type : List.of(EntityType.COW, EntityType.VILLAGER, EntityType.WOLF, EntityType.HORSE, EntityType.DONKEY, EntityType.CAT, EntityType.ALLAY, EntityType.ARMOR_STAND, EntityType.OAK_BOAT, EntityType.OAK_CHEST_BOAT, EntityType.CHEST_MINECART, EntityType.HOPPER_MINECART, EntityType.PIG, EntityType.ZOMBIE_VILLAGER)) {
			Entity e = type.create(home, EntitySpawnReason.TRIGGERED);
			e.setPos(c.getX() + 1.5 + n % 5, c.getY(), c.getZ() + 1.5 + n / 5 * 1.5);
			n++;
			if (e instanceof Mob m) { m.setNoAi(true); m.setPersistenceRequired(); m.setCustomName(Component.literal("Number " + n)); m.setSilent(true); }
			if (e instanceof net.minecraft.world.entity.TamableAnimal pet) { pet.tame(owner); pet.setOrderedToSit(true); }
			if (e instanceof net.minecraft.world.entity.animal.equine.AbstractHorse horse) { horse.setTamed(true); horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE)); }
			if (e instanceof net.minecraft.world.entity.animal.allay.Allay a) a.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COOKIE));
			if (e instanceof ArmorStand s) { s.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA)); s.setItemSlot(EquipmentSlot.MAINHAND, sword(home)); s.setNoGravity(true); }
			if (e instanceof ContainerEntity b) for (int i = 0; i < b.getContainerSize(); i++) b.setItem(i, i == 0 ? sword(home) : new ItemStack(Items.GOLD_INGOT, 1 + i));
			e.setNoGravity(true);
			e.setInvulnerable(true);
			home.addFreshEntity(e);
			all.add(e);
		}
		((Mob) all.get(0)).setLeashedTo(all.get(1), true);
		// On the walls inside: around every test Minecraft puts blocks nobody sees.
		ItemFrame frame = new ItemFrame(home, at(3, 3, 6), Direction.NORTH);
		frame.setItem(sword(home));
		frame.setRotation(3);
		home.addFreshEntity(frame);
		all.add(frame);
		net.minecraft.world.entity.decoration.painting.Painting.create(home, at(5, 3, 1), Direction.SOUTH).ifPresent(p -> { home.addFreshEntity(p); all.add(p); });
		ItemEntity lost = new ItemEntity(home, c.getX() + 4.5, c.getY(), c.getZ() + 6.5, box(home));
		lost.setNeverPickUp();
		lost.setUnlimitedLifetime();
		lost.setDeltaMovement(Vec3.ZERO);
		lost.setNoGravity(true);
		home.addFreshEntity(lost);
		all.add(lost);
		return all;
	}

	// ---- comparing

	/** Every block that is not air, with everything it keeps. */
	Map<BlockPos, String> blocks(ServerLevel level) {
		Map<BlockPos, String> all = new LinkedHashMap<>();
		for (BlockPos p : BlockPos.betweenClosed(at(-1, -4, -1), at(8, 18, 8))) {
			BlockState s = level.getBlockState(p);
			if (s.isAir()) continue;
			BlockEntity be = level.getBlockEntity(p);
			// Grass that dies under a floor does so by itself.
			all.put(p.immutable(), s.toString().replaceFirst("Block\\{minecraft:grass_block}.*", "Block{minecraft:dirt}") + (be == null ? "" : tidy(be.saveWithFullMetadata(level.registryAccess()))));
		}
		return all;
	}
	/** Whom a shop belongs to stays at home; and what counts by itself. */
	private static String tidy(CompoundTag t) {
		if (t.getStringOr("id", "").startsWith(Season.ID)) for (String key : List.of("owner", "gate", "price", "earned", "guests")) t.remove(key);
		t.remove("listener");
		return sorted(t).replaceAll("\\bnow:\\d+L", "now");
	}
	static String sorted(CompoundTag t) { Map<String, Object> all = new TreeMap<>(); for (String k : t.keySet()) all.put(k, t.get(k)); return all.toString(); }

	/** Moves or counts by itself, or has to be different in a copy. */
	private static final Set<String> PASSING = Set.of("UUID", "Motion", "OnGround", "fall_distance", "Brain", "leash", "Age", "EggLayTime", "Air", "Fire", "HurtTime", "PortalCooldown", "LastRestock", "RestocksToday", "LastGossipDecay", "Gossips", "attributes", "TransferCooldown");
	/** Everything that lives, stands, hangs and lies around, by its name or kind. Nothing of it has the same UUID in both worlds. */
	Map<String, String> around(ServerLevel level) {
		Map<String, String> all = new TreeMap<>();
		for (Entity e : level.getEntities((Entity) null, new AABB(corner).expandTowards(8, 14, 8).inflate(2), e -> !(e instanceof Player) && !(e instanceof LeashFenceKnotEntity) && !e.isRemoved())) {
			TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
			if (!e.save(out)) continue;
			CompoundTag t = out.buildResult();
			forget(t);
			// Whoever stands next to a cart pushes it a little, and things lying around are pushed out of blocks.
			if (e instanceof VehicleEntity || e instanceof ItemEntity) { t.remove("Pos"); t.remove("Rotation"); }
			String name = e.getName().getString() + " " + e.getType().getDescriptionId();
			while (all.containsKey(name)) name += "'";
			all.put(name, sorted(t));
		}
		return all;
	}
	private static void forget(CompoundTag t) {
		PASSING.forEach(t::remove);
		for (var rider : t.getListOrEmpty("Passengers")) if (rider instanceof CompoundTag r) forget(r);
	}
	static <K> List<String> changes(Map<K, String> was, Map<K, String> is) {
		Set<K> keys = new LinkedHashSet<>(was.keySet());
		keys.addAll(is.keySet());
		return keys.stream().filter(k -> !java.util.Objects.equals(was.get(k), is.get(k))).map(k -> k + " was " + was.get(k) + " and is " + is.get(k)).toList();
	}

	/** Every player's own things in one line each, for messages. */
	static Set<String> ids(List<Entity> all) { Set<String> out = new TreeSet<>(); for (Entity e : all) out.add(e.getUUID().toString()); return out; }
	static UUID uuid(Entity e) { return e.getUUID(); }

	// ---- what people do

	/** Right-click. Returns what the game says. */
	static net.minecraft.world.InteractionResult clicks(ServerPlayer p, BlockPos on) { return clicks(p, on, 0); }
	/** @param beside how far away they stand, so that they are not in the way of what they put down */
	static net.minecraft.world.InteractionResult clicks(ServerPlayer p, BlockPos on, double beside) {
		p.connection.teleport(on.getX() + 0.5 + beside, on.getY() + 1.2, on.getZ() + 0.5, 0, 0);
		return p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(on).add(0, 0.5, 0), Direction.UP, on, false));
	}
	static void holds(ServerPlayer p, ItemStack stack) { p.setItemInHand(InteractionHand.MAIN_HAND, stack); }
	/** Other parts of Season are only known by name here, because parts never know each other. */
	static Object call(String type, Object on, String method, Object... with) {
		try {
			for (java.lang.reflect.Method m : Class.forName("dev.season." + type).getMethods()) if (m.getName().equals(method) && m.getParameterCount() == with.length && java.util.stream.IntStream.range(0, with.length).allMatch(i -> m.getParameterTypes()[i].isPrimitive() || m.getParameterTypes()[i].isInstance(with[i]))) return m.invoke(on, with);
			throw new IllegalStateException(type + " has no " + method + " for " + with.length);
		} catch (ReflectiveOperationException e) { throw new IllegalStateException(type + "." + method, e); }
	}
	/** Somebody takes the licence to sell food. */
	static void licence(ServerPlayer p) {
		try {
			Object take = Class.forName("dev.season.market.MarketNet$Act").getField("TAKE").get(null), food = Class.forName("dev.season.market.Group").getField("FOOD").get(null);
			Object paper = Class.forName("dev.season.market.MarketNet$Paper").getConstructors()[0].newInstance(take, food, 0L, java.util.Optional.empty());
			Object why = call("market.LicenceDesk", null, "act", p, paper);
			if (why != null) throw new IllegalStateException("No licence: " + why);
		} catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
	}
	static int count(Container c, Item item) { int n = 0; for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) n += c.getItem(i).getCount(); return n; }
	static UnaryOperator<String> same() { return s -> s; }
}
