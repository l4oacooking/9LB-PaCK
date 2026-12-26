package dev.season.client.events;

import dev.season.api.Clock;
import dev.season.client.ClientNet;
import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Btn;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.events.Bearing;
import dev.season.events.Events;
import dev.season.events.Issue;
import dev.season.events.Paper;
import dev.season.events.Piece;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** The app "News": the newspaper, what is going on right now, and photos for the next paper. */
final class NewsScreen extends AppScreen {
	private static final int PAPER = 0, NOW = 1, PHOTOS = 2;
	/** Without it there is nothing to take photos with. */
	private static final boolean CAMERA = FabricLoader.getInstance().isModLoaded("groovebox");

	/** What each surprise is about. */
	private record Info(String kind, String art, String title, String text) {}
	private static final List<Info> INFOS = List.of(
		new Info("crash", "crash", "Treasure from the sky", "A light comes down 300 to 800 blocks away. Stand beside the crate for 45 seconds, alone, and its lock opens."),
		new Info("cart", "cart", "The money cart", "Block its way, knock three times, then carry the bags to a bank counter where people live. No chest takes them."),
		new Info("fishing", "fish", "The fishing hour", "The bank has ice for 64 fish each. Right-click a counter with them: triple price. $1,000 for the biggest."),
		new Info("moon", "moon", "Night of the full moon", "More monsters than usual. The ones with a purse in the hand drop it. Right-click a purse to open it."));

	private int page;
	private double scroll, listScroll;
	private PaperView view;
	private Rows<Object> list;
	private Btn compass;
	/** Which of the photos in the pockets is looked at. */
	private int photo;

	NewsScreen() { super("news", "News"); }

	@Override protected boolean wide() { return true; }

	private Events.Sheet sheet() { return Current.sheet == null ? Current.NO_SHEET : Current.sheet; }

	/** A newspaper has arrived. */
	void changed() { view = null; scroll = 0; refresh(); }
	/** Something has changed about what is going on. */
	void news() { if (page == NOW) { fill(); label(); } }

	private void tab(int i, int w, String name, int p) { button(cx + i * (w + 2), cy, w, 15, name, () -> { page = p; refresh(); }).on = page == p; }

	@Override protected void build() {
		if (view != null) scroll = view.scroll();
		if (list != null) listScroll = list.scroll();
		view = null;
		list = null;
		compass = null;
		Events.Sheet s = sheet();
		int tabs = CAMERA ? 3 : 2, w = Math.min(86, (cw - 98) / tabs - 2), top = cy + 19, h = ch - 19;
		tab(0, w, "The paper", PAPER);
		tab(1, w, "Right now", NOW);
		if (CAMERA) tab(2, w, "Photos", PHOTOS);
		switch (page) {
			case NOW -> {
				int desk = s.editor() ? 18 : 0;
				compass = button(cx + cw - 84, cy, 84, 15, "", () -> { Current.hidden = !Current.hidden; label(); });
				// High enough for the longest text in a window of this size.
				int lines = INFOS.stream().mapToInt(i -> lines(i.text, cw - 62).size()).max().orElse(2);
				list = rows(cx, top + 66, cw, h - 66 - desk, Math.max(31, 14 + lines * 9), this::row, null);
				fill();
				list.scroll(listScroll);
				label();
				if (desk > 0) {
					String[] what = {"crash", "cart", "fishing", "moon", "print", "stop"}, names = {"Crate", "Cart", "Fish", "Moon", "Print", "Stop"};
					int from = 56, b = (cw - from - 10) / 6;
					for (int i = 0; i < 6; i++) { String k = what[i]; button(cx + from + i * (b + 2), cy + ch - 15, b, 15, names[i], () -> ClientNet.send(new Events.Desk(k))); }
				}
			}
			case PHOTOS -> {
				List<Integer> mine = photos();
				photo = Math.clamp(photo, 0, Math.max(0, mine.size() - 1));
				if (mine.isEmpty()) return;
				int side = frame(h), x = cx + side + 10, room = cw - side - 10;
				if (mine.size() > 1) {
					button(cx, top + h - 15, 17, 15, "<", () -> { photo--; refresh(); }).active = photo > 0;
					button(cx + side - 17, top + h - 15, 17, 15, ">", () -> { photo++; refresh(); }).active = photo < mine.size() - 1;
				}
				mainButton(x, top + h - 36, Math.min(room, 150), 17, "Print it", () -> { List<Integer> now = photos(); if (photo < now.size()) ClientNet.send(new Events.Photo(now.get(photo))); }).active = !s.photo();
			}
			default -> {
				if (s.numbers().size() > 1) {
					int i = s.numbers().indexOf(number());
					button(cx + cw - 94, cy, 17, 15, "<", () -> turn(i + 1)).active = i + 1 < s.numbers().size();
					button(cx + cw - 17, cy, 17, 15, ">", () -> turn(i - 1)).active = i > 0;
				}
				if (s.issue().isPresent()) { view = addRenderableWidget(new PaperView(cx, top, cw, h)); view.set(s.issue().get().page(), scroll); }
			}
		}
	}

