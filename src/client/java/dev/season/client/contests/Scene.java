package dev.season.client.contests;

import dev.season.contests.Layout;
import dev.season.contests.Layout.Box;
import dev.season.contests.Slide;
import java.util.List;
import java.util.Locale;

/** Paints a slide. The same on the wall in the hall and small on the host's phone. */
final class Scene {
	static final int GOLD = 0xfff6d27a, CREAM = 0xfff6ead0, SOFT = 0xffcdb68c, INK = 0xff3a2413, GREEN = 0xff9fd47a, AMBER = 0xffffb347;
	private static final int BACK = 0, DEEP = 1, CARD = 2, THING = 3, FRONT = 4, TEXT = 5;
	private static final int[] CONFETTI = {0xffe0705a, 0xfff6d27a, 0xff8fc46a, 0xff86b6d9, 0xfff6ead0, 0xffc78ad6};

	private final Canvas c;
	private final Slide s;
	private final Box all;
	/** Ticks since the slide came and until it goes. */
	private final float age, left;
	/** Grows with the screen: 1 for 6 by 4 panels. */
	private final float u;

	private Scene(Canvas c, Slide s, float w, float h, double now) {
		this.c = c;
		this.s = s;
		all = new Box(0, 0, w, h);
		age = (float) Math.max(0, now - s.start());
		left = s.end() == 0 ? 0 : (float) Math.max(0, s.end() - now);
		u = Math.min(w / 92, h / 60);
	}

	/** @param now the time of the world, with the part of the tick */
	static void paint(Canvas c, Slide s, float w, float h, double now) {
		Scene p = new Scene(c, s, w, h, now);
		// On one or two panels there is only room for the thing itself.
		if (Math.min(w, h) < 20 && !s.thing().isEmpty()) { c.image("backdrop", p.all, BACK); p.thing(p.all, 1); return; }
		switch (s.look()) {
			case STILL -> p.still();
			case TITLE -> p.title();
			case CANDIDATE -> p.candidate();
			case VOTE -> p.vote();
			case RATE -> p.rate();
			case DRUM -> p.drum();
			case OPEN -> p.open();
			case WINNER -> p.winner();
			case SING -> p.sing();
			case SCORE -> p.score();
			case TABLE -> p.table();
		}
	}

	/** From 0 to 1 within some ticks, fast at first. */
	private float come(float after, float ticks) { float t = Math.clamp((age - after) / ticks, 0, 1); return 1 - (1 - t) * (1 - t) * (1 - t); }
	private static float sin(double a) { return (float) Math.sin(a); }

	private void thing(Box in, float grown) { c.item(-1, in.middleX(), in.middleY(), Math.min(in.w(), in.h()) * .92f * grown, THING); }

	/** A dark band at the bottom with a name and a line below it. Returns the box above. */
	private Box ribbon(String big, String small) {
		if (big.isEmpty() && small.isEmpty()) return all;
		float h = (small.isEmpty() ? 12 : 17) * u, y = all.h() - h;
		c.panel("ribbon", new Box(0, y, all.w(), h), .25f, 3 * u, CARD);
		c.text(big, all.middleX(), y + 3 * u, 7.5f * u, all.w() - 10 * u, GOLD, TEXT);
		c.text(small, all.middleX(), y + 11.4f * u, 4 * u, all.w() - 10 * u, CREAM, TEXT);
		return new Box(0, 0, all.w(), y);
	}

	/** A small brass sign in the middle of the top edge. Returns the box below. */
	private Box sign(String text, Box in) {
		if (text.isEmpty()) return in;
		float w = Math.min(in.w() - 4 * u, c.width(text, 4 * u) + 10 * u);
		c.panel("plaque", new Box(in.middleX() - w / 2, in.y() + 1.5f * u, w, 7.5f * u), .25f, 2 * u, CARD);
		c.text(text, in.middleX(), in.y() + 3.4f * u, 4 * u, w - 6 * u, GOLD, TEXT);
		return new Box(in.x(), in.y() + 9.5f * u, in.w(), in.h() - 9.5f * u);
	}

