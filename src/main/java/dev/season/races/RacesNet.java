package dev.season.races;

import dev.season.api.Net;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What is said between the players' games and the server about races. */
public final class RacesNet {
	private static final int TEXT = 200;

	private RacesNet() {}

	private static List<String> texts(FriendlyByteBuf b) { return b.readList(x -> x.readUtf(TEXT)); }
	private static void texts(FriendlyByteBuf b, List<String> l) { b.writeCollection(l, (x, s) -> x.writeUtf(s, TEXT)); }
	private static List<Integer> numbers(FriendlyByteBuf b) { return b.readList(FriendlyByteBuf::readVarInt); }
	private static void numbers(FriendlyByteBuf b, List<Integer> l) { b.writeCollection(l, FriendlyByteBuf::writeVarInt); }

	// ---- from the server ----

	/** One line in a list of times. */
	public record Line(UUID who, String name, int ticks, String note, boolean you) {
		private static Line read(FriendlyByteBuf b) { return new Line(b.readUUID(), b.readUtf(TEXT), b.readVarInt(), b.readUtf(TEXT), b.readBoolean()); }
		private void write(FriendlyByteBuf b) { b.writeUUID(who); b.writeUtf(name); b.writeVarInt(ticks); b.writeUtf(note); b.writeBoolean(you); }
	}

	/**
	 * A track as somebody sees it who may race on it.
	 * @param here they stand at the start and can begin; otherwise it is only shown
	 * @param open true if the menu should come up, false if it only changes one that is there
	 * @param way every plate from the start to the end of a lap, for the map
	 * @param say why something did not work, or nothing
	 */
	public record View(boolean open, boolean here, UUID track, String name, String builder, boolean mine, boolean free, boolean boats, int laps, int length, long fee, long pot, int runs, String problem, long balance,
		List<BlockPos> way, boolean round, List<Line> best, int my, String say) implements CustomPacketPayload {
		public static final Type<View> TYPE = Net.type("races_view");
		public static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.ofMember(View::write, View::read);
		private static View read(RegistryFriendlyByteBuf b) {
			return new View(b.readBoolean(), b.readBoolean(), b.readUUID(), b.readUtf(TEXT), b.readUtf(TEXT), b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarLong(), b.readVarLong(), b.readVarInt(), b.readUtf(TEXT), b.readVarLong(),
				b.readList(x -> x.readBlockPos()), b.readBoolean(), b.readList(Line::read), b.readVarInt(), b.readUtf(TEXT));
		}
		private void write(RegistryFriendlyByteBuf b) {
			b.writeBoolean(open); b.writeBoolean(here); b.writeUUID(track); b.writeUtf(name); b.writeUtf(builder); b.writeBoolean(mine); b.writeBoolean(free); b.writeBoolean(boats); b.writeVarInt(laps); b.writeVarInt(length); b.writeVarLong(fee);
			b.writeVarLong(pot); b.writeVarInt(runs); b.writeUtf(problem); b.writeVarLong(balance); b.writeCollection(way, (x, p) -> x.writeBlockPos(p)); b.writeBoolean(round); b.writeCollection(best, (x, l) -> l.write(x)); b.writeVarInt(my); b.writeUtf(say);
		}
		@Override public Type<View> type() { return TYPE; }
	}

	/** @param index as {@link Route#plate} counts: -1 the start, then the checkpoints, then the finish */
	public record Stop(int index, BlockPos pos, int reach) {}

	/** Everything the builder can change, for the book. @param loose the way can be changed @param ends the last of the stops is a finish, otherwise the race ends at the start */
	public record Settings(boolean open, UUID track, String name, boolean boats, int laps, long fee, int depth, boolean free, boolean proven, boolean loose, String problem, int runs, long earned, long pot, int length, List<Stop> stops, boolean ends, String say, boolean bad) implements CustomPacketPayload {
		public static final Type<Settings> TYPE = Net.type("races_settings");
		/** The track has been given up; the menu closes. */
		public static final Settings GONE = new Settings(false, new UUID(0, 0), "", false, 1, 0, 0, false, false, false, "", 0, 0, 0, 0, List.of(), false, "", false);
		public static final StreamCodec<RegistryFriendlyByteBuf, Settings> CODEC = StreamCodec.ofMember(Settings::write, Settings::read);
		public boolean gone() { return stops.isEmpty(); }
		private static Settings read(RegistryFriendlyByteBuf b) {
			return new Settings(b.readBoolean(), b.readUUID(), b.readUtf(TEXT), b.readBoolean(), b.readVarInt(), b.readVarLong(), b.readVarInt(), b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readUtf(TEXT), b.readVarInt(), b.readVarLong(), b.readVarLong(), b.readVarInt(),
				b.readList(x -> new Stop(x.readVarInt() - 1, x.readBlockPos(), x.readVarInt())), b.readBoolean(), b.readUtf(TEXT), b.readBoolean());
		}
		private void write(RegistryFriendlyByteBuf b) {
			b.writeBoolean(open); b.writeUUID(track); b.writeUtf(name); b.writeBoolean(boats); b.writeVarInt(laps); b.writeVarLong(fee); b.writeVarInt(depth); b.writeBoolean(free); b.writeBoolean(proven); b.writeBoolean(loose); b.writeUtf(problem); b.writeVarInt(runs);
			b.writeVarLong(earned); b.writeVarLong(pot); b.writeVarInt(length); b.writeCollection(stops, (x, s) -> { x.writeVarInt(s.index + 1); x.writeBlockPos(s.pos); x.writeVarInt(s.reach); }); b.writeBoolean(ends); b.writeUtf(say); b.writeBoolean(bad);
		}
		@Override public Type<Settings> type() { return TYPE; }
	}

