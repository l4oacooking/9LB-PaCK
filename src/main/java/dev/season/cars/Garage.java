package dev.season.cars;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.Season;
import dev.season.api.Apps;
import dev.season.api.Away;
import dev.season.api.Money;
import dev.season.api.Players;
import dev.season.api.Store;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Every car anybody owns. This is what is saved; the {@link Car} one sees is made from it, so a car can neither get lost nor be there twice. */
public final class Garage {
	/** @param things what lies in the bed or the boot, by slot */
	public record Owned(UUID id, UUID owner, String model, ResourceKey<Level> world, double x, double y, double z, float yaw, Map<Integer, ItemStack> things) {
		static final Codec<Owned> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(Owned::id), UUIDUtil.STRING_CODEC.fieldOf("owner").forGetter(Owned::owner), Codec.STRING.fieldOf("model").forGetter(Owned::model),
			Level.RESOURCE_KEY_CODEC.fieldOf("world").forGetter(Owned::world), Codec.DOUBLE.fieldOf("x").forGetter(Owned::x), Codec.DOUBLE.fieldOf("y").forGetter(Owned::y), Codec.DOUBLE.fieldOf("z").forGetter(Owned::z), Codec.FLOAT.fieldOf("yaw").forGetter(Owned::yaw),
			Codec.unboundedMap(Codec.STRING.xmap(Integer::parseInt, String::valueOf), ItemStack.CODEC).optionalFieldOf("things", Map.of()).forGetter(Owned::things)).apply(i, Owned::new));
		public Model kind() { return Model.of(model); }
		Owned at(Level w, Vec3 p, float turned) { return new Owned(id, owner, model, w.dimension(), p.x, p.y, p.z, turned, things); }
		Owned with(Map<Integer, ItemStack> now) { return new Owned(id, owner, model, world, x, y, z, yaw, now); }
	}

	private static final Store<Map<UUID, Owned>> CARS = new Store<>("cars", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Owned.CODEC), Map::of);
	/** Who may drive somebody's cars. */
	private static final Store<Map<UUID, List<UUID>>> KEYS = new Store<>("car_keys", Codec.unboundedMap(UUIDUtil.STRING_CODEC, UUIDUtil.STRING_CODEC.listOf()), Map::of);
	private static final Map<UUID, Car> BODIES = new HashMap<>();
	/** Open boots, so that two people look into the same one. */
	private static final Map<UUID, SimpleContainer> OPEN = new HashMap<>();
	private static final double NEAR = 14;

	private Garage() {}

	static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> { if (server.getTickCount() % 10 == 0) bodies(server); });
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> BODIES.values().forEach(c -> { if (!c.isRemoved()) remember(server, c); }));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> { BODIES.clear(); OPEN.clear(); });
	}

	public static Owned get(MinecraftServer server, UUID id) { return id == null ? null : CARS.get(server).get(id); }
	public static List<Owned> of(MinecraftServer server, UUID owner) { return CARS.get(server).values().stream().filter(o -> o.owner.equals(owner)).sorted(java.util.Comparator.comparing(Owned::model).thenComparing(Owned::id)).toList(); }
	public static List<UUID> friends(MinecraftServer server, UUID owner) { return KEYS.get(server).getOrDefault(owner, List.of()); }
	public static Car body(UUID id) { Car c = BODIES.get(id); return c == null || c.isRemoved() ? null : c; }

	public static boolean mayDrive(MinecraftServer server, UUID who, Owned car) { return car != null && (car.owner.equals(who) || friends(server, car.owner).contains(who)); }

	private static void put(MinecraftServer server, Owned o) { Map<UUID, Owned> all = new HashMap<>(CARS.get(server)); all.put(o.id, o); CARS.set(server, all); }

	/** Bodies where the world is running and there is none. */
	private static void bodies(MinecraftServer server) {
		for (Owned o : CARS.get(server).values()) {
			if (body(o.id) != null) continue;
			ServerLevel level = server.getLevel(o.world);
			if (level != null && level.isPositionEntityTicking(BlockPos.containing(o.x, o.y, o.z))) make(level, o);
		}
	}

	private static void make(ServerLevel level, Owned o) {
		Car c = new Car(Cars.CAR, level);
		c.owned = o.id;
		c.model(o.kind());
		c.snapTo(o.x, o.y, o.z, o.yaw, 0);
		BODIES.put(o.id, c);
		if (!level.addFreshEntity(c)) BODIES.remove(o.id);
	}

	private static void remember(MinecraftServer server, Car c) {
		Owned o = get(server, c.owned);
		if (o != null && (o.world != c.level().dimension() || o.yaw != c.getYRot() || c.distanceToSqr(o.x, o.y, o.z) > 1e-4)) put(server, o.at(c.level(), c.position(), c.getYRot()));
	}

	/** The server's tick of a body. */
	static void tick(ServerLevel level, Car c) {
		MinecraftServer server = level.getServer();
		if (c.owned == null || BODIES.get(c.owned) != c || get(server, c.owned) == null) { c.discard(); return; }
		if (c.tickCount % 20 == 0) remember(server, c);
		// Without a driver it stands, and falls if the ground was taken away.
		if (!(c.getFirstPassenger() instanceof Player)) { if (c.speed() != 0 || c.shows() != 0) c.look(0, 0, .15f, 0); c.rest(); }
		else c.settle();
		if (c.getY() < level.getMinY() - 20) { c.ejectPassengers(); Owned o = get(server, c.owned); BlockPos s = server.overworld().getRespawnData().pos(); Vec3 spot = spot(server.overworld(), o.kind(), Vec3.atBottomCenterOf(s), 0, 40); if (spot != null) place(server, o, server.overworld(), spot, 0); }
	}

	// ---- buying and bringing ----

	/** A free and fairly even place for a car near here, or null. Only where the world is loaded and open. */
	static Vec3 spot(ServerLevel level, Model m, Vec3 by, float yaw, double far) {
		double turn = Math.toRadians(yaw);
		for (double r = 3.5; r <= far; r += 1.5) for (int i = 0; i < 16; i++) {
			double a = turn + Math.PI * 2 * i / 16, x = by.x - Math.sin(a) * r, z = by.z + Math.cos(a) * r;
			if (!level.hasChunkAt(BlockPos.containing(x, by.y, z))) continue;
			double y = Footing.ground(level, x, z, by.y + 1.6), fx = -Math.sin(turn), fz = Math.cos(turn), least = y, most = y;
			if (y < by.y - 3) continue;
			for (int f = -1; f <= 1; f += 2) for (int s = -1; s <= 1; s += 2) { double g = Footing.ground(level, x + fx * m.wheelbase / 2 * f + fz * .8 * s, z + fz * m.wheelbase / 2 * f - fx * .8 * s, y + 1.1); least = Math.min(least, g); most = Math.max(most, g); }
			if (most - least > .6 || Footing.blocked(level, m, x, z, turn, most - .9, most - .9) || Footing.deepWater(level, x, most, z) || !level.getFluidState(BlockPos.containing(x, most + .1, z)).isEmpty()) continue;
			net.minecraft.world.phys.AABB room = new net.minecraft.world.phys.AABB(x - 2.6, most, z - 2.6, x + 2.6, most + 1.6, z + 2.6);
			if (!level.getEntitiesOfClass(Car.class, room).isEmpty() || !level.getEntitiesOfClass(Player.class, room.deflate(.8, 0, .8)).isEmpty()) continue;
			return new Vec3(x, most, z);
		}
		return null;
	}

	private static void place(MinecraftServer server, Owned o, ServerLevel level, Vec3 at, float yaw) {
		Car old = body(o.id);
		if (old != null) { old.ejectPassengers(); old.discard(); }
		BODIES.remove(o.id);
		Owned now = o.at(level, at, yaw);
		put(server, now);
		// At once: whoever bought it looks at this place right now.
		make(level, now);
	}

	/** Why not, or an empty text if it was bought and stands there. */
	public static String buy(ServerPlayer p, Model m) {
		MinecraftServer server = p.level().getServer();
		if (Away.is(p) || !p.isAlive() || p.isSpectator()) return "Not now";
		if (!Money.has(server, p.getUUID(), Model.PRICE)) return "You need " + Money.text(Model.PRICE);
		Vec3 at = spot(p.level(), m, p.position(), p.getYRot(), NEAR);
		if (at == null) return "No room for a car here. Go to an open, flat place";
		if (!Money.spend(server, p.getUUID(), Model.PRICE, m.label)) return "You need " + Money.text(Model.PRICE);
		place(server, new Owned(UUID.randomUUID(), p.getUUID(), m.name(), p.level().dimension(), at.x, at.y, at.z, p.getYRot(), Map.of()), p.level(), at, p.getYRot());
		return "";
	}

	/** The tow truck brings a car here. Why not, or an empty text. */
	public static String tow(ServerPlayer p, UUID id) {
		MinecraftServer server = p.level().getServer();
		Owned o = get(server, id);
		if (o == null || !o.owner.equals(p.getUUID())) return "This is not your car";
		if (Away.is(p) || !p.isAlive() || p.isSpectator()) return "Not now";
		Car c = body(id);
		if (c != null && c.isVehicle()) return "Somebody sits in it";
		if (OPEN.containsKey(id)) return "Somebody looks into it";
		if (!Money.has(server, p.getUUID(), Model.TOW)) return "You need " + Money.text(Model.TOW);
		Vec3 at = spot(p.level(), o.kind(), p.position(), p.getYRot(), NEAR);
		if (at == null) return "No room for a car here. Go to an open, flat place";
		if (!Money.spend(server, p.getUUID(), Model.TOW, "Tow truck")) return "You need " + Money.text(Model.TOW);
		place(server, o, p.level(), at, p.getYRot());
		return "";
	}

	/** Gives somebody a key to all own cars, or takes it back. */
	public static void allow(MinecraftServer server, UUID owner, UUID friend, boolean yes) {
		if (owner.equals(friend)) return;
		List<UUID> mine = new ArrayList<>(friends(server, owner));
		mine.remove(friend);
		if (yes && mine.size() < 50) mine.add(friend);
		Map<UUID, List<UUID>> all = new HashMap<>(KEYS.get(server));
		all.put(owner, List.copyOf(mine));
		KEYS.set(server, all);
		if (!yes) for (Car c : BODIES.values()) if (!c.isRemoved() && c.getFirstPassenger() instanceof ServerPlayer p && p.getUUID().equals(friend) && !mayDrive(server, friend, get(server, c.owned))) p.stopRiding();
	}

	// ---- getting in, looking in ----

	static void use(Car c, ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		Owned o = get(server, c.owned);
		if (o == null || Away.is(p) || p.isSpectator() || p.isPassenger()) return;
		boolean may = mayDrive(server, p.getUUID(), o);
		if (p.isSecondaryUseActive()) { if (may) open(server, c, o, p); else say(p, "Locked. It belongs to " + Players.name(server, o.owner)); return; }
		// Without a key one can only sit beside somebody who has one.
		if (!may && !(c.getFirstPassenger() instanceof ServerPlayer d && mayDrive(server, d.getUUID(), o))) { say(p, "Locked. It belongs to " + Players.name(server, o.owner)); return; }
		if (!p.startRiding(c)) say(p, "It is full");
	}

	private static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

	private static void open(MinecraftServer server, Car c, Owned o, ServerPlayer p) {
		Model m = o.kind();
		SimpleContainer box = OPEN.computeIfAbsent(o.id, id -> {
			SimpleContainer b = new SimpleContainer(m.slots) { @Override public boolean stillValid(Player who) { Car now = body(id); return now != null && who.distanceToSqr(now) < 64 && who instanceof ServerPlayer s && !Away.is(s); } };
			o.things.forEach((slot, s) -> { if (slot < b.getContainerSize()) b.setItem(slot, s.copy()); });
			b.addListener(x -> keep(server, id, b));
			return b;
		});
		p.openMenu(new SimpleMenuProvider((n, inventory, who) -> new ChestMenu(m.slots > 27 ? net.minecraft.world.inventory.MenuType.GENERIC_9x6 : net.minecraft.world.inventory.MenuType.GENERIC_9x3, n, inventory, box, m.slots / 9) {
			@Override public void removed(Player gone) { super.removed(gone); keep(server, o.id, box); if (server.getPlayerList().getPlayers().stream().noneMatch(q -> q != gone && q.containerMenu instanceof ChestMenu x && x.getContainer() == box)) OPEN.remove(o.id, box); }
		}, Component.literal(m.label)));
	}

	private static void keep(MinecraftServer server, UUID id, SimpleContainer box) {
		Owned o = get(server, id);
		if (o == null) return;
		Map<Integer, ItemStack> now = new HashMap<>();
		for (int i = 0; i < box.getContainerSize(); i++) if (!box.getItem(i).isEmpty()) now.put(i, box.getItem(i).copy());
		put(server, o.with(Map.copyOf(now)));
	}
}