	private void curtain(int color) {
		c.tiles("curtain", all, 48, color, BACK);
		c.tiles("valance", new Box(0, 0, all.w(), Math.min(all.h() * .3f, 16 * u)), 24 * u, color, DEEP);
	}

	/** The time that is left, as a line that gets shorter, and how many have voted. */
	private void countdown(float y) {
		float w = all.w() - 12 * u, full = s.end() > s.start() ? Math.clamp(left / (s.end() - s.start()), 0, 1) : 0;
		c.fill(6 * u, y, w, 1.6f * u, 0xff140d18, CARD);
		c.fill(6 * u, y, w * full, 1.6f * u, left < 200 ? 0xffe0705a : 0xfff6d27a, THING);
		c.textLeft(s.done() + " of " + s.of() + (s.of() == 1 ? " has voted" : " have voted"), 6 * u, y + 2.8f * u, 3.6f * u, w * .6f, CREAM, TEXT);
		c.textRight((int) Math.ceil(left / 20) + " s", 6 * u + w, y + 2.8f * u, 3.6f * u, w * .3f, left < 200 ? AMBER : SOFT, TEXT);
	}

	// ---- the pictures ----

	private void still() {
		c.image("backdrop", all, BACK);
		if (s.thing().isEmpty()) { c.block(s.big(), all.inset(7 * u), 22 * u, 4, GOLD, TEXT); return; }
		thing(ribbon(s.big(), ""), 1);
	}

	private void title() {
		curtain(-1);
		float rise = 1 - come(4, 14);
		Box b = new Box(all.w() * .08f, all.h() * .24f - rise * 6 * u, all.w() * .84f, all.h() * .62f);
		c.panel("plaque", b, .25f, 5 * u, CARD);
		float x = b.middleX(), most = b.w() - 14 * u;
		c.text(s.top(), x, b.y() + 5.5f * u, 4.4f * u, most, SOFT, TEXT);
		c.block(s.big(), new Box(b.x() + 7 * u, b.y() + 11 * u, b.w() - 14 * u, b.h() - (s.small().isEmpty() ? 16 : 22) * u), 15 * u, 3, GOLD, TEXT);
		c.text(s.small(), x, b.bottom() - 9.5f * u, 4.4f * u, most, CREAM, TEXT);
	}

	private void candidate() {
		c.image("backdrop", all, BACK);
		Box in = ribbon(s.big(), s.small());
		thing(sign(s.top(), in), .85f + .15f * come(0, 10));
		disc(s.done() + "/" + s.of(), all.w() - 9 * u, 9 * u, 6 * u);
	}

	private void disc(String text, float x, float y, float r) {
		c.image("disc", x - r, y - r, 2 * r, 2 * r, 0, 0, 1, 1, -1, FRONT);
		c.text(text, x, y - r * .42f, r * .95f, r * 1.5f, INK, TEXT);
	}

	private void vote() {
		c.image("backdrop", all, BACK);
		sign(s.top() + ": " + s.big().toLowerCase(Locale.ROOT), all);
		Box in = new Box(4 * u, 11 * u, all.w() - 8 * u, all.h() - 22 * u);
		List<Box> cards = Layout.cards(s.rows().size(), in, 1.12f, 2 * u, 40 * u);
		for (int i = 0; i < cards.size(); i++) {
			Box b = cards.get(i);
			float k = b.h() / 24, pic = Math.min(b.w() - 4 * k, b.h() - 9.6f * k);
			c.panel("card", b, .2f, 2.4f * k, CARD);
			c.item(i, b.middleX(), b.y() + 1.8f * k + pic / 2, pic, THING);
			c.block(s.rows().get(i).left(), new Box(b.x() + 1.6f * k, b.bottom() - 7.6f * k, b.w() - 3.2f * k, 6 * k), 3.6f * k, 2, CREAM, TEXT);
			disc("" + (i + 1), b.x() + 3.2f * k, b.y() + 3.2f * k, 3 * k);
		}
		countdown(all.h() - 9.5f * u);
	}

