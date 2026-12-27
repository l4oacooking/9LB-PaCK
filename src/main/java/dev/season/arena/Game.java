package dev.season.arena;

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
		VOID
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
	/** Longest time in minutes; then {@link Round#timeUp} decides. */
	default int minutes() { return 10; }
	/** Half the width of the arena in blocks, for this many players. The world border stands there. */
	default int radius(int players) { return 40 + players * 8; }

	Round start(Match match);
}
