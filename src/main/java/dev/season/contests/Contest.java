package dev.season.contests;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.contests.Script.Beat;
import dev.season.contests.Script.Round;
import dev.season.contests.Script.Step;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.item.ItemStack;

/**
 * One contest, from the first idea of the host to the last trophy. Unchangeable: every change makes a new one.
 * @param touched the {@code Clock} time of the last change while it is being prepared
 */
public record Contest(int id, Kind kind, String title, UUID host, GlobalPos stage, long fee, long touched, List<Category> categories, List<Entry> entries, List<Singer> singers, Show show, List<Win> wins) {
	public enum Kind {
		AWARDS("Awards day"), KARAOKE("Karaoke contest");
		public final String title;
		Kind(String title) { this.title = title; }
	}

	/** What a category is about. */
	public enum Mode {
		/** Everybody hands in one thing, mostly a photo, and says who made it. */ THING,
		/** Everybody names a player and says why. */ PERSON,
		/** The bank knows the answer. */ RICHEST
	}

	public record Category(int id, String name, Mode mode) {
		static final Codec<Category> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("id").forGetter(Category::id), Codec.STRING.fieldOf("name").forGetter(Category::name),
			Named.of(Mode.values(), Mode.THING).optionalFieldOf("mode", Mode.THING).forGetter(Category::mode)).apply(i, Category::new));
	}

	/**
	 * What somebody has handed in.
	 * @param who whose work it is, or who is meant @param thing a copy to look at, never the real one: that stays with the player @param worth for the richest
	 */
	public record Entry(int category, UUID by, UUID who, String text, ItemStack thing, long worth) {
		static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("category").forGetter(Entry::category), UUIDUtil.STRING_CODEC.fieldOf("by").forGetter(Entry::by),
			UUIDUtil.STRING_CODEC.fieldOf("who").forGetter(Entry::who), Codec.STRING.optionalFieldOf("text", "").forGetter(Entry::text),
			Named.THING.forGetter(Entry::thing), Codec.LONG.optionalFieldOf("worth", 0L).forGetter(Entry::worth)).apply(i, Entry::new));
	}

	/** @param paid what of the pot came from them; 0 once it is paid out @param points what the others gave for the song */
	public record Singer(UUID who, String song, long paid, List<Integer> points) {
		static final Codec<Singer> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("who").forGetter(Singer::who), Codec.STRING.optionalFieldOf("song", "").forGetter(Singer::song),
			Codec.LONG.optionalFieldOf("paid", 0L).forGetter(Singer::paid), Codec.INT.listOf().optionalFieldOf("points", List.of()).forGetter(Singer::points)).apply(i, Singer::new));
		Tally.Score score() { return Tally.Score.of(points); }
	}

	/** @param since when this step began @param until when it ends by itself, 0 = when the host says so; both are {@code Clock} times */
	public record Show(Step step, long since, long until, Map<UUID, Integer> votes) {
		static final Show NONE = new Show(Step.PREPARE, 0, 0, Map.of());
		static final Codec<Show> CODEC = RecordCodecBuilder.create(i -> i.group(Named.of(Beat.values(), Beat.PREPARE).fieldOf("beat").forGetter(s -> s.step.beat()), Codec.INT.optionalFieldOf("round", 0).forGetter(s -> s.step.round()),
			Codec.INT.optionalFieldOf("item", 0).forGetter(s -> s.step.item()), Codec.LONG.optionalFieldOf("since", 0L).forGetter(Show::since), Codec.LONG.optionalFieldOf("until", 0L).forGetter(Show::until),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT).optionalFieldOf("votes", Map.of()).forGetter(Show::votes))
			.apply(i, (beat, round, item, since, until, votes) -> new Show(new Step(beat, round, item), since, until, votes)));
	}

	/** Who has won what. Nobody in it = nobody voted. */
	public record Win(String category, List<UUID> who, String text, ItemStack thing) {
		static final Codec<Win> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("category").forGetter(Win::category), UUIDUtil.STRING_CODEC.listOf().optionalFieldOf("who", List.of()).forGetter(Win::who),
			Codec.STRING.optionalFieldOf("text", "").forGetter(Win::text), Named.THING.forGetter(Win::thing)).apply(i, Win::new));
	}

	/** One win of an earlier contest. */
	public record Past(long at, Kind kind, String contest, Win win) {
		static final Codec<Past> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("at").forGetter(Past::at), Named.of(Kind.values(), Kind.AWARDS).fieldOf("kind").forGetter(Past::kind),
			Codec.STRING.fieldOf("contest").forGetter(Past::contest), Win.CODEC.fieldOf("win").forGetter(Past::win)).apply(i, Past::new));
	}

	public static final Codec<Contest> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("id").forGetter(Contest::id), Named.of(Kind.values(), Kind.AWARDS).fieldOf("kind").forGetter(Contest::kind),
		Codec.STRING.fieldOf("title").forGetter(Contest::title), UUIDUtil.STRING_CODEC.fieldOf("host").forGetter(Contest::host), GlobalPos.CODEC.fieldOf("stage").forGetter(Contest::stage),
		Codec.LONG.optionalFieldOf("fee", 0L).forGetter(Contest::fee), Codec.LONG.optionalFieldOf("touched", 0L).forGetter(Contest::touched),
		Category.CODEC.listOf().optionalFieldOf("categories", List.of()).forGetter(Contest::categories), Entry.CODEC.listOf().optionalFieldOf("entries", List.of()).forGetter(Contest::entries),
		Singer.CODEC.listOf().optionalFieldOf("singers", List.of()).forGetter(Contest::singers), Show.CODEC.optionalFieldOf("show", Show.NONE).forGetter(Contest::show),
		Win.CODEC.listOf().optionalFieldOf("wins", List.of()).forGetter(Contest::wins)).apply(i, Contest::new));

	// ---- changed copies ----

	Contest host(UUID to) { return new Contest(id, kind, title, to, stage, fee, touched, categories, entries, singers, show, wins); }
	Contest stage(GlobalPos to) { return new Contest(id, kind, title, host, to, fee, touched, categories, entries, singers, show, wins); }
	Contest touched(long now) { return new Contest(id, kind, title, host, stage, fee, now, categories, entries, singers, show, wins); }
	Contest entries(List<Category> c, List<Entry> e) { return new Contest(id, kind, title, host, stage, fee, touched, List.copyOf(c), List.copyOf(e), singers, show, wins); }
	Contest singers(List<Singer> to) { return new Contest(id, kind, title, host, stage, fee, touched, categories, entries, List.copyOf(to), show, wins); }
	Contest show(Show to) { return new Contest(id, kind, title, host, stage, fee, touched, categories, entries, singers, to, wins); }
	Contest won(Win win) { List<Win> all = new ArrayList<>(wins); all.add(win); return new Contest(id, kind, title, host, stage, fee, touched, categories, entries, singers, show, List.copyOf(all)); }
	Contest singer(int at, UnaryOperator<Singer> change) { List<Singer> all = new ArrayList<>(singers); all.set(at, change.apply(all.get(at))); return singers(all); }

	// ---- questions ----

	public Step step() { return show.step; }
	/** The show is running. */
	public boolean on() { return show.step.on(); }
	public boolean karaoke() { return kind == Kind.KARAOKE; }
	public long pot() { return singers.stream().mapToLong(Singer::paid).sum(); }
	public Category category(int id) { return categories.stream().filter(c -> c.id == id).findFirst().orElse(null); }
	public Entry entry(int category, UUID by) { return entries.stream().filter(e -> e.category == category && e.by.equals(by)).findFirst().orElse(null); }
	/** The place of a singer in the list, -1 if they are not on it. */
	public int at(UUID who) { for (int i = 0; i < singers.size(); i++) if (singers.get(i).who.equals(who)) return i; return -1; }
	public Singer singer(UUID who) { return singers.stream().filter(s -> s.who.equals(who)).findFirst().orElse(null); }

	/** Who or what can win this round. If several have named the same player, that is one candidate. */
	public List<Entry> candidates(int round) {
		if (round < 0 || round >= categories.size()) return List.of();
		Category c = categories.get(round);
		List<Entry> out = new ArrayList<>();
		for (Entry e : entries) {
			if (e.category != c.id) continue;
			int same = -1;
			if (c.mode == Mode.PERSON) for (int i = 0; i < out.size(); i++) if (out.get(i).who.equals(e.who)) same = i;
			if (same < 0) { out.add(e); continue; }
			Entry first = out.get(same);
			out.set(same, new Entry(first.category, first.by, first.who, first.text.isEmpty() ? e.text : first.text, first.thing.isEmpty() ? e.thing : first.thing, first.worth));
		}
		return out;
	}

	public List<Round> rounds() {
		if (karaoke()) return singers.stream().map(s -> new Round(1, true)).toList();
		List<Round> out = new ArrayList<>();
		for (int i = 0; i < categories.size(); i++) { int n = candidates(i).size(); out.add(new Round(n, n > 1 && categories.get(i).mode != Mode.RICHEST)); }
		return out;
	}

	/** Nobody votes for themselves: neither for their own work nor for themselves. */
	public static boolean own(Entry e, Mode mode, UUID who) { return e.who.equals(who) || mode == Mode.THING && e.by.equals(who); }

	/** Whether this player has something to vote on right now. */
	public boolean mayVote(UUID who) {
		Step s = step();
		if (s.beat() != Beat.VOTE) return false;
		if (karaoke()) return !singers.get(s.round()).who.equals(who);
		return candidates(s.round()).stream().anyMatch(e -> !own(e, categories.get(s.round()).mode, who));
	}

	/** Whether this vote counts. For an awards day the number of the candidate, for a song 1 to 10 points. */
	public boolean fits(UUID who, int vote) {
		if (!mayVote(who)) return false;
		if (karaoke()) return vote >= 1 && vote <= Tally.MOST_POINTS;
		List<Entry> all = candidates(step().round());
		return vote >= 0 && vote < all.size() && !own(all.get(vote), categories.get(step().round()).mode, who);
	}

	static <T> List<T> without(List<T> list, java.util.function.Predicate<T> what) { return list.stream().filter(what.negate()).toList(); }
	static <T, R> List<R> each(List<T> list, Function<T, R> what) { return list.stream().map(what).toList(); }
}
