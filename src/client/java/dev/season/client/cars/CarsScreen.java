package dev.season.client.cars;

import dev.season.Season;
import dev.season.api.Money;
import dev.season.cars.CarsNet;
import dev.season.cars.Model;
import dev.season.client.ClientNet;
import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Btn;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/** The app "Cars": buying one, calling the tow truck, and who else may drive. */
final class CarsScreen extends AppScreen {
	static final CarsNet.State NOTHING = new CarsNet.State(0, List.of(), List.of(), "", false);
	static CarsNet.State state = NOTHING;
	private static final UUID NOBODY = new UUID(0, 0);

	private enum Page { SHOP, CAR, MINE, FRIENDS }

	private Page page = Page.SHOP;
	private Model model = Model.SILVERADO;
	private Rows<?> list;
	private Btn act;
	/** The wish that is on its way, so that two clicks do not buy two cars. */
	private long asked;
	private UUID sure;
	private long sureAt;

	CarsScreen() { super(CarsNet.APP, "Cars"); if (!state.cars().isEmpty()) page = Page.MINE; }

	void hear(CarsNet.State s) {
		state = s;
		asked = 0;
		if (!s.say().isEmpty()) say(s.say(), s.bad());
		if (!s.bad() && page == Page.CAR && !s.say().isEmpty()) go(Page.MINE); else feed();
	}

	private void go(Page to) { page = to; sure = null; refresh(); }
	@Override protected void back() { if (page == Page.CAR) go(Page.SHOP); else super.back(); }

	private void ask(CarsNet.What what, int m, UUID which) {
		long now = Util.getMillis();
		if (now - asked < 3000) return;
		asked = now;
		ClientNet.send(new CarsNet.Ask(what.ordinal(), m, which));
	}

	private static void picture(GuiGraphics g, Model m, int x, int y, int w) {
		Identifier id = Season.id("textures/gui/cars/" + m.name().toLowerCase(Locale.ROOT) + ".png");
		int h = w / 2;
		g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0, 0, w, h, w, h);
	}

	@Override protected void build() {
		list = null; act = null;
		int bottom = cy + ch;
		if (page == Page.CAR) { act = mainButton(cx, bottom - 20, cw, 20, "", () -> ask(CarsNet.What.BUY, model.ordinal(), NOBODY)); return; }
		int top = cy + tabs(page == Page.SHOP ? 0 : page == Page.MINE ? 1 : 2, i -> go(i == 0 ? Page.SHOP : i == 1 ? Page.MINE : Page.FRIENDS), "Buy", "Mine", "Friends");
		switch (page) {
			case SHOP -> list = this.<Model>rows(cx, top, cw, bottom - top, 46, (g, m, x, y, w, h, hot) -> {
				picture(g, m, x + 2, y + 2, 84);
				Theme.paragraph(g, m.label, x + 90, y + 6, w - 94, Theme.TEXT);
				Theme.text(g, Money.text(Model.PRICE), x + 90, y + 33, w - 94, state.money() >= Model.PRICE ? Theme.GREEN : Theme.DIM);
			}, m -> { model = m; go(Page.CAR); });
			case MINE -> {
				Rows<CarsNet.Mine> r = rows(cx, top, cw, bottom - top - 24, 46, (g, c, x, y, w, h, hot) -> {
					picture(g, Model.of(c.model()), x + 2, y + 2, 84);
					Theme.paragraph(g, Model.of(c.model()).label, x + 90, y + 4, w - 94, Theme.TEXT);
					Theme.text(g, c.where(), x + 90, y + 25, w - 94, Theme.DIM);
					boolean again = c.id().equals(sure) && Util.getMillis() - sureAt < 5000;
					Theme.text(g, again ? "Click again: " + Money.text(Model.TOW) : "Tow it here", x + 90, y + 35, w - 94, again ? Theme.AMBER : Theme.BLUE);
				}, c -> {
					long now = Util.getMillis();
					if (c.id().equals(sure) && now - sureAt < 5000) { if (now - sureAt > 300) { sure = null; ask(CarsNet.What.TOW, 0, c.id()); } } else { sure = c.id(); sureAt = now; }
				});
				r.empty = "You have no car yet. Every car costs " + Money.text(Model.PRICE) + ".";
				list = r;
			}
			default -> {
				Rows<CarsNet.Friend> r = rows(cx, top, cw, bottom - top - 24, 21, (g, f, x, y, w, h, hot) -> {
					Theme.text(g, f.name(), x + 7, y + 7, w - 74, Theme.TEXT);
					Theme.textRight(g, f.allowed() ? "may drive" : "no key", x + w - 7, y + 7, 62, f.allowed() ? Theme.GREEN : Theme.FAINT);
				}, f -> ask(f.allowed() ? CarsNet.What.FORBID : CarsNet.What.ALLOW, 0, f.id()));
				r.empty = "Nobody else is here.";
				list = r;
			}
		}
		feed();
	}

	@SuppressWarnings("unchecked") private void feed() {
		if (list == null) return;
		if (page == Page.SHOP) ((Rows<Model>) list).set(List.of(Model.values()));
		if (page == Page.MINE) ((Rows<CarsNet.Mine>) list).set(state.cars());
		if (page == Page.FRIENDS) ((Rows<CarsNet.Friend>) list).set(state.friends());
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		int low = cy + ch - 20;
		switch (page) {
			case CAR -> {
				Theme.card(g, cx, cy, cw, cw / 2 + 4, false);
				picture(g, model, cx + 2, cy + 2, cw - 4);
				int y = cy + cw / 2 + 11;
				y += Theme.paragraph(g, model.label, cx + 2, y, cw - 4, Theme.TEXT) + 4;
				line(g, "Top speed", Math.round(model.top * 3.6) + " km/h", y); y += 12;
				line(g, "Seats", "" + model.seats, y); y += 12;
				line(g, model.slots > 27 ? "Bed" : "Boot", model.slots + " slots", y); y += 12;
				line(g, "Gearbox", model.gears > 0 ? "manual, " + model.gears + " gears" : "automatic", y); y += 12;
				line(g, "Off the road", model.rough > .8 ? "very good" : "slow", y);
				String by = switch (model) { case ACCORD -> "roflowhale"; case MOHAVE -> "agentmooshroom5"; case HILUX -> "sebodeweb"; default -> null; };
				if (by != null) Theme.text(g, "Shape: " + by + ", CC BY 4.0", cx + 2, y + 12, cw - 4, Theme.FAINT);
				if (act != null) { boolean can = state.money() >= Model.PRICE; act.active = can && asked == 0; act.label(can ? "Buy for " + Money.text(Model.PRICE) : "You have " + Money.text(state.money()) + " of " + Money.text(Model.PRICE)); }
			}
			case MINE -> Theme.paragraph(g, "Sneak and click a car to open its " + "boot or bed.", cx + 2, low - 1, cw - 4, Theme.FAINT);
			case FRIENDS -> Theme.paragraph(g, "Whoever has a key may drive all your cars and open them.", cx + 2, low - 1, cw - 4, Theme.FAINT);
			default -> {}
		}
	}

	private void line(GuiGraphics g, String what, String how, int y) { Theme.text(g, what, cx + 2, y, 80, Theme.DIM); Theme.textRight(g, how, cx + cw - 2, y, cw - 84, Theme.TEXT); }
}
