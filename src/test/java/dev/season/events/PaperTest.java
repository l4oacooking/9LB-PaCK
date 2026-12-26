package dev.season.events;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaperTest {
	/** Notes what is drawn instead of drawing it. Every letter is as wide as the type is on average. */
	private static class Proof implements Paper.Ink {
		final List<int[]> marks = new ArrayList<>();
		final StringBuilder words = new StringBuilder();
		int faces, things, arts;
		@Override public int width(Paper.Type t, String s) { return s.length() * (t == Paper.Type.BIG ? 11 : t == Paper.Type.HEAD ? 6 : 5); }
		@Override public void text(Paper.Type t, String s, int x, int y, int colour) { marks.add(new int[] {x, y, x + width(t, s), y + 7}); words.append(s).append(' '); }
		@Override public void fill(int x, int y, int w, int h, int colour) { marks.add(new int[] {x, y, x + w, y + h}); }
		@Override public void title(int x, int y) { marks.add(new int[] {x, y, x + Paper.TITLE_W, y + Paper.TITLE_H}); }
		@Override public void art(String name, int x, int y, int w, int h, int u, int v) { arts++; marks.add(new int[] {x, y, x + w, y + h}); assertTrue(u >= 0 && v >= 0 && u + w <= Paper.ART_W && v + h <= Paper.ART_H, "outside of the picture"); }
		@Override public void face(Object who, int x, int y, int size) { faces++; marks.add(new int[] {x, y, x + size, y + size}); }
		@Override public void thing(Object picture, int x, int y, int size) { things++; marks.add(new int[] {x, y, x + size, y + size}); }
	}

	private static Paper.Page page(int stories) { return page(stories, false); }

	/** @param photo whether the big story has one */
	private static Paper.Page page(int stories, boolean photo) {
		List<Paper.Article> a = new ArrayList<>();
		for (int i = 0; i < stories; i++) a.add(new Paper.Article("Headline number " + i + " with a few more words", "Something has happened, and it was number " + i + ". People talked about it all day long and then they went home to eat potatoes.", "lava", i % 3 == 0 ? UUID.randomUUID() : null, i == 1 ? "a trophy" : i == 0 && photo || i == 3 ? "a photo" : null, i == 0 && photo || i == 3, i % 2 == 0));
		return new Paper.Page(7, 14, "Sunny, with creepers", "All the news", a, List.of(new Paper.Number("Most jumps", "Ann", "4,312"), new Paper.Number("Longest walk", "SomebodyWithALong", "12.4 km")), List.of("Lost: one cow.", "For sale: hole, used.", "Wanted: roof."));
	}

	@Test void everythingStaysOnThePage() {
		for (int w : new int[] {240, 272, 310, 340, 360}) for (boolean photo : new boolean[] {false, true}) for (int stories = 1; stories <= Press.STORIES; stories++) {
			Proof ink = new Proof();
			Paper p = Paper.set(page(stories, photo), w, ink);
			p.draw(ink, 0, 0, 0, p.height());
			assertTrue(p.height() > 100 && p.height() < 2000);
			for (int[] m : ink.marks) assertTrue(m[0] >= -1 && m[2] <= w + 1 && m[1] >= -1 && m[3] <= p.height() + 1, "width " + w + ", " + stories + " stories: " + java.util.Arrays.toString(m) + " of " + p.height());
		}
	}

	@Test void everyStoryIsPrinted() {
		Proof ink = new Proof();
		Paper p = Paper.set(page(8), 340, ink);
		p.draw(ink, 0, 0, 0, p.height());
		String all = ink.words.toString();
		for (int i = 0; i < 8; i++) assertTrue(all.contains("number " + i), "story " + i + " is missing");
		assertTrue(all.contains("4,312"));
		assertTrue(ink.arts > 0 && ink.things > 0 && ink.faces > 0);
	}

	@Test void onlyWhatCanBeSeenIsDrawn() {
		Proof all = new Proof(), some = new Proof();
		Paper p = Paper.set(page(8), 340, all);
		p.draw(all, 0, 0, 0, p.height());
		p.draw(some, 0, 0, 0, 60);
		assertTrue(some.marks.size() < all.marks.size() / 2, some.marks.size() + " of " + all.marks.size());
	}

	@Test void aPieceOfAPictureStaysInThePicture() {
		for (String art : new String[] {"cart", "fish", "wither", "creeper", "void", "nobody has drawn this one"}) for (int w : new int[] {44, 92, 98, 148, Paper.ART_W - 2, Paper.ART_W}) for (int h : new int[] {27, 44, 54, Paper.ART_H}) {
			int[] at = Paper.cut(art, w, h);
			assertTrue(at[0] >= 0 && at[1] >= 0 && at[0] + w <= Paper.ART_W && at[1] + h <= Paper.ART_H, art + " " + w + "x" + h + ": " + java.util.Arrays.toString(at));
		}
		assertArrayEquals(new int[] {0, 0}, Paper.cut("fish", Paper.ART_W, Paper.ART_H), "a whole picture is not moved");
		assertTrue(Paper.cut("wither", 98, 44)[1] < Paper.cut("snow", 98, 44)[1], "heads are at the top, tracks in the snow are not");
	}

	@Test void noLonelyWordUnderTheBigHeadline() {
		List<String> lines = new ArrayList<>();
		Paper.Ink ink = new Proof() { @Override public void text(Paper.Type t, String s, int x, int y, int colour) { if (t == Paper.Type.BIG) lines.add(s); } };
		Paper.Page p = new Paper.Page(1, 1, "", "", List.of(new Paper.Article("Lava lake now worth more than the bank", "Hot.", "lava", null, null, false, false)), List.of(), List.of());
		Paper.set(p, 340, ink).draw(ink, 0, 0, 0, 400);
		assertEquals("LAVA LAKE NOW WORTH MORE THAN THE BANK", String.join(" ", lines).toUpperCase(java.util.Locale.ROOT));
		assertEquals(2, lines.size());
		assertTrue(Math.abs(lines.get(0).length() - lines.get(1).length()) <= 6, "not even: " + lines);
	}

	@Test void onlyTheDeadHaveSeenBetterDays() {
		// 288 is what a window of 320 has room for.
		for (int w : new int[] {288, 340}) for (boolean sad : new boolean[] {true, false}) {
			Proof ink = new Proof();
			Paper p = Paper.set(new Paper.Page(1, 1, "", "", List.of(new Paper.Article("Somebody finds diamonds", "Blue ones.", "diamond", UUID.randomUUID(), null, false, sad)), List.of(), List.of()), w, ink);
			p.draw(ink, 0, 0, 0, p.height());
			assertTrue(ink.words.toString().contains("Pictured"));
			assertEquals(sad, ink.words.toString().contains("better day"));
			assertFalse(ink.words.toString().contains("..."), "cut off: " + ink.words);
		}
	}

	@Test void oneVeryLongWord() {
		Proof ink = new Proof();
		Paper.Page bad = new Paper.Page(1, 1, "", "", List.of(new Paper.Article("W".repeat(60), "x".repeat(200), "press", null, null, false, false)), List.of(), List.of());
		assertTimeoutPreemptively(java.time.Duration.ofSeconds(5), () -> { Paper p = Paper.set(bad, 220, ink); p.draw(ink, 0, 0, 0, p.height()); });
	}
}
