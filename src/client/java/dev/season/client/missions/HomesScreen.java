package dev.season.client.missions;

import dev.season.api.Homes;
import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.missions.MapView;
import dev.season.missions.Missions;
import dev.season.missions.MissionsNet;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** The app "Home": who lives where, on a small paper map and in a list with distances. */
final class HomesScreen extends AppScreen {
	/** A place in the list and on the map. @param owner null = the town */
	private record Spot(UUID owner, String title, String line, boolean online, GlobalPos at) {}

	private final MapView view = new MapView();
	private int mx0, my0, mw, mh;
	private boolean fitted, dragging;
	private UUID chosen;
	private boolean town;
	private List<Spot> spots = List.of();
	private Rows<Spot> rows;

	HomesScreen() { super("home", "Home"); }

	@Override protected boolean wide() { return true; }

	/** New places from the server. The map only jumps if one of them has moved, not when somebody comes online. */
	void changed() {
		if (!places(list()).equals(places(spots))) fitted = false;
		refresh();
	}

	private static List<GlobalPos> places(List<Spot> spots) { return spots.stream().map(s -> s.at).filter(java.util.Objects::nonNull).toList(); }

	private UUID me() { return minecraft.player.getUUID(); }
	private boolean here(Spot s) { return s.at != null && s.at.dimension() == minecraft.level.dimension(); }
	private boolean picked(Spot s) { return s.owner == null ? town : s.owner.equals(chosen); }

	private static String world(GlobalPos at) { return at.dimension() == Level.NETHER ? "in the Nether" : at.dimension() == Level.END ? "in the End" : at.dimension() == Level.OVERWORLD ? "in the Overworld" : "far away"; }

	private List<Spot> list() {
		List<Spot> all = new ArrayList<>();
		MissionsClient.map.town().ifPresent(t -> all.add(new Spot(null, MissionsClient.map.townName().isEmpty() ? "The town" : MissionsClient.map.townName(), "Everybody wakes up here", true, t)));
		for (boolean mine : new boolean[] { true, false }) for (MissionsNet.Place p : MissionsClient.map.places()) if (p.owner().equals(me()) == mine) all.add(new Spot(p.owner(), p.name(), p.house(), p.online(), p.at().orElse(null)));
		return all;
	}

	@Override protected void build() {
		spots = list();
		mx0 = cx;
		my0 = cy;
		mw = Math.max(110, Math.min(cw * 47 / 100, ch + 10));
		mh = ch;
		view.size(mw, mh);
		if (!fitted) fit();
		boolean without = MissionsClient.map.places().stream().noneMatch(p -> p.owner().equals(me()) && p.at().isPresent());
		int x = cx + mw + 8, w = cw - mw - 8, below = without ? 44 : 0;
		double before = rows == null ? 0 : rows.scroll();
		rows = rows(x, cy, w, ch - below, 27, this::spot, s -> { town = s.owner == null && !town; chosen = s.owner == null || s.owner.equals(chosen) ? null : s.owner; if (here(s)) { view.x = s.at.pos().getX(); view.z = s.at.pos().getZ(); } });
		rows.set(spots);
		rows.empty = "Nobody is here yet.";
		rows.scroll(before);
		// For those without a mouse wheel.
		button(mx0 + 9, my0 + 9, 14, 14, "-", () -> view.zoom(.64, mw / 2.0, mh / 2.0));
		button(mx0 + 25, my0 + 9, 14, 14, "+", () -> view.zoom(1.5625, mw / 2.0, mh / 2.0));
	}

	private void fit() {
		List<GlobalPos> all = new ArrayList<>(spots.stream().filter(this::here).map(Spot::at).toList());
		double[] at = new double[all.size() * 2 + 2];
		for (int i = 0; i < all.size(); i++) { at[i * 2] = all.get(i).pos().getX(); at[i * 2 + 1] = all.get(i).pos().getZ(); }
		at[at.length - 2] = minecraft.player.getX();
		at[at.length - 1] = minecraft.player.getZ();
		view.fit(at, 26);
		fitted = true;
	}

	/** @param room pixels there are; if it is little, "north-east" becomes "NE" */
	private String where(Spot s, int room) {
		if (s.at == null) return "no home sign yet";
		if (!here(s)) return world(s.at);
		double dx = s.at.pos().getX() + .5 - minecraft.player.getX(), dz = s.at.pos().getZ() + .5 - minecraft.player.getZ(), far = Math.hypot(dx, dz);
		if (far < 6) return "right here";
		String all = MapView.far(far) + " " + MapView.way(dx, dz);
		return font.width(all) <= room ? all : MapView.far(far) + " " + MapView.shortWay(dx, dz);
	}

