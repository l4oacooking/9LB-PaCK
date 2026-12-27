package dev.season.workers;

import java.util.Set;
import java.util.TreeSet;
import java.util.random.RandomGenerator;

/** What workers say. Short: at most {@link #LONGEST} letters, so it fits the speech bubble. */
public final class Lines {
	public static final int LONGEST = 84;

	public enum When { HELLO, HELLO_FRIEND, SIDE_DIG, SIDE_GOODS, ASK_CORNERS, OFFER, LOWER, NO, LAUGHED, LAUGHED_LOWER, FLOOR, LAST_YES, LAST_NO, ANGRY, DONE, REFUSES,
		DEAL, DEAL_GOODS, NO_MONEY, CHANGED, BUSY, WORKING, FETCHING, HERE, STOPPED, HIT, STICK, CALLED, NOTHING, TOO_LONG, TREASURE,
		COMES, ON_THE_WAY, STAYS, NOT_HERE, GOES_BACK }

	private static final Set<String> MEN = Set.of("Bruno", "Otto", "Gus", "Boris", "Pavel", "Alfie", "Hugo", "Tibor", "Magnus", "Lars", "Yusuf", "Hamid", "Zeki", "Basil", "Enzo", "Ivo", "Rufus", "Anton", "Karim", "Milo", "Sven",
			"Imran", "Bilal", "Tariq", "Asif", "Rashid", "Faisal", "Nadeem", "Usman", "Waqar", "Iqbal", "Kamran", "Saleem", "Junaid", "Hassan", "Zahid", "Adeel", "Farhan", "Shahid", "Jamal", "Rafiq", "Latif", "Murad"),
		WOMEN = Set.of("Hilda", "Marta", "Nell", "Ingrid", "Rosa", "Greta", "Olga", "Wilma", "Edda", "Fatma", "Salma", "Minna", "Petra", "Lotte", "Tilda", "Berta", "Layla", "Dora", "Agnes",
			"Ayesha", "Zainab", "Sana", "Nadia", "Amina", "Rabia", "Hina", "Bushra", "Saima", "Noor", "Farah", "Samina", "Asma", "Kiran", "Shazia", "Nasreen", "Parveen", "Tahira", "Uzma", "Mariam");

	private Lines() {}

	static boolean woman(String name) { return WOMEN.contains(name); }

	/** @param name what {@code %s} in the line becomes: a player or a thing */
	public static String say(When when, RandomGenerator r, String name) {
		String[] all = of(when);
		String line = all[r.nextInt(all.length)].replace("%s", name);
		return line.length() <= LONGEST ? line : line.substring(0, LONGEST - 3).stripTrailing() + "...";
	}

	/** Names for the people, and enough of them that two in one village never share one. */
	public static String name(RandomGenerator r, Set<String> taken) {
		TreeSet<String> free = new TreeSet<>(MEN);
		free.addAll(WOMEN);
		free.removeAll(taken);
		if (free.isEmpty()) return "Bruno No. " + (taken.size() + 1);
		return free.stream().skip(r.nextInt(free.size())).findFirst().orElseThrow();
	}

