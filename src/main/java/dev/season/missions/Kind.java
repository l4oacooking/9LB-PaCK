package dev.season.missions;

/**
 * All secret missions: what they pay, how long they take and every text about them. How the game sees that one is done is in {@link Checks}.
 * In the texts {f} is the friend it is about, {m} the one with the mission.
 */
public enum Kind {
	BED(800, 3, 0, 1, true, "Sweet dreams", "Sleep in {f}'s bed.", "Any bed near their home sign counts. Your own bed stays the place where you wake up.",
		"Someone slept in your bed.", "Sleepwalker in {f}'s bed", "The blanket was still warm. Friends say {m} looked well rested this morning."),
	DUCK(1500, 0, 1200, 1, true, "The duck", "Hide the rubber duck near {f}'s home for 1 game day.", "Within 24 blocks of their home sign. It is over if they find it.",
		"A rubber duck has lived with you for a whole day.", "Rubber duck lived with {f} for a day", "Nobody noticed. {m} calls it the longest visit of the season."),
	SHADOW(700, 30, 0, 1, false, "The shadow", "Stand right behind {f} for 30 seconds without being seen.", "Not further than 4 blocks. If they turn around and see you, it starts again.",
		"Someone stood right behind you for half a minute.", "{f} had a second shadow", "For half a minute {m} stood right behind them. {f} never turned around."),
	CAKE(400, 0, 0, 1, false, "Piece of cake", "Get {f} to give you a cake.", "They have to drop it for you and you pick it up.",
		"The cake you gave away was somebody's secret mission.", "", ""),
	FLOWER(600, 0, 0, 1, true, "The other flower", "Swap the flower in one of {f}'s pots for another one.", "Take the old one out with a right-click and put a different one in.",
		"Look closely at your flower pots.", "", ""),
	BOAT(400, 60, 0, 1, false, "Boat trip", "Sit in a boat with {f} for a minute.", "It does not have to be all at once, and it works on land too.",
		"The nice boat trip was a secret mission.", "", ""),
	SNOWBALL(500, 0, 0, 1, false, "Target practice", "Make {f} hit you with a snowball or a fish.", "A fish in the hand is enough. How you get them to do it is up to you.",
		"You hit somebody, and they were paid for it.", "{f} attacks {m} with a fish", "Or was it a snowball? Witnesses do not agree. {m} seemed strangely happy."),
	COMPLIMENT(500, 0, 300, 1, true, "Something nice", "Put a sign with a compliment at {f}'s home for 5 minutes.", "A new sign, with something like \"you are the best\" on it.",
		"Somebody left something nice at your home. Read your signs!", "", ""),
	BELL(600, 0, 0, 1, true, "Night bell", "Ring a bell at {f}'s home at night.", "There is no bell? Bring one along.",
		"The bell last night was no accident.", "", ""),
	SNEAK(500, 2, 0, 2, false, "Squats", "Get two friends to sneak near you at the same time.", "Both within 8 blocks of you, for 2 seconds.",
		"Your sneaking just made somebody rich.", "", ""),
	PUMPKIN(600, 60, 0, 1, false, "Pumpkin head", "Wear a carved pumpkin in front of {f} for a minute.", "They have to see you, not further than 8 blocks. Act normal.",
		"The pumpkin head was on a secret mission.", "", ""),
	PHOTO(900, 0, 0, 1, false, "Paparazzi", "Take a photo of {f} without them seeing you.", "With the polaroid camera, from not more than 32 blocks. They must be in the middle of the picture.",
		"Somebody has a new photo of you.", "Paparazzi follow {f}", "A photo that {f} knows nothing about was seen in {m}'s pocket."),
	FOLLOW(500, 150, 0, 1, false, "Follow me", "Get {f} to walk 150 blocks with you.", "On foot, not further than 10 blocks from each other.",
		"The little walk was a secret mission.", "", ""),
	MELON(600, 3, 0, 1, false, "On a melon", "Get {f} to stand on a melon for 3 seconds.", "A whole melon block. You may put it down wherever you like.",
		"You stood on a melon, and somebody was paid for it.", "", ""),
	PIG(800, 20, 0, 1, false, "Good pig", "Ride a pig in front of {f} for 20 seconds.", "They have to see you, not further than 12 blocks. You need a saddle.",
		"The pig rider was on a secret mission.", "{m} seen on a pig", "\"I thought nothing of it\", says {f}, who watched for quite a while."),
	FLESH(300, 0, 0, 1, false, "A little present", "Slip {f} a piece of rotten flesh.", "Drop it so that they pick it up. They need a free place in their pockets.",
		"Check your pockets. Something in there smells.", "", ""),
	STARE(400, 8, 0, 1, false, "Eye contact", "Look {f} in the eyes for 8 seconds without a break.", "They have to look back. Not further than 6 blocks.",
		"That long look into your eyes was a secret mission.", "", ""),
	HAT(900, 5, 0, 1, false, "New hat", "Get {f} to wear a carved pumpkin.", "For 5 seconds. Tell them it suits them.",
		"Your new hat was somebody's secret mission.", "{f} shows new hat", "The pumpkin was {m}'s idea. Designers are talking about it."),
	SWIM(300, 10, 0, 1, false, "Pool party", "Get {f} into the water with you for 10 seconds.", "Not further than 6 blocks from each other.",
		"The swim was a secret mission.", "", ""),
	COOKIES(700, 0, 300, 1, true, "The kind thief", "Put 8 cookies into one of {f}'s chests. They have to stay for 5 minutes.", "Any chest or barrel near their home sign.",
		"Somebody was at your chest. Nothing is missing, quite the opposite.", "Break-in at {f}'s: 8 cookies left behind", "Nothing was stolen. {m} was seen with crumbs on the shirt."),
	CHICKENS(900, 5, 0, 1, true, "Special delivery", "Leave 3 chickens at {f}'s door.", "Within 8 blocks of their home sign, more than there were before. Eggs count as delivery.",
		"Where do all these chickens come from?", "Chickens move in with {f}", "Three of them, without asking. {m} denies having eggs in every pocket."),
	GOLEM(800, 10, 0, 1, true, "Cold guest", "Build a snow golem at {f}'s door.", "Within 10 blocks of their home sign. It has to live for 10 seconds while you are near.",
		"The snow golem at your door did not come by itself.", "Snow golem waits at {f}'s door", "\"It just stared at me\", says {f}. {m} has very cold hands."),
	CREEP(700, 30, 0, 1, true, "Something at the door", "Sneak around {f}'s home sign at night for 30 seconds.", "Within 5 blocks of the sign, and really sneaking.",
		"Last night somebody was sneaking around your door.", "Strange figure at {f}'s door", "It was dark, it was sneaking, and it looked a lot like {m}."),
	BOUQUET(500, 0, 0, 1, false, "Say it with flowers", "Make {f} hit you with a flower.", "Give them one and be a little annoying.",
		"The flower you hit somebody with was worth a lot of money.", "", ""),
	CAMPFIRE(600, 20, 0, 2, false, "Round the fire", "Get two friends to a campfire with you at night for 20 seconds.", "All three within 5 blocks of the burning campfire.",
		"The cosy evening at the campfire was a secret mission.", "", "");