	private void spot(GuiGraphics g, Spot s, int x, int y, int w, int h, boolean hot) {
		if (picked(s)) Theme.outline(g, x, y, w, h, Theme.BRASS, Theme.BRASS_DARK, Theme.BRASS_DARK);
		if (s.owner == null) MissionsClient.picture(g, "pin_town", x + 7, y + 7, 13, 13);
		else {
			MissionsClient.face(g, s.owner, x + 6, y + 6, 15);
			if (!s.online) g.fill(x + 6, y + 6, x + 21, y + 21, 0x90000000);
		}
		int tx = x + 27, room = w - 33;
		boolean mine = s.owner != null && s.owner.equals(me());
		int used = Theme.text(g, mine ? "You" : s.title, tx, y + 5, room, s.online ? mine ? Theme.BRASS_LIGHT : Theme.TEXT : Theme.DIM);
		int left = room - used - 8;
		// The name of the house, unless hardly anything of it could be read; it is on the map, too.
		if (s.owner != null && !s.line.isEmpty() && left >= Math.min(40, font.width(s.line))) Theme.textRight(g, s.line, x + w - 6, y + 5, left, Theme.FAINT);
		Theme.text(g, where(s, room), tx, y + 15, room, s.at == null ? Theme.FAINT : Theme.DIM);
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		g.fill(mx0 + 2, my0 + 3, mx0 + mw + 1, my0 + mh + 2, 0x60000000);
		g.blit(RenderPipelines.GUI_TEXTURED, MissionsClient.picture("map"), mx0, my0, 0, 0, mw, mh, 160, 160, 160, 160);
		g.enableScissor(mx0 + 4, my0 + 4, mx0 + mw - 4, my0 + mh - 4);
		int step = view.grid(24);
		for (int b = Math.floorDiv((int) (view.x - mw / 2 / view.scale), step) * step; view.px(b) < mw; b += step) { int x = mx0 + (int) Math.round(view.px(b)); g.fill(x, my0, x + 1, my0 + mh, b == 0 ? 0x409a5a30 : 0x206a4524); }
		for (int b = Math.floorDiv((int) (view.z - mh / 2 / view.scale), step) * step; view.py(b) < mh; b += step) { int y = my0 + (int) Math.round(view.py(b)); g.fill(mx0, y, mx0 + mw, y + 1, b == 0 ? 0x409a5a30 : 0x206a4524); }
		double px = view.px(minecraft.player.getX()), py = view.py(minecraft.player.getZ());
		Spot under = null;
		for (Spot s : spots) {
			if (!here(s)) continue;
			int x = mx0 + (int) Math.round(view.px(s.at.pos().getX() + .5)), y = my0 + (int) Math.round(view.py(s.at.pos().getZ() + .5)), r = (int) Math.round((Homes.RADIUS + .5) * view.scale);
			// The territory, once it is large enough to be seen.
			if (s.owner != null && r > 7) { g.fill(x - r, y - r, x + r, y + r, 0x18a8321f); Theme.outline(g, x - r, y - r, r * 2, r * 2, 0x70a8321f, 0x70a8321f, 0x70a8321f); }
			if (picked(s)) dots(g, mx0 + px, my0 + py, x, y);
		}
		for (Spot s : spots) {
			if (!here(s)) continue;
			int x = mx0 + (int) Math.round(view.px(s.at.pos().getX() + .5)), y = my0 + (int) Math.round(view.py(s.at.pos().getZ() + .5));
			boolean mine = s.owner != null && s.owner.equals(me());
			MissionsClient.picture(g, s.owner == null ? "pin_town" : mine ? "pin_mine" : "pin_friend", x - 6, y - 7, 13, 13);
			if (Math.abs(mouseX - x) <= 7 && Math.abs(mouseY - y) <= 8) under = s;
		}
		// Where the player stands and looks.
		if (px >= 0 && py >= 0 && px < mw && py < mh) {
			g.pose().pushMatrix();
			g.pose().translate(mx0 + (float) px, my0 + (float) py);
			g.pose().rotate((float) Math.toRadians(minecraft.player.getYRot() + 180));
			g.blit(RenderPipelines.GUI_TEXTURED, MissionsClient.picture("arrow"), -5, -5, 0, 0, 11, 11, 11, 11);
			g.pose().popMatrix();
		}
		// Where homes are close together not every name has room: the chosen one comes first, then the town and the own home, as in the list. The others show theirs under the mouse.
		List<int[]> taken = new ArrayList<>();
		for (boolean first : new boolean[] { true, false }) for (Spot s : spots) {
			if (!here(s) || picked(s) != first) continue;
			int x = mx0 + (int) Math.round(view.px(s.at.pos().getX() + .5)), y = my0 + (int) Math.round(view.py(s.at.pos().getZ() + .5)) + 8;
			String name = s.owner != null && s.owner.equals(me()) ? "Your home" : s.title;
			// Names stay on the paper, also at its edge.
			int half = Math.min(70, font.width(name)) / 2 + 1, mid = Math.clamp(x, mx0 + 7 + half, Math.max(mx0 + 7 + half, mx0 + mw - 7 - half));
			if (taken.stream().anyMatch(t -> Math.abs(t[0] - mid) < t[2] + half && Math.abs(t[1] - y) < 9)) continue;
			taken.add(new int[] { mid, y, half });
			Theme.textCenter(g, name, mid, y, 70, first ? 0xffa8321f : Theme.INK);
		}
		MissionsClient.picture(g, "rose", mx0 + mw - 33, my0 + 8, 25, 25);
		// How long a piece of the grid is.
		int long1 = (int) Math.round(step * view.scale), sx = mx0 + 10, sy = my0 + mh - 12;
		g.fill(sx, sy, sx + long1, sy + 1, Theme.INK_SOFT);
		g.fill(sx, sy - 2, sx + 1, sy + 3, Theme.INK_SOFT);
		g.fill(sx + long1 - 1, sy - 2, sx + long1, sy + 3, Theme.INK_SOFT);
		// Beside the line, or above it if there is no room.
		String far = MapView.far(step);
		boolean beside = long1 + 5 + font.width(far) <= mw - 20;
		Theme.text(g, far, beside ? sx + long1 + 5 : sx, beside ? sy - 4 : sy - 11, mw - 20, Theme.INK_SOFT);
		g.disableScissor();
		hovered = under != null && mouseX >= mx0 && mouseX < mx0 + mw && mouseY >= my0 && mouseY < my0 + mh ? under : null;

		if (MissionsClient.map.places().stream().noneMatch(p -> p.owner().equals(me()) && p.at().isPresent())) {
			int x = cx + mw + 8, w = cw - mw - 8, y = cy + ch - 40;
			Theme.card(g, x, y, w, 40, false);
			g.renderFakeItem(new ItemStack(Missions.HOME_SIGN), x + 6, y + 12);
			Theme.paragraph(g, "You have no home sign yet. Put one up at your door.", x + 28, y + 5, w - 32, Theme.AMBER);
		}
	}

