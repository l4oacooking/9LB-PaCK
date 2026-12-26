package dev.season.museum;

import dev.season.api.Apps;
import dev.season.api.Net;
import dev.season.api.Players;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** All messages of the museum. Everything that comes from a player is checked in {@link Halls} and {@link Hunts}. */
public final class MuseumNet {
	public static final String APP = "museum";

	private MuseumNet() {}

	/** A number that is none of them throws the player out instead of doing something odd. */
	private static <E extends Enum<E>> StreamCodec<ByteBuf, E> one(E[] all) { return ByteBufCodecs.VAR_INT.map(i -> all[i], Enum::ordinal); }

	// ---- from the players ----

	/** TAKE, TURN and READ are for a stand, MOVE for a desk, TAKE_BACK for a treasure chest. */
	public enum Act { TAKE, TURN, READ, MOVE, TAKE_BACK }

	public record Do(Act act, BlockPos at) implements CustomPacketPayload {
		public static final Type<Do> TYPE = Net.type("museum_do");
		static final StreamCodec<RegistryFriendlyByteBuf, Do> CODEC = StreamCodec.composite(one(Act.values()), Do::act, BlockPos.STREAM_CODEC, Do::at, Do::new);
		@Override public Type<Do> type() { return TYPE; }
	}

	/** Draw the map for the treasure chest that is open. @param town the map shows the way from the town */
	public record Bury(String title, String riddle, boolean town) implements CustomPacketPayload {
		public static final Type<Bury> TYPE = Net.type("museum_bury");
		static final StreamCodec<RegistryFriendlyByteBuf, Bury> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(100), Bury::title, ByteBufCodecs.stringUtf8(600), Bury::riddle, ByteBufCodecs.BOOL, Bury::town, Bury::new);
		@Override public Type<Bury> type() { return TYPE; }
	}

	// ---- to the players ----

	/** What came of a click, shown in the menu that is open. */
	public record Answer(String text, boolean bad) implements CustomPacketPayload {
		public static final Type<Answer> TYPE = Net.type("museum_answer");
		static final StreamCodec<RegistryFriendlyByteBuf, Answer> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Answer::text, ByteBufCodecs.BOOL, Answer::bad, Answer::new);
		@Override public Type<Answer> type() { return TYPE; }
	}

	/** @param where on which stand it is, seen from the desk, empty if it went home */
	public record Entry(String id, UUID who, int day, long pay, String where) {
		static final StreamCodec<ByteBuf, Entry> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Entry::id, UUIDUtil.STREAM_CODEC, Entry::who, ByteBufCodecs.VAR_INT, Entry::day, ByteBufCodecs.VAR_LONG, Entry::pay, ByteBufCodecs.STRING_UTF8, Entry::where, Entry::new);
	}
	/** @param finder nobody yet = empty @param things the best of what was inside @param spot where it lies, only for whoever hid it, for everybody else empty */
	public record Dig(int id, String title, UUID by, int day, Optional<UUID> finder, int foundDay, List<ItemStack> things, String spot) {
		static final StreamCodec<RegistryFriendlyByteBuf, Dig> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Dig::id, ByteBufCodecs.STRING_UTF8, Dig::title, UUIDUtil.STREAM_CODEC, Dig::by, ByteBufCodecs.VAR_INT, Dig::day,
			ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), Dig::finder, ByteBufCodecs.VAR_INT, Dig::foundDay, ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list()), Dig::things, ByteBufCodecs.STRING_UTF8, Dig::spot, Dig::new);
	}
	/** Everything the app and the desk show. @param stands how many exhibits stand in the museum now @param digs open treasure hunts, then those that were found, each newest first */
	public record State(Optional<GlobalPos> desk, int stands, List<Entry> finds, List<Dig> digs, Map<UUID, String> names) implements CustomPacketPayload {
		public static final Type<State> TYPE = Net.type("museum_state");
		static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(ByteBufCodecs.optional(GlobalPos.STREAM_CODEC), State::desk, ByteBufCodecs.VAR_INT, State::stands, Entry.CODEC.apply(ByteBufCodecs.list()), State::finds,
			Dig.CODEC.apply(ByteBufCodecs.list()), State::digs, ByteBufCodecs.map(HashMap::new, UUIDUtil.STREAM_CODEC, ByteBufCodecs.STRING_UTF8), s -> new HashMap<>(s.names), State::new);
		@Override public Type<State> type() { return TYPE; }
		public String name(UUID who) { return names.getOrDefault(who, "Somebody"); }
	}

	/** The chest menu that was just opened is the inside of the treasure chest at {@code at}. @param from who had hidden it, if the player has just found it, else empty */
	public record Chest(int menu, BlockPos at, String from) implements CustomPacketPayload {
		public static final Type<Chest> TYPE = Net.type("museum_chest");
		static final StreamCodec<RegistryFriendlyByteBuf, Chest> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Chest::menu, BlockPos.STREAM_CODEC, Chest::at, ByteBufCodecs.STRING_UTF8, Chest::from, Chest::new);
		@Override public Type<Chest> type() { return TYPE; }
	}

	/** An unfolded treasure map. @param land see {@link Land#pack} @param walk empty if the map does not tell the way @param finder empty while it is open */
	public record Picture(int hunt, String title, String by, String riddle, byte[] land, Sketch.Mark mark, String depth, String walk, Hunt.State state, String finder, int day, int foundDay) implements CustomPacketPayload {
		public static final Type<Picture> TYPE = Net.type("museum_picture");
		private static final StreamCodec<ByteBuf, Sketch.Mark> MARK = StreamCodec.composite(ByteBufCodecs.DOUBLE, Sketch.Mark::x, ByteBufCodecs.DOUBLE, Sketch.Mark::y, ByteBufCodecs.BOOL, Sketch.Mark::town, ByteBufCodecs.DOUBLE, Sketch.Mark::townX, ByteBufCodecs.DOUBLE, Sketch.Mark::townY, Sketch.Mark::new);
		static final StreamCodec<RegistryFriendlyByteBuf, Picture> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Picture::hunt, ByteBufCodecs.STRING_UTF8, Picture::title, ByteBufCodecs.STRING_UTF8, Picture::by, ByteBufCodecs.STRING_UTF8, Picture::riddle,
			ByteBufCodecs.BYTE_ARRAY, Picture::land, MARK, Picture::mark, ByteBufCodecs.STRING_UTF8, Picture::depth, ByteBufCodecs.STRING_UTF8, Picture::walk, one(Hunt.State.values()), Picture::state, ByteBufCodecs.STRING_UTF8, Picture::finder,
			ByteBufCodecs.VAR_INT, Picture::day, ByteBufCodecs.VAR_INT, Picture::foundDay, Picture::new);
		@Override public Type<Picture> type() { return TYPE; }
	}

	static State state(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		Halls.Hall m = Halls.hall(server);
		Map<String, String> where = new HashMap<>();
		for (Halls.Shown s : m.shown()) if (m.has(s.at())) where.putIfAbsent(s.exhibit(), place(server, m.desk().get(), s.at()));
		List<Entry> finds = new ArrayList<>();
		m.ledger().finds().forEach((id, f) -> finds.add(new Entry(id, f.who(), Halls.day(f.at()), f.pay(), where.getOrDefault(id, ""))));
		// Open ones first, so that none of them is cut off.
		List<Dig> digs = Hunts.all(server).stream().filter(h -> h.state() != Hunt.State.TAKEN_BACK).sorted(Comparator.comparing((Hunt h) -> !h.open())).limit(120)
			.map(h -> new Dig(h.id(), h.title(), h.by(), Halls.day(h.since()), h.found().map(Hunt.Found::who), h.found().map(f -> Halls.day(f.at())).orElse(0), h.found().map(Hunt.Found::things).orElse(List.of()), h.open() && h.by().equals(p.getUUID()) ? Words.spot(h.at().pos().getX(), h.at().pos().getY(), h.at().pos().getZ()) : "")).toList();
		return new State(m.desk(), (int) m.shown().stream().filter(s -> m.has(s.at())).count(), finds, digs, Players.all(server));
	}

	/** "Pedestal, 12 blocks north" of the desk */
	private static String place(MinecraftServer server, GlobalPos desk, GlobalPos at) {
		var level = server.getLevel(at.dimension());
		String on = level != null && level.isLoaded(at.pos()) && level.getBlockState(at.pos()).getBlock() instanceof StandBlock b ? Character.toUpperCase(b.look.title.charAt(0)) + b.look.title.substring(1) + ", " : "On display, ";
		int dx = at.pos().getX() - desk.pos().getX(), dz = at.pos().getZ() - desk.pos().getZ();
		return on + (dx == 0 && dz == 0 ? at.pos().getY() > desk.pos().getY() ? "above the desk" : "below the desk" : Words.blocks(dx, dz));
	}

	private static void answer(ServerPlayer p, String problem, String good) { if (problem != null || good != null) Net.send(p, problem == null ? new Answer(good, false) : new Answer(problem, true)); }

	static void init() {
		Net.toServer(Do.TYPE, Do.CODEC, (m, p) -> {
			switch (m.act) {
				case TAKE -> answer(p, Halls.take(p, m.at), "It is yours again. The plate stays.");
				case TURN -> Halls.turn(p, m.at);
				case READ -> Hunts.read(p, m.at);
				case MOVE -> answer(p, Halls.moveTo(p, m.at), "Welcome to the museum!");
				case TAKE_BACK -> answer(p, Hunts.takeBack(p, m.at), null);
			}
		});
		Net.toServer(Bury.TYPE, Bury.CODEC, (m, p) -> answer(p, Hunts.bury(p, m.title, m.riddle, m.town), null));
		Net.toClient(Answer.TYPE, Answer.CODEC);
		Net.toClient(State.TYPE, State.CODEC);
		Net.toClient(Chest.TYPE, Chest.CODEC);
		Net.toClient(Picture.TYPE, Picture.CODEC);
		Apps.onOpen(APP, p -> Net.send(p, state(p)));
	}

}
