package dev.season.missions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Apps;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Homes;
import dev.season.api.Net;
import dev.season.api.News;
import dev.season.api.Notify;
import dev.season.api.Players;
import dev.season.api.Store;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;

/** Homes and the town: what the home sign and the town stone do. */
public final class Places {
	static final String APP = "home";

	/** Where the town stone stands. @param since when it was put into use */
	record Town(GlobalPos at, String name, long since) {
		static final Codec<Town> CODEC = RecordCodecBuilder.create(i -> i.group(GlobalPos.CODEC.fieldOf("at").forGetter(Town::at), Codec.STRING.optionalFieldOf("name", "").forGetter(Town::name),
			Codec.LONG.optionalFieldOf("since", 0L).forGetter(Town::since)).apply(i, Town::new));
	}

	/** One or none. */
	private static final Store<List<Town>> TOWN = new Store<>("missions_town", Town.CODEC.listOf(), List::of);
	private static final Store<Map<UUID, String>> HOUSES = new Store<>("missions_houses", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.STRING), Map::of);

	/** Who lets others put up their home signs on their land. */
	private static final Store<List<UUID>> OPEN = new Store<>("missions_open_homes", UUIDUtil.STRING_CODEC.listOf(), List::of);
	/** Plates whose chunk was loaded in this tick. */
	private static final List<PlateBlockEntity> LOADED = new ArrayList<>();

	private Places() {}

	static void forget() { LOADED.clear(); }
	/**
	 * What is written on a plate may be old if its chunk was away for a while. It is looked at one tick later: a change right now, while the chunk is still being loaded,
	 * would wait for that same chunk, and the whole server would stand still.
	 */
	/** Not in a copy of the world: there a sign only shows what it showed. */
	static void loaded(PlateBlockEntity plate) { if (plate.getLevel() == null || !plate.getLevel().dimension().identifier().getNamespace().equals(dev.season.Season.ID)) LOADED.add(plate); }
	static void tick(MinecraftServer server) {
		if (LOADED.isEmpty()) return;
		List<PlateBlockEntity> all = List.copyOf(LOADED);
		LOADED.clear();
		for (PlateBlockEntity b : all) if (!b.isRemoved() && b.getLevel() != null && b.getLevel().isLoaded(b.getBlockPos())) b.refresh();
	}

	static Town town(MinecraftServer server) { return TOWN.get(server).isEmpty() ? null : TOWN.get(server).getFirst(); }
	static String house(MinecraftServer server, UUID owner) { return HOUSES.get(server).getOrDefault(owner, ""); }
	static boolean open(MinecraftServer server, UUID owner) { return OPEN.get(server).contains(owner); }

	/** Whether somebody may put a plate here. Land that belongs to somebody stays theirs: nobody can take a part of it by putting up a sign, unless the owner says so. */
	static boolean mayPutUp(ServerPlayer p, BlockPos pos, boolean sign) {
		MinecraftServer server = p.level().getServer();
		UUID owner = sign ? Homes.ownerAt(p.level(), pos).filter(o -> !o.equals(p.getUUID()) && !open(server, o)).orElse(null) : null;
		// In a tournament everything is a copy, and nobody lives there.
		if (!Away.is(p) && owner == null) return true;
		Agency.hint(p, false, owner == null ? "Not during a tournament." : "This is " + Players.name(server, owner) + "'s land. The menu of their sign can allow you to live here.");
		// Their game has already taken it out of the hand.
		p.containerMenu.sendAllDataToRemote();
		return false;
	}

	private static PlateBlockEntity plate(MinecraftServer server, GlobalPos at) {
		ServerLevel level = at == null ? null : server.getLevel(at.dimension());
		return level != null && level.isLoaded(at.pos()) && level.getBlockEntity(at.pos()) instanceof PlateBlockEntity b ? b : null;
	}

	/** A home sign was put up: here they live now. */
	static void settle(ServerPlayer p, PlateBlockEntity sign) {
		MinecraftServer server = p.level().getServer();
		GlobalPos old = Homes.of(server, p.getUUID()).orElse(null);
		Homes.set(server, p.getUUID(), sign.here());
		sign.owner(p.getUUID());
		PlateBlockEntity before = plate(server, old);
		if (before != null && before != sign) before.refresh();
		Agency.hint(p, true, old == null ? "Welcome home. The " + Homes.RADIUS + " blocks around are yours." : "You have moved. Your old sign no longer counts.");
		tell(server);
	}

	/** A plate is gone. A home sign takes the home with it; people still wake up where the town stone was. */
	static void removed(MinecraftServer server, PlateBlockEntity plate) {
		// Asks the list, not the plate: a copy of the sign in a tournament says it counts, too.
		if (!counts(server, plate)) return;
		UUID owner = plate.owner();
		if (owner != null) {
			Homes.set(server, owner, null);
			Notify.send(server, owner, APP, "Your home sign is gone", "Until you put up a new one, you have no territory.");
		} else TOWN.set(server, List.of());
		tell(server);
	}

	/** Whether a plate still counts: the newest sign of its owner, or the stone that was used last. */
	static boolean counts(MinecraftServer server, PlateBlockEntity plate) {
		if (plate.owner() != null) return Homes.of(server, plate.owner()).filter(plate.here()::equals).isPresent();
		return town(server) != null && town(server).at.equals(plate.here());
	}

	/** Somebody has typed a name into the menu of a plate. */
	public static void name(ServerPlayer p, BlockPos pos, String typed) {
		if (Away.is(p) || p.isSpectator() || !Net.near(p, pos) || !(p.level().getBlockEntity(pos) instanceof PlateBlockEntity plate)) return;
		MinecraftServer server = p.level().getServer();
		String name = Words.clean(typed, MissionsNet.NAME);
		if (plate.getBlockState().is(Missions.HOME_SIGN)) {
			if (!p.getUUID().equals(plate.owner()) || !plate.current()) { Agency.hint(p, false, "This is not your home."); return; }
			Map<UUID, String> all = new HashMap<>(HOUSES.get(server));
			if (name.isEmpty()) all.remove(p.getUUID()); else all.put(p.getUUID(), name);
			HOUSES.set(server, all);
			plate.refresh();
		} else found(p, plate, name);
		tell(server);
	}

	/** The owner of a home allows others to put up their signs on this land, or not any more. */
	public static void open(ServerPlayer p, BlockPos pos, boolean open) {
		if (Away.is(p) || p.isSpectator() || !Net.near(p, pos) || !(p.level().getBlockEntity(pos) instanceof PlateBlockEntity plate) || !p.getUUID().equals(plate.owner()) || !plate.current()) return;
		MinecraftServer server = p.level().getServer();
		List<UUID> all = new ArrayList<>(OPEN.get(server));
		all.remove(p.getUUID());
		if (open) all.add(p.getUUID());
		OPEN.set(server, List.copyOf(all));
		plate.refresh();
	}

	/** Whoever has no bed wakes up right at the town stone. The game alone picks any place within 10 blocks that has nothing above it, and in a town that is mostly a roof. */
	public static void wakeUp(ServerPlayer p) {
		Town t = town(p.level().getServer());
		if (t == null || Away.is(p) || p.getRespawnConfig() != null || t.at.dimension() != p.level().dimension()) return;
		ServerLevel level = p.level();
		BlockState stone = level.getBlockState(t.at.pos());
		if (!stone.is(Missions.TOWN_STONE)) return;
		Direction front = stone.getValue(TownStoneBlock.FACING);
		for (BlockPos at : BlockPos.withinManhattan(t.at.pos().relative(front), 5, 2, 5)) {
			Vec3 free = DismountHelper.findSafeDismountLocation(EntityType.PLAYER, level, at, true);
			if (free == null) continue;
			p.teleportTo(level, free.x, free.y, free.z, Set.of(), front.toYRot(), 0, true);
			return;
		}
	}

	/** Makes a town stone the place where everybody without a bed wakes up, the way /setworldspawn does. */
	private static void found(ServerPlayer p, PlateBlockEntity stone, String name) {
		MinecraftServer server = p.level().getServer();
		ServerLevel level = p.level();
		if (level.dimension() != Level.OVERWORLD) { Agency.hint(p, false, "People can only wake up in the Overworld."); return; }
		Town old = town(server);
		boolean moved = old == null || !old.at.equals(stone.here());
		if (moved && old != null && Clock.now(server) - old.since < Clock.MINUTE) { Agency.hint(p, false, "The town was moved just now. Wait a minute."); return; }
		Direction front = stone.getBlockState().getValue(TownStoneBlock.FACING);
		if (moved) level.setRespawnData(LevelData.RespawnData.of(level.dimension(), stone.getBlockPos().relative(front), front.toYRot(), 0));
		TOWN.set(server, List.of(new Town(stone.here(), name, moved ? Clock.now(server) : old.since)));
		stone.refresh();
		if (!moved) return;
		PlateBlockEntity before = old == null ? null : plate(server, old.at);
		if (before != null) before.refresh();
		String who = p.getGameProfile().name(), what = name.isEmpty() ? "The town" : name;
		for (ServerPlayer o : List.copyOf(server.getPlayerList().getPlayers())) Notify.send(o, APP, what + " is the centre now", who + " has set the town stone. Whoever has no bed wakes up there.");
		News.publish(server, name.isEmpty() ? "A town is founded" : name + " is founded", who + " has set the town stone. Everybody without a bed wakes up there from now on.", new ItemStack(Missions.TOWN_STONE));
	}

	/** The map for everybody who looks at it. */
	static void tell(MinecraftServer server) { for (ServerPlayer p : Apps.viewers(server, APP)) show(p); }

	static void show(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		List<MissionsNet.Place> places = Players.all(server).entrySet().stream().map(e -> new MissionsNet.Place(e.getKey(), e.getValue(), house(server, e.getKey()), Players.online(server, e.getKey()) != null, Homes.of(server, e.getKey())))
			.sorted(Comparator.comparing((MissionsNet.Place h) -> h.at().isEmpty()).thenComparing(h -> h.name().toLowerCase(java.util.Locale.ROOT))).toList();
		Town t = town(server);
		Net.send(p, new MissionsNet.Map(places, t == null ? java.util.Optional.empty() : java.util.Optional.of(t.at), t == null ? "" : t.name));
	}
}