	/** One track in the app. */
	public record Card(UUID track, String name, String builder, boolean mine, boolean free, boolean boats, int laps, int length, int checkpoints, long fee, long pot, int runs, String first, int firstTicks, int myTicks, BlockPos at, String world, boolean sameWorld) {
		private static Card read(FriendlyByteBuf b) {
			return new Card(b.readUUID(), b.readUtf(TEXT), b.readUtf(TEXT), b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarLong(), b.readVarLong(), b.readVarInt(), b.readUtf(TEXT), b.readVarInt(), b.readVarInt(), b.readBlockPos(),
				b.readUtf(TEXT), b.readBoolean());
		}
		private void write(FriendlyByteBuf b) {
			b.writeUUID(track); b.writeUtf(name); b.writeUtf(builder); b.writeBoolean(mine); b.writeBoolean(free); b.writeBoolean(boats); b.writeVarInt(laps); b.writeVarInt(length); b.writeVarInt(checkpoints); b.writeVarLong(fee); b.writeVarLong(pot); b.writeVarInt(runs);
			b.writeUtf(first); b.writeVarInt(firstTicks); b.writeVarInt(myTicks); b.writeBlockPos(at); b.writeUtf(world); b.writeBoolean(sameWorld);
		}
	}
	public record Cards(List<Card> all) implements CustomPacketPayload {
		public static final Type<Cards> TYPE = Net.type("races_cards");
		public static final StreamCodec<RegistryFriendlyByteBuf, Cards> CODEC = StreamCodec.ofMember((c, b) -> b.writeCollection(c.all, (x, l) -> l.write(x)), b -> new Cards(b.readList(Card::read)));
		@Override public Type<Cards> type() { return TYPE; }
	}

	public enum Phase { /** Nothing to show. */ NONE, /** A race is about to begin and one can still join. */ GATHER, /** Three, two, one. */ COUNT, RUN, /** At the finish or out, the others are still on the way. */ WAIT }

	/**
	 * What is on the screen during a race.
	 * @param ticks until it begins, or since it has begun
	 * @param fee what it costs to join; for {@link Phase#WAIT}, where nobody pays any more, the own time or 0 without one
	 * @param names who is in, during the race in the order they are in
	 * @param next where the next plate is
	 * @param apart the difference to the own best run at the last plate, or {@link #NO_TIME}
	 * @param note one line that is worth telling, like who has just finished
	 */
	public record Hud(Phase phase, String name, int ticks, boolean in, long fee, List<String> names, int passed, int checkpoints, int laps, int place, BlockPos next, int apart, boolean boats, boolean alone, String note) implements CustomPacketPayload {
		public static final int NO_TIME = Integer.MIN_VALUE;
		public static final Type<Hud> TYPE = Net.type("races_hud");
		public static final Hud OFF = new Hud(Phase.NONE, "", 0, false, 0, List.of(), 0, 0, 1, 0, BlockPos.ZERO, NO_TIME, false, false, "");
		public static final StreamCodec<RegistryFriendlyByteBuf, Hud> CODEC = StreamCodec.ofMember(Hud::write, Hud::read);
		private static Hud read(RegistryFriendlyByteBuf b) {
			return new Hud(b.readEnum(Phase.class), b.readUtf(TEXT), b.readVarInt(), b.readBoolean(), b.readVarLong(), texts(b), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readBlockPos(), b.readInt(), b.readBoolean(), b.readBoolean(), b.readUtf(TEXT));
		}
		private void write(RegistryFriendlyByteBuf b) {
			b.writeEnum(phase); b.writeUtf(name); b.writeVarInt(ticks); b.writeBoolean(in); b.writeVarLong(fee); texts(b, names); b.writeVarInt(passed); b.writeVarInt(checkpoints); b.writeVarInt(laps); b.writeVarInt(place); b.writeBlockPos(next); b.writeInt(apart);
			b.writeBoolean(boats); b.writeBoolean(alone); b.writeUtf(note);
		}
		@Override public Type<Hud> type() { return TYPE; }
	}

