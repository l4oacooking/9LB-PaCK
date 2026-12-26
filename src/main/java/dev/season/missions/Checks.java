package dev.season.missions;

import dev.season.api.Homes;
import dev.season.missions.Rules.Now;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.Container;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** How the game sees that a mission is being done. Runs four times per second, and only for those who have one. */
final class Checks {
	private static final Identifier CAMERA = Identifier.fromNamespaceAndPath("groovebox", "polaroid_camera"), PHOTO = Identifier.fromNamespaceAndPath("groovebox", "photo");
	/** Half of what somebody sees on their screen, in degrees. */
	private static final double VIEW = 55;
	private static final long AWAY_FROM_KEYBOARD = 180_000;

	private Checks() {}

	// ---- can it be given at all ----

	static boolean possible(MinecraftServer server, Kind kind, ServerPlayer me, ServerPlayer friend, int others) {
		if (others < kind.others) return false;
		if (kind == Kind.PHOTO) return FabricLoader.getInstance().isModLoaded("groovebox");
		if (!kind.home) return true;
		GlobalPos home = Homes.of(server, friend.getUUID()).orElse(null);
		if (home == null || server.getLevel(home.dimension()) == null) return false;
		// Friends who live together would have it far too easy.
		GlobalPos mine = Homes.of(server, me.getUUID()).orElse(null);
		if (mine != null && mine.dimension() == home.dimension() && mine.pos().distSqr(home.pos()) < 32 * 32) return false;
		ServerLevel level = server.getLevel(home.dimension());
		return switch (kind) {
			// In the Nether a bed explodes and it is never night.
			case BED, BELL, CREEP -> level.dimension() == Level.OVERWORLD;
			// In a desert it would be a puddle before the ten seconds are over.
			case GOLEM -> !level.environmentAttributes().getValue(EnvironmentAttributes.SNOW_GOLEM_MELTS, Vec3.atCenterOf(home.pos()));
			case FLOWER -> flowerPot(level, home.pos());
			default -> true;
		};
	}

	/** Whether there is a pot with something in it near this home. Looks only at what is loaded, and only into the parts of the land that have pots at all. */
	static boolean flowerPot(ServerLevel level, BlockPos home) {
		int r = Homes.RADIUS;
		for (int cx = SectionPos.blockToSectionCoord(home.getX() - r); cx <= SectionPos.blockToSectionCoord(home.getX() + r); cx++) for (int cz = SectionPos.blockToSectionCoord(home.getZ() - r); cz <= SectionPos.blockToSectionCoord(home.getZ() + r); cz++) {
			LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
			if (chunk == null) continue;
			for (LevelChunkSection s : chunk.getSections()) {
				if (s.hasOnlyAir() || !s.maybeHas(Checks::filledPot)) continue;
				for (int i = 0; i < 4096; i++) {
					int x = i & 15, z = i >> 4 & 15;
					if (filledPot(s.getBlockState(x, i >> 8, z)) && Math.abs(cx * 16 + x - home.getX()) <= r && Math.abs(cz * 16 + z - home.getZ()) <= r) return true;
				}
			}
		}
		return false;
	}

	private static boolean filledPot(BlockState s) { return s.getBlock() instanceof FlowerPotBlock pot && pot.getPotted() != Blocks.AIR; }

	// ---- small helpers ----

	private static boolean near(Entity a, Entity b, double far) { return a.level() == b.level() && a.distanceToSqr(b) <= far * far; }

	/** Whether somebody has another player in front of their eyes, with nothing in between. */
	static boolean sees(ServerPlayer viewer, ServerPlayer other, double degrees) {
		if (viewer.level() != other.level() || other.isInvisibleTo(viewer)) return false;
		Vec3 look = viewer.getViewVector(1), to = other.getEyePosition().subtract(viewer.getEyePosition());
		return Rules.angle(look.x, look.y, look.z, to.x, to.y, to.z) <= degrees && viewer.hasLineOfSight(other);
	}

	/** Somebody who went to make coffee is no challenge. */
	static boolean awake(ServerPlayer p) { return Util.getMillis() - p.getLastActionTime() < AWAY_FROM_KEYBOARD; }