	private void rate() {
		c.image("spot", all, BACK);
		Box in = new Box(0, 0, all.w(), all.h() - 30 * u);
		float head = Math.min(in.h() * .72f, all.w() * .3f), x = all.w() * .2f;
		c.item(-1, x, in.middleY() + 1.5f * u, head, THING);
		float tx = x + head * .6f, w = all.w() - tx - 5 * u;
		c.textLeft(s.top(), tx, in.middleY() - 11 * u, 5 * u, w, SOFT, TEXT);
		c.textLeft(s.big(), tx, in.middleY() - 4 * u, 10 * u, w, GOLD, TEXT);
		if (!s.small().isEmpty()) c.textLeft("\"" + s.small() + "\"", tx, in.middleY() + 7.5f * u, 4.5f * u, w, CREAM, TEXT);
		List<Box> cards = Layout.cards(10, new Box(5 * u, all.h() - 29 * u, all.w() - 10 * u, 17 * u), .72f, 1.2f * u, 15 * u);
		for (int i = 0; i < 10; i++) {
			// They hop one after the other, like cards that wait to be lifted.
			float hop = Math.max(0, sin(age * .18 - i * .55)) * 1.2f * u;
			paper(cards.get(i), "" + (i + 1), hop, 0);
		}
		countdown(all.h() - 9.5f * u);
	}

	/** A jury card with a number on it. */
	private void paper(Box b, String number, float up, float degrees) {
		c.tilted(b.middleX(), b.middleY() - up, degrees, () -> {
			c.panel("paper", new Box(b.x(), b.y() - up, b.w(), b.h()), .2f, b.w() * .18f, CARD);
			c.text(number, b.middleX() + b.h() * .02f, b.y() - up + b.h() * .24f, b.h() * .58f, b.w() * .82f, INK, TEXT);
		});
	}

	/** How much of the time of this picture is over, 0 to 1. */
	private float passed() { return s.end() > s.start() ? Math.clamp(age / (s.end() - s.start()), 0, 1) : 0; }
	/** Where the envelope lies. The same place in both pictures, so that it seems to be one. */
	private Box envelope(Box in) { float w = Math.min(all.w() * .6f, (in.h() - 5 * u) * 1.45f), h = w / 1.5f; return new Box(all.middleX() - w / 2, in.middleY() + u - h / 2, w, h); }

	private void drum() {
		curtain(0xffa08c9c);
		float full = passed();
		Box e = envelope(sign(s.top(), ribbon(s.big(), s.small())));
		// It trembles more and more with the drum.
		float shake = .4f + 2.4f * full * full, x = e.middleX() + sin(age * 2.3) * shake * .35f * u, y = e.middleY() + sin(age * 3.1) * shake * .2f * u;
		c.tilted(x, y, sin(age * 1.9) * shake, () -> c.image("envelope", new Box(x - e.w() / 2, y - e.h() / 2, e.w(), e.h()), CARD));
	}

