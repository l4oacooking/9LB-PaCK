package dev.season.cars;

import dev.season.api.Apps;
import dev.season.api.Net;
import dev.season.api.Players;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** What the games and the server tell each other about cars. */
public final class CarsNet {
	public static final String APP = "cars";

	/** The driver's game, every tick: where the car is now. */
	public record Step(int car, double x, double y, double z, float yaw, float pitch, float wheels, float speed, float revs, int shows) implements CustomPacketPayload {
		public static final Type<Step> TYPE = Net.type("car_step");
		static final StreamCodec<RegistryFriendlyByteBuf, Step> CODEC = StreamCodec.of((b, s) -> { b.writeVarInt(s.car); b.writeDouble(s.x); b.writeDouble(s.y); b.writeDouble(s.z); b.writeFloat(s.yaw); b.writeFloat(s.pitch); b.writeFloat(s.wheels); b.writeFloat(s.speed); b.writeFloat(s.revs); b.writeVarInt(s.shows); },
			b -> new Step(b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readVarInt()));
		@Override public Type<Step> type() { return TYPE; }
	}

	/** The server did not accept a step: the car is here. */
	public record Back(int car, double x, double y, double z, float yaw) implements CustomPacketPayload {
		public static final Type<Back> TYPE = Net.type("car_back");
		static final StreamCodec<RegistryFriendlyByteBuf, Back> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Back::car, ByteBufCodecs.DOUBLE, Back::x, ByteBufCodecs.DOUBLE, Back::y, ByteBufCodecs.DOUBLE, Back::z, ByteBufCodecs.FLOAT, Back::yaw, Back::new);
		@Override public Type<Back> type() { return TYPE; }
	}

	public enum What { BUY, TOW, ALLOW, FORBID }
	/** From the app. {@code which}: the model for BUY, otherwise a car or a player. */
	public record Ask(int what, int model, UUID which) implements CustomPacketPayload {
		public static final Type<Ask> TYPE = Net.type("car_ask");
		static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Ask::what, ByteBufCodecs.VAR_INT, Ask::model, UUIDUtil.STREAM_CODEC, Ask::which, Ask::new);
		@Override public Type<Ask> type() { return TYPE; }
	}

	/** @param where a short text: how far, in which world */
	public record Mine(UUID id, int model, String where) {
		static final StreamCodec<RegistryFriendlyByteBuf, Mine> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Mine::id, ByteBufCodecs.VAR_INT, Mine::model, ByteBufCodecs.stringUtf8(80), Mine::where, Mine::new);
	}
	public record Friend(UUID id, String name, boolean allowed) {
		static final StreamCodec<RegistryFriendlyByteBuf, Friend> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Friend::id, ByteBufCodecs.stringUtf8(40), Friend::name, ByteBufCodecs.BOOL, Friend::allowed, Friend::new);
	}
	/** What the app shows. {@code say}: the answer to the last wish, {@code bad}: it did not work. */
	public record State(long money, List<Mine> cars, List<Friend> friends, String say, boolean bad) implements CustomPacketPayload {
		public static final Type<State> TYPE = Net.type("cars");
		static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_LONG, State::money, Mine.CODEC.apply(ByteBufCodecs.list(200)), State::cars, Friend.CODEC.apply(ByteBufCodecs.list(200)), State::friends, ByteBufCodecs.stringUtf8(120), State::say, ByteBufCodecs.BOOL, State::bad, State::new);
		@Override public Type<State> type() { return TYPE; }
	}

	private CarsNet() {}

	static void init() {
		Net.toClient(State.TYPE, State.CODEC);
		Net.toClient(Back.TYPE, Back.CODEC);
		Net.toServer(Step.TYPE, Step.CODEC, 0, (s, p) -> step(p, s));
		Net.toServer(Ask.TYPE, Ask.CODEC, 2, (a, p) -> ask(p, a));
		Apps.onOpen(APP, p -> Net.send(p, state(p, "", false)));
	}

	/** Moves a car as its driver's game says, if that is possible. Returns whether it was. */
	public static boolean step(ServerPlayer p, Step s) {
		if (!(p.getVehicle() instanceof Car c) || c.getId() != s.car || c.getFirstPassenger() != p) return false;
		boolean sane = Double.isFinite(s.x) && Double.isFinite(s.y) && Double.isFinite(s.z) && Float.isFinite(s.yaw) && Float.isFinite(s.pitch) && Float.isFinite(s.wheels) && Float.isFinite(s.speed) && Float.isFinite(s.revs);
		MinecraftServer server = p.level().getServer();
		boolean may = sane && Garage.mayDrive(server, p.getUUID(), Garage.get(server, c.owned));
		if (may) {
			// Faster than the car can go, up through the air, or through a wall: no. Several steps may arrive at once after a hiccup, each is measured alone.
			double flat = Math.hypot(s.x - c.getX(), s.z - c.getZ()), up = s.y - c.getY(), m = c.model().top * .05;
			may = flat <= m * 1.25 + .1 && up <= .6 && up >= -3 && p.level().hasChunkAt(net.minecraft.core.BlockPos.containing(s.x, s.y, s.z));
			double yaw = Math.toRadians(s.yaw);
			if (may && flat > 1e-4 && inside(c, s.x, s.y, s.z, yaw) && !inside(c, c.getX(), c.getY(), c.getZ(), Math.toRadians(c.getYRot()))) may = false;
			if (may && up > .02 && Footing.ground(p.level(), s.x, s.z, s.y + .8) < s.y - 1.3 && Footing.ground(p.level(), c.getX(), c.getZ(), c.getY() + .8) < c.getY() - 1.3) may = false;
		}
		if (!may) { Net.send(p, new Back(c.getId(), c.getX(), c.getY(), c.getZ(), c.getYRot())); return false; }
		c.setPos(s.x, s.y, s.z);
		c.setYRot(s.yaw % 360);
		c.setXRot(Math.clamp(s.pitch, -60, 60));
		c.look(Math.clamp(s.wheels, -.7f, .7f), Math.clamp(s.speed, -60, 60), Math.clamp(s.revs, 0, 1.2f), s.shows & 127);
		return true;
	}

	/** Only the middle of the body, well above what it can climb: the driver's game is more exact. */
	private static boolean inside(Car c, double x, double y, double z, double yaw) {
		return Footing.inBlock(c.level(), new net.minecraft.world.phys.AABB(x - .5, y + 1.15, z - .5, x + .5, y + 1.4, z + .5));
	}

	private static void ask(ServerPlayer p, Ask a) {
		MinecraftServer server = p.level().getServer();
		if (a.what < 0 || a.what >= What.values().length) return;
		String no = "", yes = "";
		switch (What.values()[a.what]) {
			case BUY -> { if (a.model < 0 || a.model >= Model.values().length) return; no = Garage.buy(p, Model.of(a.model)); yes = "It is yours! Look around you"; }
			case TOW -> { no = Garage.tow(p, a.which); yes = "The tow truck brought it"; }
			case ALLOW -> { if (Players.online(server, a.which) == null) no = "They are not here"; else Garage.allow(server, p.getUUID(), a.which, true); }
			case FORBID -> Garage.allow(server, p.getUUID(), a.which, false);
		}
		Net.send(p, state(p, no.isEmpty() ? yes : no, !no.isEmpty()));
	}

	public static State state(ServerPlayer p, String say, boolean bad) {
		MinecraftServer server = p.level().getServer();
		List<Mine> cars = new ArrayList<>();
		for (Garage.Owned o : Garage.of(server, p.getUUID())) cars.add(new Mine(o.id(), o.kind().ordinal(), where(p, o)));
		List<UUID> keys = Garage.friends(server, p.getUUID());
		List<Friend> friends = new ArrayList<>();
		for (UUID k : keys) friends.add(new Friend(k, Players.name(server, k), true));
		for (ServerPlayer o : server.getPlayerList().getPlayers()) if (o != p && !keys.contains(o.getUUID())) friends.add(new Friend(o.getUUID(), o.getGameProfile().name(), false));
		return new State(dev.season.api.Money.balance(server, p.getUUID()), cars.size() > 200 ? cars.subList(0, 200) : cars, friends.size() > 200 ? friends.subList(0, 200) : friends, say, bad);
	}

	private static String where(ServerPlayer p, Garage.Owned o) {
		Car c = Garage.body(o.id());
		double x = c == null ? o.x() : c.getX(), z = c == null ? o.z() : c.getZ();
		if (o.world() != p.level().dimension()) return "In another world";
		long far = Math.round(Math.hypot(x - p.getX(), z - p.getZ()));
		return far < 6 ? "Right here" : far + " blocks away, at " + Math.round(x) + " / " + Math.round(z);
	}
}