	static boolean at(ServerLevel level, BlockPos pos, UUID friend) { return Homes.ownerAt(level, pos).filter(friend::equals).isPresent(); }

	private static BlockPos home(Run r, ServerPlayer me) {
		return Homes.of(me.level().getServer(), r.friend).filter(h -> h.dimension() == me.level().dimension()).map(GlobalPos::pos).orElse(null);
	}

	private static boolean within(Entity e, BlockPos pos, double far) { return e.distanceToSqr(Vec3.atCenterOf(pos)) <= far * far; }

	/** How many of the others are near somebody, and do this. */
	private static long others(ServerPlayer me, double far, java.util.function.Predicate<ServerPlayer> doing) {
		return me.level().players().stream().filter(p -> p != me && !p.isSpectator() && p.isAlive() && near(me, p, far) && doing.test(p)).count();
	}

	private static boolean compliment(ServerLevel level, BlockPos pos) {
		if (!(level.getBlockEntity(pos) instanceof SignBlockEntity sign)) return false;
		for (var side : List.of(sign.getFrontText(), sign.getBackText())) {
			StringBuilder all = new StringBuilder();
			for (Component line : side.getMessages(false)) all.append(line.getString()).append(' ');
			if (Words.compliment(all.toString())) return true;
		}
		return false;
	}

	private static int cookies(ServerLevel level, BlockPos pos) {
		// Only blocks: a chest on a boat could sail away, and the key does not work on it.
		Container c = level.getBlockEntity(pos) instanceof Container ? HopperBlockEntity.getContainerAt(level, pos) : null;
		return c == null ? -1 : c.countItem(Items.COOKIE);
	}

