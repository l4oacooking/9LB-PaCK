package dev.season.games;

import java.util.ArrayList;
import java.util.List;

/** Ten waves of monsters: who comes, what the chest holds afterwards, and what it is worth. */
public final class Waves {
	/** @param danger how much work one of them is, to compare waves */
	public enum Kind {
		ZOMBIE(10), SPIDER(10), SKELETON(12), HUSK(13), CAVE_SPIDER(14), STRAY(15), CREEPER(16), GUARD(18), PILLAGER(18), WITCH(24), WITHER_SKELETON(26), VINDICATOR(28), EVOKER(45), RAVAGER(80);
		public final int danger;
		Kind(int danger) { this.danger = danger; }
	}

	/** {@code base} of them always, and {@code perPlayer} more for everybody who fights. */
	private record Line(Kind kind, double base, double perPlayer) {}
	private record Wave(String name, List<Line> lines) {}
	/** Things for the chest. Counts are for one player if {@code each}, else for everybody together. */
	public record Loot(String item, double count, boolean each) {
		public int count(int players) { return Math.max(1, (int) Math.round(each ? count * players : count)); }
	}

	private static final List<Wave> WAVES = List.of(
		new Wave("Somebody is knocking", List.of(l(Kind.ZOMBIE, 1, 1.5))),
		new Wave("Eight legs", List.of(l(Kind.ZOMBIE, 1, 1), l(Kind.SPIDER, 1, 1))),
		new Wave("Keep your head down", List.of(l(Kind.ZOMBIE, 1, 1), l(Kind.SKELETON, 1, 1.4))),
		new Wave("Visitors from the desert", List.of(l(Kind.HUSK, 1, 1.5), l(Kind.SPIDER, 1, .5), l(Kind.SKELETON, 0, 1))),
		new Wave("Do not cuddle the green ones", List.of(l(Kind.CREEPER, 1, .75), l(Kind.GUARD, 1, 1), l(Kind.ZOMBIE, 0, 1))),
		new Wave("Cold fingers", List.of(l(Kind.STRAY, 1, 1), l(Kind.CAVE_SPIDER, 1, .8), l(Kind.GUARD, 1, 1.2))),
		new Wave("The hunting party", List.of(l(Kind.PILLAGER, 1, 1.5), l(Kind.VINDICATOR, 1, .6), l(Kind.WITCH, 1, .25))),
		new Wave("From below", List.of(l(Kind.WITHER_SKELETON, 1, 1.5), l(Kind.CREEPER, 1, .75), l(Kind.STRAY, 1, .9))),
		new Wave("Everybody at once", List.of(l(Kind.GUARD, 2, 1.3), l(Kind.VINDICATOR, 1, .8), l(Kind.WITCH, 1, .25), l(Kind.PILLAGER, 1, 1), l(Kind.CAVE_SPIDER, 1, .5))),
		new Wave("The big one", List.of(l(Kind.RAVAGER, 1, .25), l(Kind.EVOKER, 1, .2), l(Kind.VINDICATOR, 1, 1), l(Kind.WITHER_SKELETON, 1, .8), l(Kind.PILLAGER, 1, .8))));

	/** What is put into the chest after wave 0 (before the first), 1, 2 and so on. */
	private static final List<List<Loot>> LOOT = List.of(
		List.of(each("arrow", 16), each("cooked_beef", 4)),
		List.of(each("arrow", 12), each("cooked_beef", 3), all("golden_apple", 1)),
		List.of(each("arrow", 16), each("iron_leggings", 1), each("cooked_beef", 2)),
		List.of(each("arrow", 12), each("season:healing", 1), each("golden_apple", .5)),
		List.of(each("arrow", 16), each("iron_boots", 1), each("cooked_beef", 3)),
		List.of(each("arrow", 16), each("season:healing", 1), each("golden_apple", 1)),
		List.of(each("arrow", 16), each("diamond_sword", .5), each("cooked_beef", 3), each("golden_apple", .5)),
		List.of(each("arrow", 24), each("diamond_chestplate", .5), each("season:healing", 1)),
		List.of(each("arrow", 16), each("season:healing", 1), each("golden_apple", 1), each("cooked_beef", 3)),
		List.of(each("arrow", 32), each("golden_apple", 1.5), all("totem_of_undying", 1), each("season:healing", 1)));

	/** With their own things, players are usually far stronger than with the ones they get here. */
	private static final double OWN = 1.5;

	private Waves() {}

	private static Line l(Kind kind, double base, double perPlayer) { return new Line(kind, base, perPlayer); }
	private static Loot each(String item, double count) { return new Loot(item.contains(":") ? item : "minecraft:" + item, count, true); }
	private static Loot all(String item, double count) { return new Loot("minecraft:" + item, count, false); }

	public static int last() { return WAVES.size(); }
	/** @param wave from 1 */
	public static String name(int wave) { return WAVES.get(wave - 1).name; }

	/** Everybody who comes in this wave, mixed so that no gate sends only one kind. */
	public static List<Kind> monsters(int wave, int players, boolean ownItems) {
		List<Line> lines = WAVES.get(wave - 1).lines;
		int[] left = new int[lines.size()];
		int most = 0;
		for (int i = 0; i < left.length; i++) {
			Line l = lines.get(i);
			// A second giant is no fun for friends in full diamond either; there are more of the others.
			double more = ownItems && l.kind != Kind.RAVAGER ? OWN : 1;
			left[i] = Math.max(1, (int) Math.round((l.base + l.perPlayer * players) * more));
			most = Math.max(most, left[i]);
		}
		List<Kind> all = new ArrayList<>();
		for (int round = 0; round < most; round++) for (int i = 0; i < left.length; i++) if (left[i]-- > 0) all.add(lines.get(i).kind);
		return all;
	}

	public static List<Loot> loot(int afterWave) { return LOOT.get(afterWave); }

	/** Extra money for one player who lasted this many waves. Every wave is worth 5 dollars more than the one before, so the last ones count most. */
	public static long bonus(int survived) { return 5L * survived * (survived + 1) / 2; }
}
