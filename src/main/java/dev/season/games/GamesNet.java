package dev.season.games;

import dev.season.api.Net;
import java.util.List;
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

	private GamesNet() {}

	static void init() {
		Net.toClient(Card.TYPE, Card.CODEC);
		Net.toClient(Blindfold.TYPE, Blindfold.CODEC);
		Net.toClient(Race.TYPE, Race.CODEC);
	}
}
