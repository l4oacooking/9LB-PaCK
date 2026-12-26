package dev.season.client.missions;

import dev.season.api.Homes;
import dev.season.client.ClientNet;
import dev.season.client.ui.Theme;
import dev.season.missions.MissionsNet;
import dev.season.missions.PlateBlockEntity;
import net.minecraft.client.gui.GuiGraphics;

/** Right-click on a home sign: whose home it is, what they call it, and how far it reaches. */
final class HomeSignScreen extends PlateScreen {
	HomeSignScreen(PlateBlockEntity plate) { super("Home sign", 264, 198, plate); }

	@Override protected String written() { return plate.line(); }
	private boolean mine() { return plate.current() && minecraft.player.getUUID().equals(plate.owner()); }

	@Override protected void build() {
		name = null;
		if (mine()) {
			nameField(cx, cy + 54, cw - 62, "Name of the house, if it has one");
			mainButton(cx + cw - 58, cy + 54, 58, 17, "Write it", () -> { save(); say(typed().isBlank() ? "The name is gone." : "It is on the sign.", false); });
		}
		if (mine()) button(cx, cy + ch - 39, cw, 18, "Friends may live on my land: " + (plate.open() ? "yes" : "no"), () -> ClientNet.send(new MissionsNet.Open(plate.getBlockPos(), !plate.open()))).on = plate.open();
		if (plate.current()) button(cx, cy + ch - 18, cw / 2 - 2, 18, "Show the border", () -> { Edge.show(plate.getLevel(), plate.getBlockPos()); onClose(); });
		button(plate.current() ? cx + cw / 2 + 2 : cx, cy + ch - 18, plate.current() ? cw - cw / 2 - 2 : cw, 18, "Close", this::onClose);
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		// The brass plate, large.
		int h = 44;
		Theme.chip(g, cx, cy, cw, h, 0xff5a3a14);
		Theme.chip(g, cx + 1, cy + 1, cw - 2, h - 2, plate.current() ? Theme.BRASS : Theme.BRASS_DARK);
		g.fill(cx + 2, cy + 1, cx + cw - 2, cy + 2, Theme.BRASS_LIGHT);
		Theme.outline(g, cx + 4, cy + 4, cw - 8, h - 8, 0x60503008, 0x50503008, 0x60ffe9b0);
		for (int i = 0; i < 4; i++) { int x = i % 2 == 0 ? cx + 7 : cx + cw - 10, y = i < 2 ? cy + 7 : cy + h - 10; Theme.chip(g, x, y, 3, 3, 0xff6b4d1b); g.fill(x, y + 1, x + 3, y + 2, 0xffa88238); }
		boolean known = plate.owner() != null;
		if (known) MissionsClient.face(g, plate.owner(), cx + 15, cy + 12, 20);
		int x = cx + (known ? 44 : 15), w = cw - (known ? 58 : 30);
		String title = known ? plate.title() : "Nobody lives here";
		float big = Math.min(1.6f, w / (float) Math.max(1, font.width(title)));
		Theme.text(g, !known ? "" : !plate.current() ? "Moved away" : plate.line().isEmpty() ? "Home of" : plate.line(), x, cy + 9, w, 0xff5a3d12);
		Theme.big(g, title, x, cy + 21, big, 0xff2f1d08);
		int y = cy + (mine() ? 77 : 52), n = Homes.RADIUS;
		String s = mine() ? "The " + n + " blocks to every side are your land, however high or deep, and nobody else can put up a home sign there without your yes. A new sign means that you have moved."
			: plate.current() ? "The " + n + " blocks to every side belong to this home, however high or deep. Only the owner can take the sign down."
			: known ? "Only the newest sign of a player counts, and that is somewhere else now. Anybody may take this one down." : "It was not put up by a player. Take it down and put it up at your own door.";
		Theme.paragraph(g, s, cx + 1, y, cw - 2, Theme.DIM);
	}
}