	/** The flap folds up, light falls out, and a card with a star comes up. Whose name is on it the next picture says. */
	private void open() {
		curtain(0xffa08c9c);
		Box in = sign(s.top(), ribbon(s.big(), s.small())), was = envelope(in);
		float t = passed(), move = ease(t / .3f), flap = Math.clamp((t - .06f) / .34f, 0, 1), rise = ease((t - .32f) / .5f), fly = Math.clamp(t / .5f, 0, 1);
		// It sinks and gets smaller, because above it there must be room for the card. 64 pixels are the envelope, the card comes 46 out of it.
		float px = was.h() / 64, small = Math.min(px, (in.h() - 3 * u) / 106);
		px += (small - px) * move;
		float w = 96 * px, h = 64 * px, y = was.y() + (in.bottom() - 2 * u - 64 * small - was.y()) * move, fold = (float) Math.cos(flap * Math.PI), high = Math.abs(fold) * 40 * px;
		Box e = new Box(all.middleX() - w / 2, y, w, h);
		c.image("pocket", e, CARD);
		if (fold < 0) c.image("flap_in", e.x(), y - high, w, high, 0, 0, 1, 1, -1, CARD);
		if (rise > 0) {
			// The part of the card that is still inside ends above the lower edge.
			float cw = 74 * px, top = y + (5 - rise * 46) * px, seen = Math.min(78 * px, y + 61 * px - top), ch = 58 * px, r = 80 * px * rise;
			// Not higher than the sign, or the light would lie on it.
			float over = Math.max(0, in.y() - (top + ch * .4f - r));
			c.image("glow", e.middleX() - r, top + ch * .4f - r + over, 2 * r, 2 * r - over, 0, over / (2 * r), 1, 1, 0xf0ffffff, THING);
			c.image("letter", e.middleX() - cw / 2, top, cw, seen, 0, 0, 1, seen / (78 * px), -1, FRONT);
		}
		c.image("front", e, TEXT);
		if (fold > 0) c.image("flap_out", e.x(), y, w, high, 0, 0, 1, 1, -1, TEXT + 1);
		// The two halves of the seal fly off.
		float size = 12 * px;
		if (fly < 1) for (int half = 0; half < 2; half++) {
			int side = half * 2 - 1, from = half;
			float sx = e.middleX() + side * (6 + fly * 40) * px, sy = y + (36 - sin(fly * Math.PI) * 16 + fly * fly * 30) * px;
			c.tilted(sx, sy, side * fly * 200, () -> c.image("seal", sx - size / 2, sy - size * 7 / 6, size, size * 7 / 3, from * .5f, 0, from * .5f + .5f, 1, -1, TEXT + 2));
		}
	}
	/** 0 to 1, slow at both ends. */
	private static float ease(float t) { t = Math.clamp(t, 0, 1); return t * t * (3 - 2 * t); }

	private void winner() {
		c.image("spot", all, BACK);
		c.spun("rays", all, age * .012f, -1, DEEP);
		Box in = ribbon(s.big(), s.small());
		in = sign(s.top(), in);
		thing(in, .4f + .6f * come(0, 9) + .02f * sin(age * .15));
		confetti(in.w(), in.bottom());
		// The light from the envelope, for a blink.
		if (age < 8) c.fill(0, 0, all.w(), all.h(), (int) (250 * (1 - age / 8)) << 24 | 0xfff6da, TEXT + 1);
	}

	/** Paper that rains down for the first seconds. The same pieces for everybody. */
	private void confetti(float w, float h) {
		if (age > 240) return;
		for (int i = 0; i < 46; i++) {
			int r = i * 0x9e3779b1 ^ i * 0x85ebca6b >>> 7;
			float x0 = Math.floorMod(r, 1000) / 1000f, wait = Math.floorMod(r >> 10, 60), speed = .55f + Math.floorMod(r >> 5, 100) / 160f;
			float y = (age - wait) * speed * u - 2 * u;
			if (y < 0 || y > h - 2 * u) continue;
			float turn = sin(age * .25 + i), size = 1.5f * u;
			c.fill(Math.clamp(x0 * w + sin(age * .06 + i) * 4 * u, 0, w - size), y, size, Math.max(.3f * u, Math.abs(turn) * size), CONFETTI[i % CONFETTI.length], FRONT);
		}
	}

