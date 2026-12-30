package dev.season.client.arena;

import dev.season.api.Money;
import dev.season.arena.Talk;
import dev.season.client.ClientNet;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;

/** "Ben starts a tournament. Do you join?" with a minute to decide. One click for yes, one for no. */
final class JoinScreen extends PanelScreen {
	JoinScreen() { super("Tournament", 268, 228); }

	@Override protected void build() {
		int w = (cw - 4) / 2, y = cy + ch - 19;
		if (Live.call.mine() == 1) {
			button(cx, y, w, 19, "Do not play", () -> press(Talk.Click.LEAVE));
			mainButton(cx + w + 4, y, cw - w - 4, 19, "Close", this::onClose);
		} else {
			button(cx, y, w, 19, "Not now", () -> { press(Talk.Click.NOT_NOW); onClose(); });
			mainButton(cx + w + 4, y, cw - w - 4, 19, Live.call.fee() == 0 ? "Join" : "Join for " + Money.text(Live.call.fee()), () -> press(Talk.Click.JOIN));
		}
	}
	private static void press(Talk.Click what) { ClientNet.send(new Talk.Press(what)); }

	/** Over, or it has begun. */
	void changed() { if (Live.call.stage() == Talk.Stage.ASK) refresh(); else onClose(); }

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		Talk.Call c = Live.call;
		Theme.textRight(g, Live.clock(Live.callLeft()), px + pw - 12, py + 12, 40, Live.callLeft() < 200 ? Theme.AMBER : Theme.DIM);
		card(g, c, cx, cy, cw, ch - 24);
		Theme.bar(g, cx, cy + ch - 23, cw, 2, Live.callPart(), Live.callLeft() < 200 ? Theme.AMBER : Theme.BRASS);
	}

	/** The height of the line that says what happens to one's things. */
	private static final int SAFE = 11;

	/** Everything about the tournament that is about to start; also used by the app. */
	static void card(GuiGraphics g, Talk.Call c, int x, int y, int w, int h) {
		int bottom = y + h;
		y += Live.view(g, c.field(), x + 1, y + 1, w - 2, h - 23 - 24 - SAFE - 22 - Live.lines(c.rules(), w - 2) - 2);
		g.renderItem(c.icon(), x + 2, y);
		int title = Theme.text(g, c.title(), x + 23, y, w - 24, Theme.TEXT);
		if (c.cost() > 0) {
			// Two lines for three things: where it is goes beside the name.
			Theme.textRight(g, Live.where(c.field()), x + w - 1, y, w - 32 - title, Theme.FAINT);
			Theme.text(g, c.starter().isEmpty() ? Money.text(c.cost()) + " are in the pot already" : c.starter() + " put " + Money.text(c.cost()) + " into the pot", x + 23, y + 10, w - 24, Theme.BRASS_LIGHT);
		} else Theme.text(g, (c.starter().isEmpty() ? c.byItself() ? "It starts by itself. " : "" : c.starter() + " starts it. ") + Live.where(c.field()), x + 23, y + 10, w - 24, Theme.DIM);
		y += 23;
		int facts = 24, people = 22;
		int room = bottom - y - facts - SAFE - people;
		if (room >= 20) { g.enableScissor(x, y, x + w, y + room); Theme.paragraph(g, c.rules(), x + 1, y, w - 2, Theme.TEXT); g.disableScissor(); }
		y = bottom - facts - SAFE - people;
		int third = (w - 4) / 3;
		fact(g, "Fee", c.fee() == 0 ? "Free" : Money.text(c.fee()), x, y, third, Theme.TEXT);
		// What the bank adds grows with the time people play, only what people have paid is certain.
		fact(g, "To win", c.prize() == 0 ? "Glory" : (c.prize() > c.cost() + c.fee() * c.in().size() ? "Up to " : "") + Money.text(c.prize()), x + third + 2, y, third, Theme.GREEN);
		fact(g, "Items", c.own() ? "Your own" : "Same for all", x + 2 * third + 4, y, w - 2 * third - 4, Theme.TEXT);
		// What everybody asks before they press the button.
		Theme.text(g, c.here() ? "Afterwards everybody has exactly what they have now." : c.own() ? "Only copies. Your real things are safe at home." : "Your own things are kept safe at home.", x + 1, y + facts + 2, w - 2, Theme.DIM);
		y += facts + SAFE + 3;
		int need = c.min() - c.in().size(), fx = x + 1;
		for (int i = 0; i < c.in().size() && fx + 14 < x + w - 96; i++, fx += 15) Live.face(g, c.in().get(i), fx, y + 1, 12);
		Theme.textRight(g, need > 0 ? need + (need == 1 ? " more is needed" : " more are needed") : c.in().size() + (c.in().size() == 1 ? " plays" : " play"), x + w - 1, y + 3, 94, need > 0 ? Theme.AMBER : Theme.GREEN);
	}

	private static void fact(GuiGraphics g, String what, String is, int x, int y, int w, int color) {
		Theme.card(g, x, y, w, 23, false);
		Theme.text(g, what, x + 5, y + 3, w - 8, Theme.FAINT);
		Theme.text(g, is, x + 5, y + 13, w - 8, color);
	}
}
