package dev.season.arena;

import dev.season.api.Net;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Everything the players' games and the server tell each other about tournaments. */
public final class Talk {
	private Talk() {}

	private static final StreamCodec<RegistryFriendlyByteBuf, List<String>> LINES = ByteBufCodecs.STRING_UTF8.<RegistryFriendlyByteBuf>cast().apply(ByteBufCodecs.list());
	private static final StreamCodec<RegistryFriendlyByteBuf, List<UUID>> PEOPLE = UUIDUtil.STREAM_CODEC.<RegistryFriendlyByteBuf>cast().apply(ByteBufCodecs.list());

	/**
	 * One kind of game for the app.
	 * @param items ordinal of {@link Game.Items} @param field ordinal of {@link Game.Field}
	 * @param bankIn ticks until the bank adds money again, 0 = it does @param cost what whoever starts it pays
	 * @param choices see {@link Game#choices} @param ways the rules for everything that can be chosen, one for each number of {@link Game#with}
	 */
	public record Kind(String id, String title, String rules, ItemStack icon, int min, int minutes, int items, int field, long bankIn, long cost, List<Game.Choice> choices, List<String> ways) {
		private static final StreamCodec<RegistryFriendlyByteBuf, Game.Choice> CHOICE = StreamCodec.of((b, c) -> { b.writeUtf(c.first()); b.writeUtf(c.aboutFirst()); b.writeUtf(c.second()); b.writeUtf(c.aboutSecond()); b.writeVarInt(c.players()); },
			b -> new Game.Choice(b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(), b.readVarInt()));
		private static final StreamCodec<RegistryFriendlyByteBuf, List<Game.Choice>> CHOICES = CHOICE.apply(ByteBufCodecs.list());
		static final StreamCodec<RegistryFriendlyByteBuf, Kind> CODEC = StreamCodec.of((b, k) -> {
			b.writeUtf(k.id); b.writeUtf(k.title); b.writeUtf(k.rules); ItemStack.OPTIONAL_STREAM_CODEC.encode(b, k.icon);
			b.writeVarInt(k.min); b.writeVarInt(k.minutes); b.writeVarInt(k.items); b.writeVarInt(k.field); b.writeVarLong(k.bankIn); b.writeVarLong(k.cost); CHOICES.encode(b, k.choices); LINES.encode(b, k.ways);
		}, b -> new Kind(b.readUtf(), b.readUtf(), b.readUtf(), ItemStack.OPTIONAL_STREAM_CODEC.decode(b), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarLong(), b.readVarLong(), CHOICES.decode(b), LINES.decode(b)));
		/** The rules as it was chosen. */
		public String rules(int chosen) { return chosen < ways.size() ? ways.get(chosen) : rules; }
		/** How many players it needs as it was chosen. */
		public int min(int chosen) { int n = min; for (int i = 0; i < choices.size(); i++) if ((chosen >> i & 1) != 0) n = Math.max(n, choices.get(i).players()); return n; }
	}

	/** One tournament that is over. @param ago ticks */
	public record Past(String title, ItemStack icon, long ago, List<String> winners, int players, long prize) {
		static final StreamCodec<RegistryFriendlyByteBuf, Past> CODEC = StreamCodec.of((b, p) -> {
			b.writeUtf(p.title); ItemStack.OPTIONAL_STREAM_CODEC.encode(b, p.icon); b.writeVarLong(p.ago); LINES.encode(b, p.winners); b.writeVarInt(p.players); b.writeVarLong(p.prize);
		}, b -> new Past(b.readUtf(), ItemStack.OPTIONAL_STREAM_CODEC.decode(b), b.readVarLong(), LINES.decode(b), b.readVarInt(), b.readVarLong()));
	}

	public record Best(UUID id, String name, int won, int played, long money) {
		static final StreamCodec<RegistryFriendlyByteBuf, Best> CODEC = StreamCodec.of((b, p) -> {
			UUIDUtil.STREAM_CODEC.encode(b, p.id); b.writeUtf(p.name); b.writeVarInt(p.won); b.writeVarInt(p.played); b.writeVarLong(p.money);
		}, b -> new Best(UUIDUtil.STREAM_CODEC.decode(b), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readVarLong()));
	}