	static String[] of(When when) {
		return switch (when) {
			case HELLO -> new String[] { "Work? I do work. I also do sitting.", "Yes? If it is about the sheep, I was never there.", "You look like somebody who needs a hole.", "I dig, I carry, I complain. In that order.",
				"Hello. My back is fine, thanks for asking.", "New here? You have the arms of a paper boy." };
			case HELLO_FRIEND -> new String[] { "Ah, %s! My favourite wallet.", "%s! Good to see you. What is it today?", "Look who it is. For you I even stand up.", "%s again. My bread and butter." };
			case SIDE_DIG -> new String[] { "A hole! Show me where and I tell you how much.", "I like holes. They never talk back.", "Deep, wide or both?" };
			case SIDE_GOODS -> new String[] { "Tell me what. Normal things only, I don't do treasure.", "I know a place. I always know a place.", "Up to ten stacks. I have two arms and one back." };
			case ASK_CORNERS -> new String[] { "Take my stick and touch two corners. Then we talk money.", "Two corners with the stick. The rest is my problem." };
			case OFFER -> new String[] { "That is my price. A fair one, ask anybody.", "For that money I bring my own shovel.", "This much. And I don't look into your cellar.", "I counted twice. It came out higher the second time.",
				"That is the price. Breathing is included." };
			case LOWER -> new String[] { "Hm. Fine. My children can eat less.", "All right, a little. Do not tell the others.", "You are good at this. I hate it.", "Because the sun is shining. Go on.", "Fine. I dig the last bit with my eyes closed." };
			case NO -> new String[] { "No. Nice try.", "I can hear you, but no.", "That number hurts my knee.", "My grandmother asks for more, and she sits down." };
			case LAUGHED -> new String[] { "Half? For half I bring half a shovel.", "Ha! Half. Tell me another one.", "Half of me would do it. The lazy half." };
			case LAUGHED_LOWER -> new String[] { "HA! That was so bold, I like it. Here, less.", "Half! You are mad. Fine, a good bit less." };
			case FLOOR -> new String[] { "Lower than this I would have to pay you.", "That is the bottom. I know holes, trust me.", "Not one coin less. This is the floor." };
			case LAST_YES -> new String[] { "Your last word? Then this is mine. Shake on it.", "Meet me here and it is a deal." };
			case LAST_NO -> new String[] { "And my last word was the one before. Take it or leave it.", "Last offer heard. Last offer ignored." };
			case ANGRY -> new String[] { "ENOUGH! Now it costs more. That is for my nerves.", "You again with your numbers! The price just went up.", "Now I am in a mood, and moods cost extra." };
			case DONE -> new String[] { "That's it. Go and dig it with a spoon.", "I am done with you. Come back in two days, with cake.", "We are finished! I would rather talk to a creeper." };
			case REFUSES -> new String[] { "No. I am looking at that cloud.", "I don't know you. I don't want to know you.", "Talk to my shovel." };
			case DEAL -> new String[] { "Deal! I'm on my way.", "Shake on it. Consider it done.", "Money first, sweat second. Perfect.", "Good. You won't even know I was there. You will." };
			case DEAL_GOODS -> new String[] { "Deal! Go and do your thing, I do mine.", "Shake on it. It will find your pockets.", "Money first, sweat second. Perfect.", "Good. No need to wait for me, just keep your pockets open." };
			case NO_MONEY -> new String[] { "I don't take promises. You don't have that much.", "Your pocket says no." };
			case CHANGED -> new String[] { "Wait, something changed. Here is the new price.", "Things look different now. Have a look at the price again." };
			case BUSY -> new String[] { "Not now, I'm working for %s.", "%s was faster than you. Later." };
			case WORKING -> new String[] { "Looks good, doesn't it? Mind your feet.", "I'm getting there. Digging, not flying.", "If you find a boot in there, it's mine." };
			case FETCHING -> new String[] { "I'm on it. Go and do something useful meanwhile.", "It doesn't get faster if you watch.", "Nearly there. Well, not nearly. But there." };
			case HERE -> new String[] { "There you go, straight into your pockets.", "Done. Count it, I did. Twice.", "All yours. Tell your friends. The rich ones." };
			case STOPPED -> new String[] { "As you like. Here is the rest of your money.", "Fine, half a hole is also a hole." };
			case HIT -> new String[] { "Ow! What is wrong with you?", "Hey! I have a union!", "That's it, I'm not talking to you." };
			case STICK -> new String[] { "Here, my stick. Two corners, please. I want it back. One day.", "Touch two corners with it. Not my corners." };
			case CALLED -> new String[] { "You waved the stick? I'm listening.", "I can hear you from here. No need to shout.", "I was asleep. This had better be a big hole." };
			case NOTHING -> new String[] { "There is nothing in there. I can dig nothing, but not cheaply.", "I see only air and things I don't touch." };
			case TOO_LONG -> new String[] { "That takes longer than ten days. I'd miss my own birthday.", "Too big. Ten days is the longest I stay away from home." };
			case TREASURE -> new String[] { "I don't do treasure. Treasure gets people hurt." };
			case COMES -> new String[] { "Gladly. You go first, I'm right behind you.", "Good, I have my tools. Lead the way." };
			case ON_THE_WAY -> new String[] { "I'm right behind you.", "Just tell me where I should stay.", "Still with you. How far is it?" };
			case STAYS -> new String[] { "A nice place. I'll stay here.", "Good, I live here now. Tell me when there is work." };
			case NOT_HERE -> new String[] { "I can't stay on this spot. Let's find another one." };
			case GOES_BACK -> new String[] { "Then I'm off to my village. Thank you for having me.", "Good. You know where to find me." };
		};
	}
}
