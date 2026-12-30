package dev.season.arena;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.world.item.ItemStack;

/** One kind of tournament. It has no state itself; {@link #start} makes a {@link Round} for every match. Register it with {@link Games#add} in the main entrypoint of the part. */
public interface Game {
	/** Which piece of world it is played in. Whatever happens there never touches the real world, and it is wiped afterwards. */
	enum Field {
		/** A copy of the area around the real spawn, with everything the players have built. Chests in it are empty. */
		SPAWN_COPY,
		/** Fresh natural land nobody has seen, new for every match. */
		WILD,
		/** Nothing at all: the round builds its own arena in {@link Round#prepare}. */
		VOID,
		/**
		 * Right where everybody is: an exact copy of the world they play in, at the same place, with every house, chest and animal. It is announced five minutes before, everybody on the server is in unless they say no,
		 * nobody pays a fee, and they start where they stand, with their own things. Items must be OWN.
		 */
		HERE
	}

	/** What players carry inside. */
	enum Items {
		/** Copies of what they had on them. */
		OWN,
		/** Everybody the same: nothing, or what the round hands out. */
		EQUAL,
		/** Whoever starts it chooses between the two. */
		CHOICE
	}

	/** Two ways to play it, for whoever starts it; the first one is what is chosen at first. The words go onto a button, what they mean into its help. @param players how many have to be there for the second one */
	record Choice(String first, String aboutFirst, String second, String aboutSecond, int players) {}

	/** Lower case letters and _ only. */
	String id();
	String title();
	/** One or two short sentences for the phone: what to do and how to win. */
	String rules();
	ItemStack icon();
	Field field();
	Items items();
	default int minPlayers() { return 2; }
	/** What whoever starts it pays, in whole dollars. It goes to the winner. The games that cost something are the big ones, which also start by themselves now and then; then nobody pays. */
	default long cost() { return 0; }
	/** What whoever starts it chooses, at most two. */
	default List<Choice> choices() { return List.of(); }
	/** This game as it was chosen: one bit for each of the {@link #choices}, set for the second way. It keeps the {@link #id}; title, rules, players and everything else may be different. */
	default Game with(int chosen) { return this; }
	/** Longest time in minutes; then {@link Round#timeUp} decides. */
	default int minutes() { return 10; }
	/** Players fight each other in it, so nobody may fly away: no elytra and no happy ghast. */
	default boolean noFlying() { return false; }
	/**
	 * Only for {@link Field#HERE}: whom all the others are after. Asked when it is announced, so that they can run, and again when one of them does not play after all; then the five minutes begin again if somebody new is drawn.
	 * @param players everybody who plays @param before who was drawn already and still plays
	 */
	default Set<UUID> draw(List<UUID> players, Set<UUID> before) { return Set.of(); }
	/** Only for {@link Field#HERE}: the big words everybody sees five minutes before. @param drawn for those the others are after; the others do not learn who it is @param in "in 5 minutes", or less for those who join later */
	default Warning warning(boolean drawn, String in) { return new Warning(title() + " " + in, "It happens right here. Get ready."); }
	record Warning(String title, String below) {}
	/** Only for {@link Field#HERE}: whoever is further than {@code far} blocks away when it starts is put {@code to} blocks away. From those who are drawn, or else from the middle of everybody. */
	default Reach reach() { return new Reach(1000, 300); }
	record Reach(int far, int to) {}
	/** Half the width of the arena in blocks, for this many players. The world border stands there. Not for {@link Field#HERE}, where the round decides about the border. */
	default int radius(int players) { return 40 + players * 8; }

	Round start(Match match);
}