	/** Everything the app shows. @param online how many players could join @param money what the player has */
	public record State(List<Kind> games, List<Past> past, List<Best> best, int online, long money) implements CustomPacketPayload {
		public static final Type<State> TYPE = Net.type("arena_state");
		static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(Kind.CODEC.apply(ByteBufCodecs.list()), State::games, Past.CODEC.apply(ByteBufCodecs.list()), State::past,
			Best.CODEC.apply(ByteBufCodecs.list()), State::best, ByteBufCodecs.VAR_INT, State::online, ByteBufCodecs.VAR_LONG, State::money, State::new);
		@Override public Type<State> type() { return TYPE; }
	}

	/** What the running tournament is doing. */
	public enum Stage { /** There is none. */ NONE, /** Everybody decides. */ ASK, /** The land is being made. */ LAND, /** People are inside. */ PLAY }

	/**
	 * The tournament that is about to start or running, for everybody on the server.
	 * @param starter nothing if it starts by itself @param cost what the starter has paid @param prize what there is to win so far, with the cost and the fees
	 * @param left ticks until it starts, while people decide @param whole how many they had at first @param mine 0 = not answered, 1 = joins, 2 = does not
	 * @param drawn this player is the one the others will be after; nobody else is told @param note what only this player has to know before it starts, or nothing
	 */
	public record Call(Stage stage, String title, String rules, ItemStack icon, String starter, boolean own, int field, long fee, long cost, long prize, int left, int whole, int percent, int min, List<UUID> in, int mine, boolean drawn, String note) implements CustomPacketPayload {
		public static final Type<Call> TYPE = Net.type("arena_call");
		public static final Call NONE = new Call(Stage.NONE, "", "", ItemStack.EMPTY, "", false, 0, 0, 0, 0, 0, 0, 0, 0, List.of(), 0, false, "");
		static final StreamCodec<RegistryFriendlyByteBuf, Call> CODEC = StreamCodec.of((b, c) -> {
			b.writeEnum(c.stage); b.writeUtf(c.title); b.writeUtf(c.rules); ItemStack.OPTIONAL_STREAM_CODEC.encode(b, c.icon); b.writeUtf(c.starter); b.writeBoolean(c.own); b.writeVarInt(c.field);
			b.writeVarLong(c.fee); b.writeVarLong(c.cost); b.writeVarLong(c.prize); b.writeVarInt(c.left); b.writeVarInt(c.whole); b.writeVarInt(c.percent); b.writeVarInt(c.min); PEOPLE.encode(b, c.in); b.writeVarInt(c.mine); b.writeBoolean(c.drawn); b.writeUtf(c.note);
		}, b -> new Call(b.readEnum(Stage.class), b.readUtf(), b.readUtf(), ItemStack.OPTIONAL_STREAM_CODEC.decode(b), b.readUtf(), b.readBoolean(), b.readVarInt(),
			b.readVarLong(), b.readVarLong(), b.readVarLong(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), PEOPLE.decode(b), b.readVarInt(), b.readBoolean(), b.readUtf()));
		/** It is played right where everybody is. */
		public boolean here() { return stage != Stage.NONE && field == Game.Field.HERE.ordinal(); }
		/** People are deciding about a big game that starts by itself. */
		public boolean byItself() { return stage == Stage.ASK && starter.isEmpty(); }
		@Override public Type<Call> type() { return TYPE; }
	}

	/** What somebody is doing inside. */
	public enum Role { /** Not inside. */ NONE, /** Still in the game. */ PLAYS, /** Out, but has another task. */ HUNTS, /** Out and watches, or came only to watch. */ WATCHES }

	/** For everybody inside, every second and whenever it changes. @param count ticks of the countdown, 0 while playing @param left ticks until time is up @param over the celebration */
	public record Inside(Role role, String title, int count, int left, boolean over, List<UUID> alive) implements CustomPacketPayload {
		public static final Type<Inside> TYPE = Net.type("arena_inside");
		public static final Inside NONE = new Inside(Role.NONE, "", 0, 0, false, List.of());
		static final StreamCodec<RegistryFriendlyByteBuf, Inside> CODEC = StreamCodec.of((b, i) -> {
			b.writeEnum(i.role); b.writeUtf(i.title); b.writeVarInt(i.count); b.writeVarInt(i.left); b.writeBoolean(i.over); PEOPLE.encode(b, i.alive);
		}, b -> new Inside(b.readEnum(Role.class), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readBoolean(), PEOPLE.decode(b)));
		@Override public Type<Inside> type() { return TYPE; }
	}