	private int number() { return sheet().issue().map(Issue::number).orElse(0); }
	private void turn(int i) { List<Integer> n = sheet().numbers(); if (i >= 0 && i < n.size()) ClientNet.send(new Events.Turn(n.get(i))); }
	private void label() { if (compass != null) { compass.visible = Current.now.place(); compass.label(Current.hidden ? "Show compass" : "Hide compass"); } }
	private void fill() { if (list == null) return; List<Object> all = new ArrayList<>(Current.now.ranks()); all.addAll(INFOS); list.set(all); }
	private List<FormattedCharSequence> lines(String text, int w) { return font.split(FormattedText.of(text), w); }

	@Override public boolean keyPressed(KeyEvent e) { return view != null && view.key(e) || super.keyPressed(e); }

	@Override protected void draw(GuiGraphics g, int mx, int my, float partial) {
		int top = cy + 19, h = ch - 19;
		if (page == NOW) now(g, top);
		else if (page == PHOTOS) photos(g, top, h);
		else if (view == null) empty(g, top, h);
		else if (sheet().numbers().size() > 1) Theme.textCenter(g, "No. " + number(), cx + cw - 47, cy + 4, 58, Theme.TEXT);
	}

	/** Nothing printed yet: a page with only the name on it. */
	private void empty(GuiGraphics g, int top, int h) {
		Press.sheet(g, cx, top, cw, h, 0);
		Press press = new Press();
		press.g = g;
		press.title(cx + (cw - Paper.TITLE_W) / 2, top + 10);
		g.fill(cx + 9, top + 48, cx + cw - 9, top + 50, Paper.INK);
		if (Current.sheet == null) return;
		int n = sheet().stories();
		center(press, Paper.Type.HEAD, n == 0 ? "NOTHING HAS HAPPENED YET" : n == 1 ? "ONE STORY IS WAITING" : n + " STORIES ARE WAITING", top + 62, Paper.INK);
		int y = top + 82;
		for (String line : new String[] {"A new paper comes out every 2 game days.", n == 0 ? "Find a diamond, fall off a tower, win a race," : "The printer is still looking for the letter E.", n == 0 ? "sleep in the wrong bed. We write about all of it." : "It will not be long now."}) { center(press, Paper.Type.BODY, line, y, Paper.SOFT); y += 11; }
	}

	private void center(Press press, Paper.Type type, String s, int y, int color) { press.text(type, s, cx + (cw - press.width(type, s)) / 2, y, color); }

	// ---- photos ----

	/** The slots with a photo in them. */
	private List<Integer> photos() {
		List<Integer> out = new ArrayList<>();
		LocalPlayer p = minecraft.player;
		if (p != null) for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (Piece.photo(p.getInventory().getItem(i))) out.add(i);
		return out;
	}

	/** How wide the plate with the photo is. */
	private int frame(int h) { return Math.min(cw / 2, (h - 20) * 13 / 16 + 6); }