	private void sing() {
		c.image("spot", all, BACK);
		Box in = sign(s.top(), ribbon(s.big(), s.small().isEmpty() ? "" : "\"" + s.small() + "\""));
		float size = Math.min(in.w() * .5f, in.h() * .8f);
		c.item(-1, in.middleX(), in.middleY() + sin(age * .2) * .8f * u, size, THING);
		// Notes that rise on both sides, as long as somebody sings.
		for (int i = 0; i < 8; i++) {
			float t = (age * .011f + i * .37f) % 1, side = i % 2 == 0 ? -1 : 1, x = in.middleX() + side * (size * .62f + (i / 2 * 5.5f + sin(age * .07 + i * 2) * 2) * u), y = in.bottom() - t * in.h() * .95f, n = (5 + i % 3) * u;
			if (x < n / 2 || x > all.w() - n / 2 || y - n < in.y()) continue;
			c.image("notes", x - n / 2, y - n, n, n, i % 4 / 4f, 0, (i % 4 + 1) / 4f, 1, -1, CARD);
		}
	}

	private void score() {
		curtain(-1);
		Box in = sign(s.top(), all);
		float r = Math.min(all.w() * .16f, all.h() * .19f);
		// The singer beside the coin with their points.
		float x = all.middleX() + (s.thing().isEmpty() ? 0 : r * 1.15f), mid = in.y() + 1.5f * u + r;
		c.item(-1, all.middleX() - r * 1.15f, mid, r * 1.7f, THING);
		c.image("disc", x - r, mid - r, 2 * r, 2 * r, 0, 0, 1, 1, -1, CARD);
		c.text(s.big(), x, mid - r * .45f, r * .95f, r * 1.4f, INK, TEXT);
		float y = in.y() + 3 * u + 2 * r;
		c.text(s.small(), all.middleX(), y, 4.5f * u, all.w() - 10 * u, CREAM, TEXT);
		List<Box> cards = Layout.cards(s.rows().size(), new Box(5 * u, y + 7 * u, all.w() - 10 * u, all.h() - y - 11 * u), .72f, 2 * u, 22 * u);
		for (int i = 0; i < cards.size(); i++) {
			float in1 = come(6 + i * 5, 8);
			if (in1 <= 0) continue;
			paper(cards.get(i), s.rows().get(i).left(), -(1 - in1) * 8 * u, (i % 3 - 1) * 3.5f);
		}
	}

	private void table() {
		c.image("backdrop", all, BACK);
		sign(s.top(), all);
		c.text(s.big(), all.middleX(), 11 * u, 6.5f * u, all.w() - 10 * u, GOLD, TEXT);
		float foot = s.small().isEmpty() ? 3 * u : 9 * u, top = 20 * u;
		c.text(s.small(), all.middleX(), all.h() - 7.5f * u, 4.4f * u, all.w() - 10 * u, SOFT, TEXT);
		int n = s.rows().size();
		if (n == 0) return;
		float each = Math.min(11 * u, (all.h() - top - foot) / n), w = Math.min(all.w() - 10 * u, 110 * u), x = all.middleX() - w / 2, k = each / 11;
		top += (all.h() - top - foot - each * n) / 2;
		for (int i = 0; i < n; i++) {
			Slide.Row r = s.rows().get(i);
			float y = top + i * each, slide = (1 - come(i * 3, 10)) * w * .3f;
			Box b = new Box(x + slide, y + .5f * k, w - slide, each - k);
			c.panel(r.gold() ? "row_gold" : "card", b, .2f, 2.2f * k, CARD);
			float tx = b.x() + 3 * k;
			if (!r.thing().isEmpty()) { c.item(i, tx + 4 * k, b.middleY(), 7.5f * k, THING); tx += 10 * k; }
			float right = c.textRight(r.right(), b.right() - 3.5f * k, b.middleY() - 2.3f * k, 5 * k, b.w() * .5f, r.gold() ? INK : GOLD, TEXT);
			c.textLeft(r.left(), tx, b.middleY() - 2.3f * k, 5 * k, b.right() - tx - right - 6 * k, r.gold() ? INK : CREAM, TEXT);
		}
	}
}