	/**
	 * How it went, when it is over.
	 * @param ticks the own time, or 0 without one @param before the own best time before this run, or 0 @param record the fastest of all so far
	 * @param won what they got @param splits the times at the plates and @param old those of the best run before, or none
	 * @param again they can go again right away for this fee, or -1
	 */
	public record Result(UUID track, String name, boolean alone, int ticks, int before, boolean record, long won, List<Line> order, List<Integer> splits, List<Integer> old, int checkpoints, long again) implements CustomPacketPayload {
		public static final Type<Result> TYPE = Net.type("races_result");
		public static final StreamCodec<RegistryFriendlyByteBuf, Result> CODEC = StreamCodec.ofMember(Result::write, Result::read);
		private static Result read(RegistryFriendlyByteBuf b) {
			return new Result(b.readUUID(), b.readUtf(TEXT), b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readVarLong(), b.readList(Line::read), numbers(b), numbers(b), b.readVarInt(), b.readLong());
		}
		private void write(RegistryFriendlyByteBuf b) {
			b.writeUUID(track); b.writeUtf(name); b.writeBoolean(alone); b.writeVarInt(ticks); b.writeVarInt(before); b.writeBoolean(record); b.writeVarLong(won); b.writeCollection(order, (x, l) -> l.write(x)); numbers(b, splits); numbers(b, old); b.writeVarInt(checkpoints); b.writeLong(again);
		}
		@Override public Type<Result> type() { return TYPE; }
	}

	// ---- from the players ----

	public enum Do { /** With everybody who stands at the start. */ RACE, /** Against the clock. */ ALONE, JOIN, LEAVE, /** Do not wait any longer. */ NOW, /** From the finish back to the start and once more. */ AGAIN, /** Show me this track, from the app. */ LOOK, /** Back to the last checkpoint. */ BACK, GIVE_UP }

	/** @param fee what the player has read; if it is more by now they are asked again */
	public record Act(Do what, UUID track, long fee) implements CustomPacketPayload {
		public static final Type<Act> TYPE = Net.type("races_act");
		private static final UUID NOTHING = new UUID(0, 0);
		public static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.composite(oneOf(Do.class), Act::what, UUIDUtil.STREAM_CODEC, Act::track, ByteBufCodecs.VAR_LONG, Act::fee, Act::new);
		public Act(Do what) { this(what, NOTHING, 0); }
		@Override public Type<Act> type() { return TYPE; }
	}

	public enum Change { NAME, BOATS, LAPS, FEE, DEPTH, OPEN, UP, DOWN, REACH, TAKE_OUT, START_OVER, GIVE_UP }

	/** The builder changes something with the book. @param index as in {@link Stop} */
	public record Edit(UUID track, Change what, int index, long number, String text) implements CustomPacketPayload {
		public static final Type<Edit> TYPE = Net.type("races_edit");
		public static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Edit::track, oneOf(Change.class), Edit::what, ByteBufCodecs.INT, Edit::index, ByteBufCodecs.VAR_LONG, Edit::number, ByteBufCodecs.stringUtf8(Track.LONGEST_NAME * 2), Edit::text, Edit::new);
		@Override public Type<Edit> type() { return TYPE; }
	}

	private static <E extends Enum<E>> StreamCodec<RegistryFriendlyByteBuf, E> oneOf(Class<E> kind) { return StreamCodec.of(FriendlyByteBuf::writeEnum, b -> b.readEnum(kind)); }

	static void init() {
		Net.toClient(View.TYPE, View.CODEC);
		Net.toClient(Settings.TYPE, Settings.CODEC);
		Net.toClient(Cards.TYPE, Cards.CODEC);
		Net.toClient(Hud.TYPE, Hud.CODEC);
		Net.toClient(Result.TYPE, Result.CODEC);
		Net.toServer(Act.TYPE, Act.CODEC, (m, p) -> Heats.act(p, m));
		Net.toServer(Edit.TYPE, Edit.CODEC, (m, p) -> Tracks.edit(p, m));
	}
}