	public final long pay;
	/** Seconds it has to last, or blocks to walk for {@link #FOLLOW}; 0 = it is done at once. */
	public final int need;
	/** Seconds that something left at the friend's home has to stay there. */
	public final int stay;
	/** How many other players have to be online. */
	public final int others;
	/** Happens at the friend's home, so they need a home sign. */
	public final boolean home;
	public final String title;
	private final String task, tip, after, headline, story;

	Kind(long pay, int need, int stay, int others, boolean home, String title, String task, String tip, String after, String headline, String story) {
		this.pay = pay;
		this.need = need;
		this.stay = stay;
		this.others = others;
		this.home = home;
		this.title = title;
		this.task = task;
		this.tip = tip;
		this.after = after;
		this.headline = headline;
		this.story = story;
	}

	private static String fill(String s, String friend, String me) { return s.replace("{f}", friend).replace("{m}", me); }

	public String id() { return name().toLowerCase(java.util.Locale.ROOT); }
	public String task(String friend) { return fill(task, friend, ""); }
	public String tip(String friend) { return fill(tip, friend, ""); }
	/** What the friend is told when it is over. */
	public String after(String friend) { return fill(after, friend, ""); }
	/** Whether it is good enough for the newspaper. */
	public boolean news() { return !headline.isEmpty(); }
	public String headline(String friend, String me) { return fill(headline, friend, me); }
	public String story(String friend, String me) { return fill(story, friend, me); }

	/** The kind with this id, or null if a later version has dropped it. */
	public static Kind of(String id) { for (Kind k : values()) if (k.id().equals(id)) return k; return null; }
}
