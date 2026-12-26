package dev.season.client.market;

import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Theme;
import dev.season.market.MarketNet;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Util;

/** A page of the Market app. The state may arrive or change at any time. */
abstract class MarketPage extends AppScreen {
	private String asked = "", note = "";
	private boolean noteBad;
	private long noteUntil;

	protected MarketPage(String title) { super(MarketNet.APP, title); }

	/** A new state is there. Text that is being typed must survive this. */
	protected void changed() { refresh(); }

	/** What came of a click. It is shown in the title for a few seconds, because the main button is at the bottom. */
	void note(String text, boolean bad) { note = text; noteBad = bad; noteUntil = Util.getMillis() + 5000; }

	@Override protected void over(GuiGraphics g, int mouseX, int mouseY) {
		if (Util.getMillis() >= noteUntil) return;
		int x = px + 30, w = pw - 40;
		Theme.chip(g, x, py + 9, w, 18, noteBad ? 0xff5c2219 : 0xff2f4a22);
		Theme.textCenter(g, note, x + w / 2, py + 14, w - 8, Theme.TEXT);
	}

	protected boolean waiting(GuiGraphics g) {
		if (MarketData.state != null) return false;
		Theme.textCenter(g, "One moment ...", cx + cw / 2, cy + ch / 2 - 4, cw, Theme.DIM);
		return true;
	}

	/** A button that asks once more before it does something. @return the height it takes */
	protected int sure(int y, String name, String question, boolean danger, Runnable action) {
		if (asked.equals(name)) {
			int no = Math.min(44, cw / 4);
			// Back to the first question at once, so a second click cannot do it twice.
			Runnable yes = () -> { asked = ""; action.run(); refresh(); };
			if (danger) dangerButton(cx, y, cw - no - 2, 18, question, yes); else mainButton(cx, y, cw - no - 2, 18, question, yes);
			button(cx + cw - no, y, no, 18, "No", () -> { asked = ""; refresh(); });
		} else {
			Runnable ask = () -> { asked = name; refresh(); };
			if (danger) button(cx, y, cw, 18, name, ask); else mainButton(cx, y, cw, 18, name, ask);
		}
		return 21;
	}
}