	private void photos(GuiGraphics g, int top, int h) {
		List<Integer> mine = photos();
		if (mine.isEmpty()) {
			int w = Math.min(150, cw - 40), x = cx + (cw - w) / 2, y = top + Math.max(4, (h - 128) / 2);
			Press.cutting(g, "press", x, y, w, 78);
			Theme.textCenter(g, "There is no photo in your pockets.", cx + cw / 2, y + 88, cw - 8, Theme.TEXT);
			Theme.textCenter(g, "Take one with the polaroid camera,", cx + cw / 2, y + 101, cw - 8, Theme.DIM);
			Theme.textCenter(g, "then we print it in the next paper.", cx + cw / 2, y + 111, cw - 8, Theme.DIM);
			return;
		}
		int side = frame(h), size = Math.min(h - 24, (side - 6) * 16 / 13), x = cx + side + 10, room = cw - side - 10;
		ItemStack s = minecraft.player.getInventory().getItem(mine.get(Math.min(photo, mine.size() - 1)));
		Theme.card(g, cx, top, side, h - 18, false);
		CrateRenderer.still(g, s, cx + (side - size) / 2, top + (h - 18 - size) / 2, size);
		if (mine.size() > 1) Theme.textCenter(g, Math.min(photo + 1, mine.size()) + " of " + mine.size(), cx + side / 2, top + h - 11, side - 40, Theme.DIM);
		String name = s.getHoverName().getString();
		int y = top + 4;
		Theme.text(g, "A photo for the paper", x, y, room, Theme.BRASS_LIGHT);
		if (!name.equals(s.getItem().getName().getString())) y += 13 + Theme.paragraph(g, "\"" + name + "\"", x, y + 13, room, Theme.TEXT);
		else y += 13;
		Theme.paragraph(g, sheet().photo() ? "One of yours is waiting for the next paper already. One per reader and paper, or it would be an album." : "It will be in the next paper for everybody to see. The photo stays yours.", x, y + 3, room, Theme.DIM);
	}

	// ---- right now ----

	private void now(GuiGraphics g, int top) {
		Events.Now now = Current.now;
		Info info = INFOS.stream().filter(i -> i.kind.equals(now.kind())).findFirst().orElse(null);
		Theme.card(g, cx, top, cw, 62, false);
		Press.cutting(g, info == null ? "village" : info.art, cx + 4, top + 4, 92, 54);
		int x = cx + 102, w = cw - 108, y = top + 6;
		if (sheet().editor()) Theme.text(g, "Start now", cx + 2, cy + ch - 11, 52, Theme.FAINT);
		if (info == null) {
			Theme.text(g, "All quiet", x, y, w, Theme.TEXT);
			Theme.paragraph(g, "Every 3 to 5 game days something happens, while two or more of you play. Your phone will tell you.", x, y + 12, w, Theme.DIM);
			return;
		}
		Theme.text(g, info.title, x, y, w, Theme.BRASS_LIGHT);
		int more = Theme.paragraph(g, now.line(), x, y + 12, w, Theme.TEXT);
		float falls = Current.falls(0);
		String where = where(now);
		if (!where.isEmpty() && more <= 20) Theme.text(g, where, x, top + 38, w, Theme.DIM);
		Theme.text(g, falls > 0 ? "It lands in " + Clock.text((long) falls) : Clock.text(Current.left()) + " left", x, top + 49, w, Theme.AMBER);
	}

	/** "420 blocks north-east". */
	static String where(Events.Now now) {
		LocalPlayer p = Minecraft.getInstance().player;
		if (!now.place() || p == null) return "";
		if (p.level().dimension() != Level.OVERWORLD) return "Somewhere in the overworld";
		double x = now.at().getX() + .5, z = now.at().getZ() + .5;
		long far = Math.round(Math.hypot(x - p.getX(), z - p.getZ()));
		return far < 6 ? "Right here" : (now.exact() ? "" : "About ") + (now.exact() ? far : Math.round(far / 10.0) * 10) + " blocks " + Bearing.name(p.getX(), p.getZ(), x, z);
	}

	private void row(GuiGraphics g, Object o, int x, int y, int w, int h, boolean hot) {
		if (o instanceof Events.Rank r) {
			int place = Current.now.ranks().indexOf(r) + 1, m = y + h / 2;
			Theme.big(g, "" + place, x + 8, m - 6, 1.6f, place == 1 ? Theme.BRASS_LIGHT : Theme.FAINT);
			Press.face(g, r.who(), x + 26, m - 9, 19);
			Theme.text(g, r.name(), x + 52, m - 9, w - 60, Theme.TEXT);
			Theme.text(g, r.value(), x + 52, m + 2, w - 60, place == 1 ? Theme.AMBER : Theme.DIM);
			return;
		}
		Info i = (Info) o;
		Press.cutting(g, i.art, x + 2, y + 2, 46, h - 4);
		Theme.text(g, i.title, x + 53, y + 3, w - 56, Theme.BRASS_LIGHT);
		int at = y + 14;
		for (FormattedCharSequence line : lines(i.text, w - 56)) { if (at + 8 > y + h) break; g.drawString(font, line, x + 53, at, Theme.DIM, false); at += 9; }
	}
}
