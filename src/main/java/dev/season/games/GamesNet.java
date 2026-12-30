package dev.season.games;

import dev.season.api.Net;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/** What the games show on the players' screens beside what the arena shows. The players' games never send anything here. */
public final class GamesNet {
	/** The faces of the role cards; there is a picture for each, textures/gui/games/card_(name).png. */
	public enum Face { RUNNER, HUNTER, HIDER, SEEKER }

	/** A card is drawn in the middle of the screen, turns round and shows who you are. {@code quick} = without the shuffling, for a change in the middle of a game. */
	public record Card(int face, String title, String line, boolean quick) implements CustomPacketPayload {
		public static final Type<Card> TYPE = Net.type("games_card");
		static final StreamCodec<RegistryFriendlyByteBuf, Card> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Card::face, ByteBufCodecs.stringUtf8(60), Card::title, ByteBufCodecs.stringUtf8(120), Card::line, ByteBufCodecs.BOOL, Card::quick, Card::new);
		@Override public Type<Card> type() { return TYPE; }
	}

	/** Nothing can be seen for this many ticks. 0 takes it off. */
	public record Blindfold(int ticks) implements CustomPacketPayload {
		public static final Type<Blindfold> TYPE = Net.type("games_blindfold");
		static final StreamCodec<RegistryFriendlyByteBuf, Blindfold> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Blindfold::ticks, Blindfold::new);
		@Override public Type<Blindfold> type() { return TYPE; }
	}

	public record Goal(ItemStack picture, String title, String hint, boolean found) {
		static final StreamCodec<RegistryFriendlyByteBuf, Goal> CODEC = StreamCodec.composite(ItemStack.STREAM_CODEC, Goal::picture, ByteBufCodecs.stringUtf8(60), Goal::title, ByteBufCodecs.stringUtf8(120), Goal::hint, ByteBufCodecs.BOOL, Goal::found, Goal::new);
	}
	public record Rival(String name, int found, boolean you) {
		static final StreamCodec<RegistryFriendlyByteBuf, Rival> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(40), Rival::name, ByteBufCodecs.VAR_INT, Rival::found, ByteBufCodecs.BOOL, Rival::you, Rival::new);
	}

	/** The list of an item race. Without goals the race is over. */
	public record Race(List<Goal> goals, List<Rival> rivals) implements CustomPacketPayload {
		public static final Type<Race> TYPE = Net.type("games_race");
		public static final Race NONE = new Race(List.of(), List.of());
		static final StreamCodec<RegistryFriendlyByteBuf, Race> CODEC = StreamCodec.composite(Goal.CODEC.apply(ByteBufCodecs.list(16)), Race::goals, Rival.CODEC.apply(ByteBufCodecs.list(100)), Race::rivals, Race::new);
		@Override public Type<Race> type() { return TYPE; }
	}

	/** One square of a bingo card. @param had one bit for each side that has it */
	public record Square(ItemStack picture, String title, String hint, long had) {
		static final StreamCodec<RegistryFriendlyByteBuf, Square> CODEC = StreamCodec.composite(ItemStack.STREAM_CODEC, Square::picture, ByteBufCodecs.stringUtf8(60), Square::title, ByteBufCodecs.stringUtf8(120), Square::hint, ByteBufCodecs.VAR_LONG, Square::had, Square::new);
	}
	/** A player or a team. @param people nobody if all of them went home @param longest how many squares they have in their best line */
	public record Side(String name, int colour, List<UUID> people, int squares, int longest) {
		static final StreamCodec<RegistryFriendlyByteBuf, Side> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(40), Side::name, ByteBufCodecs.INT, Side::colour, UUIDUtil.STREAM_CODEC.<RegistryFriendlyByteBuf>cast().apply(ByteBufCodecs.list(100)), Side::people,
			ByteBufCodecs.VAR_INT, Side::squares, ByteBufCodecs.VAR_INT, Side::longest, Side::new);
	}

	/** The bingo card and who has what. Without squares the game is over. @param sides always in the same order @param mine which of them you are, or below 0 for whoever watches */
	public record Sheet(boolean lockout, boolean teams, List<Square> squares, List<Side> sides, int mine) implements CustomPacketPayload {
		public static final Type<Sheet> TYPE = Net.type("games_bingo");
		public static final Sheet NONE = new Sheet(false, false, List.of(), List.of(), -1);
		static final StreamCodec<RegistryFriendlyByteBuf, Sheet> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Sheet::lockout, ByteBufCodecs.BOOL, Sheet::teams, Square.CODEC.apply(ByteBufCodecs.list(25)), Sheet::squares, Side.CODEC.apply(ByteBufCodecs.list(64)), Sheet::sides, ByteBufCodecs.INT, Sheet::mine, Sheet::new);
		@Override public Type<Sheet> type() { return TYPE; }
	}

	private GamesNet() {}

	static void init() {
		Net.toClient(Card.TYPE, Card.CODEC);
		Net.toClient(Blindfold.TYPE, Blindfold.CODEC);
		Net.toClient(Race.TYPE, Race.CODEC);
		Net.toClient(Sheet.TYPE, Sheet.CODEC);
	}
}