	public record Title(String title, String below) implements CustomPacketPayload {
		public static final Type<Title> TYPE = Net.type("arena_title");
		static final StreamCodec<RegistryFriendlyByteBuf, Title> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Title::title, ByteBufCodecs.STRING_UTF8, Title::below, Title::new);
		@Override public Type<Title> type() { return TYPE; }
	}

	public record Board(List<String> lines) implements CustomPacketPayload {
		public static final Type<Board> TYPE = Net.type("arena_board");
		static final StreamCodec<RegistryFriendlyByteBuf, Board> CODEC = StreamCodec.composite(LINES, Board::lines, Board::new);
		@Override public Type<Board> type() { return TYPE; }
	}

	/** The needle at the top. An empty list hides it. */
	public record Point(boolean on, Vec3 at, String label) implements CustomPacketPayload {
		public static final Type<Point> TYPE = Net.type("arena_point");
		public static final Point NONE = new Point(false, Vec3.ZERO, "");
		static final StreamCodec<RegistryFriendlyByteBuf, Point> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Point::on, Vec3.STREAM_CODEC, Point::at, ByteBufCodecs.STRING_UTF8, Point::label, Point::new);
		@Override public Type<Point> type() { return TYPE; }
	}

	/** Whether this player may fly with an elytra now. */
	public record Wings(boolean clipped) implements CustomPacketPayload {
		public static final Type<Wings> TYPE = Net.type("arena_wings");
		static final StreamCodec<RegistryFriendlyByteBuf, Wings> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Wings::clipped, Wings::new);
		@Override public Type<Wings> type() { return TYPE; }
	}

	/** Please start one. @param chosen see {@link Game#with} */
	public record Start(String game, boolean own, int chosen, long fee) implements CustomPacketPayload {
		public static final Type<Start> TYPE = Net.type("arena_start");
		static final StreamCodec<RegistryFriendlyByteBuf, Start> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(64), Start::game, ByteBufCodecs.BOOL, Start::own, ByteBufCodecs.VAR_INT, Start::chosen, ByteBufCodecs.VAR_LONG, Start::fee, Start::new);
		@Override public Type<Start> type() { return TYPE; }
	}

	/** What the server says to a {@link Start}: empty = it worked, else why not. */
	public record Answer(String why) implements CustomPacketPayload {
		public static final Type<Answer> TYPE = Net.type("arena_answer");
		static final StreamCodec<RegistryFriendlyByteBuf, Answer> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Answer::why, Answer::new);
		@Override public Type<Answer> type() { return TYPE; }
	}

	/** One of the buttons. */
	public enum Click { JOIN, NOT_NOW, LEAVE, WATCH }
	/** @param who only for {@link Click#WATCH} from inside: whom to look at; otherwise nobody */
	public record Press(Click what, UUID who) implements CustomPacketPayload {
		public static final Type<Press> TYPE = Net.type("arena_press");
		public static final UUID NOBODY = new UUID(0, 0);
		static final StreamCodec<RegistryFriendlyByteBuf, Press> CODEC = StreamCodec.of((b, p) -> { b.writeEnum(p.what); UUIDUtil.STREAM_CODEC.encode(b, p.who); }, b -> new Press(b.readEnum(Click.class), UUIDUtil.STREAM_CODEC.decode(b)));
		public Press(Click what) { this(what, NOBODY); }
		@Override public Type<Press> type() { return TYPE; }
	}

	static void init() {
		Net.toClient(State.TYPE, State.CODEC);
		Net.toClient(Call.TYPE, Call.CODEC);
		Net.toClient(Inside.TYPE, Inside.CODEC);
		Net.toClient(Title.TYPE, Title.CODEC);
		Net.toClient(Board.TYPE, Board.CODEC);
		Net.toClient(Point.TYPE, Point.CODEC);
		Net.toClient(Answer.TYPE, Answer.CODEC);
		Net.toClient(Wings.TYPE, Wings.CODEC);
		Net.toServer(Start.TYPE, Start.CODEC, (m, p) -> Net.send(p, new Answer(Arena.start(p, m.game, m.own, m.chosen, m.fee))));
		Net.toServer(Press.TYPE, Press.CODEC, (m, p) -> Arena.press(p, m.what, m.who));
	}
}