	/** Whether this is one of the things that can be left at a home, so that the key may be pressed on it. */
	static boolean suspicious(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).is(Missions.DUCK) || level.getBlockEntity(pos) instanceof SignBlockEntity || level.getBlockEntity(pos) instanceof Container;
	}

	// ---- what the player does ----

	/** Remembers a block they are about to use, as it is before. */
	static void touch(Run r, ServerLevel level, BlockPos pos, BlockPos beside) {
		switch (r.kind) {
			case FLOWER -> { if (level.getBlockState(pos).getBlock() instanceof FlowerPotBlock pot) r.touched.putIfAbsent(pos.immutable(), pot.getPotted()); }
			case COMPLIMENT -> { for (BlockPos p : List.of(pos, beside)) r.touched.putIfAbsent(p.immutable(), compliment(level, p)); }
			case COOKIES -> { int n = cookies(level, pos); if (n >= 0) r.touched.putIfAbsent(pos.immutable(), n); }
			case BELL -> { if (level.getBlockEntity(pos) instanceof BellBlockEntity) { r.touched.clear(); r.touched.put(pos.immutable(), true); r.rang = level.getServer().getTickCount(); } }
			default -> {}
		}
	}

	/** Remembers where they wake up. Trying out somebody else's bed must not change that, not even a click on it by day, so it is put back at once. */
	static void keepBed(Run r, ServerPlayer me) {
		ServerPlayer.RespawnConfig now = me.getRespawnConfig();
		if (r.bedKnown && !Objects.equals(now, r.bed)) {
			ServerLevel level = now == null ? null : me.level().getServer().getLevel(now.respawnData().dimension());
			if (level != null && at(level, now.respawnData().pos(), r.friend)) { me.setRespawnPosition(r.bed, false); return; }
		}
		r.bed = now;
		r.bedKnown = true;
	}

	static Now look(Run r, ServerPlayer me, ServerPlayer friend) {
		ServerLevel level = me.level();
		return switch (r.kind) {
			case BED -> {
				if (!me.isSleeping()) { keepBed(r, me); yield Now.BROKEN; }
				BlockPos in = me.getSleepingPos().orElseThrow();
				boolean own = r.bed != null && r.bed.respawnData().dimension() == level.dimension() && r.bed.respawnData().pos().distManhattan(in) <= 1;
				yield r.bedKnown && at(level, in, r.friend) && !own ? Now.YES : Now.WAIT;
			}
			case DUCK -> Now.WAIT;
			case SHADOW -> {
				if (near(me, friend, 12) && sees(friend, me, VIEW)) yield Now.BROKEN;
				Vec3 look = friend.getViewVector(1), to = me.position().subtract(friend.position());
				yield near(me, friend, 4) && awake(friend) && !friend.isSleeping() && Rules.behind(look.x, look.z, to.x, to.z) ? Now.YES : Now.WAIT;
			}
			case CAKE -> given(r, friend, me, Items.CAKE);
			case FLESH -> given(r, me, friend, Items.ROTTEN_FLESH);
			case FLOWER -> {
				for (Map.Entry<BlockPos, Object> e : r.touched.entrySet()) {
					// A pot that was empty was put there or emptied by somebody else: no swap.
					if (e.getValue() == Blocks.AIR || !level.isLoaded(e.getKey()) || !(level.getBlockState(e.getKey()).getBlock() instanceof FlowerPotBlock pot)) continue;
					Block now = pot.getPotted();
					if (now != Blocks.AIR && now != e.getValue() && at(level, e.getKey(), r.friend)) yield Now.YES;
				}
				yield Now.WAIT;
			}
			case BOAT -> me.getVehicle() instanceof AbstractBoat boat && friend.getVehicle() == boat ? Now.YES : Now.WAIT;
			case SNOWBALL, BOUQUET -> r.hit ? Now.YES : Now.WAIT;
			case COMPLIMENT -> {
				for (Map.Entry<BlockPos, Object> e : r.touched.entrySet())
					if (e.getValue() == Boolean.FALSE && level.isLoaded(e.getKey()) && at(level, e.getKey(), r.friend) && compliment(level, e.getKey())) { r.plant(level, e.getKey()); break; }
				yield Now.WAIT;
			}
			case COOKIES -> {
				for (Map.Entry<BlockPos, Object> e : r.touched.entrySet()) {
					if (!level.isLoaded(e.getKey()) || !at(level, e.getKey(), r.friend)) continue;
					int before = (Integer) e.getValue(), now = cookies(level, e.getKey());
					if (now >= before + 8) { r.base = before + 8; r.plant(level, e.getKey()); break; }
				}
				yield Now.WAIT;
			}
			case BELL -> {
				if (level.getServer().getTickCount() - r.rang > 30 || !level.isDarkOutside()) yield Now.WAIT;
				BlockPos bell = r.touched.keySet().iterator().next();
				yield at(level, bell, r.friend) && level.getBlockEntity(bell) instanceof BellBlockEntity b && b.shaking ? Now.YES : Now.WAIT;
			}
			case SNEAK -> others(me, 8, Player::isShiftKeyDown) >= 2 ? Now.YES : Now.BROKEN;
			case PUMPKIN -> me.getItemBySlot(EquipmentSlot.HEAD).is(Items.CARVED_PUMPKIN) && near(me, friend, 8) && awake(friend) && sees(friend, me, VIEW) ? Now.YES : Now.WAIT;
			case PHOTO -> photo(r, me, friend);
			case FOLLOW -> { follow(r, me, friend); yield Now.WAIT; }
			case MELON -> friend.onGround() && friend.level().getBlockState(friend.getOnPos()).is(Blocks.MELON) ? Now.YES : Now.BROKEN;
			case PIG -> me.getVehicle() instanceof Pig && near(me, friend, 12) && awake(friend) && sees(friend, me, VIEW) ? Now.YES : Now.WAIT;
			case STARE -> near(me, friend, 6) && awake(friend) && sees(me, friend, 12) && sees(friend, me, 12) ? Now.YES : Now.BROKEN;
			case HAT -> friend.getItemBySlot(EquipmentSlot.HEAD).is(Items.CARVED_PUMPKIN) ? Now.YES : Now.BROKEN;
			case SWIM -> near(me, friend, 6) && me.isInWater() && friend.isInWater() ? Now.YES : Now.WAIT;
			case CHICKENS -> more(r, me, EntityType.CHICKEN, 8, 40, 3);
			case GOLEM -> more(r, me, EntityType.SNOW_GOLEM, 10, 16, 1);
			case CREEP -> {
				BlockPos home = home(r, me);
				yield home != null && me.isShiftKeyDown() && level.isDarkOutside() && within(me, home, 5) ? Now.YES : Now.WAIT;
			}
			case CAMPFIRE -> level.isDarkOutside() && others(me, 10, p -> true) >= 2 && campfire(me) ? Now.YES : Now.WAIT;
		};
	}

	/** Something one of them has dropped and the other one has picked up. The game keeps in mind who threw it. */
	private static Now given(Run r, ServerPlayer from, ServerPlayer to, Item item) {
		int have = to.getInventory().countItem(item);
		boolean more = r.had >= 0 && have > r.had, taken = r.items.removeIf(Entity::isRemoved);
		r.had = have;
		r.items.addAll(to.level().getEntitiesOfClass(ItemEntity.class, to.getBoundingBox().inflate(6), e -> e.getItem().is(item) && e.getOwner() != null && e.getOwner().getUUID().equals(from.getUUID())));
		return more && taken ? Now.YES : Now.WAIT;
	}

	/** Groovebox puts the finished photo into the pocket a moment after the shot, so the last look through the camera counts. */
	private static Now photo(Run r, ServerPlayer me, ServerPlayer friend) {
		int tick = me.level().getServer().getTickCount(), have = me.getInventory().countItem(BuiltInRegistries.ITEM.getValue(PHOTO));
		boolean fresh = r.had >= 0 && have > r.had;
		r.had = have;
		if (me.isUsingItem() && BuiltInRegistries.ITEM.getKey(me.getUseItem().getItem()).equals(CAMERA) && near(me, friend, 32) && sees(me, friend, 20)) r.framed = sees(friend, me, VIEW) ? -1000 : tick;
		return fresh && tick - r.framed < 200 ? Now.YES : Now.WAIT;
	}

	/** Counts the blocks they walk side by side. Both have to walk, and being brought somewhere is not walking. */
	private static void follow(Run r, ServerPlayer me, ServerPlayer friend) {
		double a = step(r, me), b = step(r, friend);
		if (!near(me, friend, 10) || me.isPassenger() || friend.isPassenger() || a > 4 || b > 4) return;
		r.walked += Math.min(a, b * 1.5);
		if (r.walked < 1) return;
		r.progress = Math.min(r.need(), r.progress + (int) r.walked);
		r.walked %= 1;
		r.moved = me.level().getServer().getTickCount();
	}

	private static double step(Run r, ServerPlayer p) {
		Vec3 old = r.was.put(p.getUUID(), p.position());
		return old == null ? 0 : Math.hypot(p.getX() - old.x, p.getZ() - old.z);
	}

	/** More animals at the friend's door than there were before. */
	private static Now more(Run r, ServerPlayer me, EntityType<?> what, double around, double close, int wanted) {
		BlockPos home = home(r, me);
		if (home == null || !within(me, home, close) || !me.level().isLoaded(home)) return Now.WAIT;
		int n = me.level().getEntities(what, new AABB(home).inflate(around), e -> e.isAlive() && within(e, home, around + 1)).size();
		r.base = r.base < 0 ? n : Math.min(r.base, n);
		return n >= r.base + wanted ? Now.YES : Now.BROKEN;
	}

	/** A burning campfire with the player and two others around it. */
	private static boolean campfire(ServerPlayer me) {
		BlockPos at = me.blockPosition();
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-5, -3, -5), at.offset(5, 2, 5))) {
			if (!me.level().isLoaded(p) || !CampfireBlock.isLitCampfire(me.level().getBlockState(p)) || !within(me, p, 5)) continue;
			BlockPos fire = p.immutable();
			if (others(me, 10, o -> within(o, fire, 5)) >= 2) return true;
		}
		return false;
	}

	/** Whether what was left at the friend's home is still there. */
	static boolean stands(Run r, ServerLevel level, BlockPos pos) {
		return switch (r.kind) {
			case DUCK -> level.getBlockState(pos).is(Missions.DUCK);
			case COMPLIMENT -> compliment(level, pos);
			case COOKIES -> cookies(level, pos) >= r.base;
			default -> true;
		};
	}
}
