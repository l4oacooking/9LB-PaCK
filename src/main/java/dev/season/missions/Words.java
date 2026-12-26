package dev.season.missions;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Knows a compliment when it reads one, in English and Arabic. */
public final class Words {
	private static final Set<String> NICE = Set.of("nice", "beautiful", "great", "best", "love", "lovely", "cool", "amazing", "awesome", "wonderful", "pretty", "good", "smart", "clever", "kind", "sweet",
		"cute", "handsome", "gorgeous", "stunning", "perfect", "brilliant", "genius", "legend", "legendary", "king", "queen", "hero", "talented", "funny", "strong", "brave", "fantastic", "incredible",
		"excellent", "super", "epic", "fabulous", "magnificent", "charming", "friend", "bestie", "champion", "star", "fire", "goat", "gg", "respect", "proud", "favorite", "favourite", "better", "impressive",
		"elegant", "cozy", "cosy", "masterpiece", "marvelous", "marvellous", "splendid", "admire", "adore", "sunshine", "angel", "boss", "smile",
		"جميل", "جميلة", "حلو", "حلوة", "رائع", "رائعة", "احلى", "أحلى", "افضل", "أفضل", "احسن", "أحسن", "بحبك", "احبك", "أحبك", "ممتاز", "ممتازة", "عظيم", "ملك", "ملكة", "بطل", "اسطورة", "أسطورة",
		"كفو", "فنان", "عبقري", "مبدع", "قمر", "عسل", "حبيبي", "حبيب", "صديقي", "ذكي", "لطيف", "روعة", "تحفة", "الأفضل", "الافضل", "الأحسن", "الاحسن", "يجنن", "وحش", "غالي", "الغالي");
	private static final Set<String> NOT = Set.of("not", "no", "never", "isnt", "arent", "dont", "doesnt", "hate", "ugly", "worst", "bad", "stupid", "trash", "noob", "مش", "ليس", "لست", "مو", "اكره", "أكره", "قبيح", "غبي");
	private static final Pattern SPLIT = Pattern.compile("[^\\p{L}\\p{N}]+");

	private Words() {}

	/** What a player typed, as one clean line that is not too long. */
	public static String clean(String s, int most) {
		String one = s.replaceAll("[\\p{Cntrl}\u00a7]", " ").replaceAll("\\s+", " ").strip();
		return one.codePointCount(0, one.length()) <= most ? one : one.substring(0, one.offsetByCodePoints(0, most)).strip();
	}

	/** A nice word and nothing that turns it around, like in "not nice". */
	public static boolean compliment(String text) {
		boolean nice = false;
		// "isn't" becomes "isnt"; the dots and lines above Arabic letters do not matter.
		for (String w : SPLIT.split(text.toLowerCase(Locale.ROOT).replaceAll("['’`\\u064b-\\u0652]", ""))) {
			if (NOT.contains(w)) return false;
			nice |= NICE.contains(w);
		}
		return nice;
	}
}