	private Spot hovered;

	/** A dotted way from the player to the chosen place. */
	private static void dots(GuiGraphics g, double x0, double y0, double x1, double y1) {
		double far = Math.hypot(x1 - x0, y1 - y0);
		// Never more than a few hundred dots, however close the map is.
		for (int i = 1, n = (int) Math.min(300, far / 5); i < n; i++) { int x = (int) Math.round(x0 + (x1 - x0) * i / n), y = (int) Math.round(y0 + (y1 - y0) * i / n); g.fill(x, y, x + 2, y + 1, 0xc0a8321f); }
	}

	@Override protected void over(GuiGraphics g, int mouseX, int mouseY) {
		if (hovered == null) return;
		String a = hovered.owner == null || hovered.line.isEmpty() ? hovered.title : hovered.title + ", " + hovered.line, b = where(hovered, width);
		int w = Math.min(width - 8, Math.max(font.width(a), font.width(b)) + 10), x = Math.min(mouseX + 8, width - w - 4), y = Math.max(4, mouseY - 28);
		Theme.chip(g, x, y, w, 25, Theme.BRASS_DARK);
		Theme.chip(g, x + 1, y + 1, w - 2, 23, Theme.SCREEN);
		Theme.text(g, a, x + 5, y + 4, w - 9, Theme.TEXT);
		Theme.text(g, b, x + 5, y + 14, w - 9, Theme.DIM);
	}

	private boolean onMap(double x, double y) { return x >= mx0 && x < mx0 + mw && y >= my0 && y < my0 + mh; }

	@Override public boolean mouseScrolled(double x, double y, double sideways, double up) {
		if (!onMap(x, y)) return super.mouseScrolled(x, y, sideways, up);
		view.zoom(Math.pow(1.25, up), x - mx0, y - my0);
		return true;
	}

	@Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		if (super.mouseClicked(e, twice)) return true;
		if (!onMap(e.x(), e.y())) return false;
		if (hovered != null) { town = hovered.owner == null; chosen = hovered.owner; }
		dragging = true;
		return true;
	}

	@Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (!dragging) return super.mouseDragged(e, dx, dy);
		view.drag(dx, dy);
		return true;
	}

	@Override public boolean mouseReleased(MouseButtonEvent e) { dragging = false; return super.mouseReleased(e); }
}
