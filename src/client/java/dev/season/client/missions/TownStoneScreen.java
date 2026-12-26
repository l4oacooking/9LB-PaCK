package dev.season.client.missions;

import dev.season.client.ui.Theme;
import dev.season.missions.MapView;
import dev.season.missions.PlateBlockEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;

/** Right-click on a town stone: names the town, and makes it the place where everybody without a bed wakes up. */
final class TownStoneScreen extends PlateScreen {
	private boolean sure;

	TownStoneScreen(PlateBlockEntity plate) { super("Town stone", 264, 158, plate); }

	@Override protected String written() { return plate.title(); }
	private boolean overworld() { return plate.getLevel().dimension() == Level.OVERWORLD; }

	@Override protected void build() {
		int by = cy + ch - 18;
		if (!overworld()) { button(cx, by, cw, 18, "Close", this::onClose); return; }
		if (sure && !plate.current()) {
			button(cx, by, cw / 2 - 2, 18, "Not yet", () -> { sure = false; refresh(); });
			mainButton(cx + cw / 2 + 2, by, cw - cw / 2 - 2, 18, "Yes, here", () -> { save(); sure = false; refresh(); });
			return;
		}
		nameField(cx, cy + 46, cw, "Name of your town");
		if (plate.current()) {
			button(cx, by, cw / 2 - 2, 18, "Close", this::onClose);
			mainButton(cx + cw / 2 + 2, by, cw - cw / 2 - 2, 18, "Write the name", () -> { save(); say(typed().isBlank() ? "The name is gone." : "It is on the stone.", false); });
		} else mainButton(cx, by, cw, 18, "Everybody wakes up here", () -> { sure = true; refresh(); });
	}

	private String now() {
		GlobalPos t = MissionsClient.map.town().orElse(null);
		if (t == null) return "Until now everybody without a bed wakes up where the world began.";
		String name = MissionsClient.map.townName().isEmpty() ? "the old town stone" : MissionsClient.map.townName();
		return "Until now that is at " + name + ", " + MapView.far(Math.hypot(t.pos().getX() - plate.getBlockPos().getX(), t.pos().getZ() - plate.getBlockPos().getZ())) + " from here.";
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		Theme.card(g, cx, cy, cw, 38, false);
		g.pose().pushMatrix();
		g.pose().translate(cx + 5, cy + 6);
		g.pose().scale(2, 2);
		MissionsClient.picture(g, "pin_town", 0, 0, 13, 13);
		g.pose().popMatrix();
		int x = cx + 38, w = cw - 44;
		Theme.text(g, plate.current() ? plate.title().isEmpty() ? "The town" : plate.title() : "Not in use yet", x, cy + 8, w, plate.current() ? Theme.BRASS_LIGHT : Theme.TEXT);
		Theme.text(g, plate.current() ? "Without a bed you wake up here" : "The middle of the place you have built", x, cy + 20, w, Theme.DIM);
		if (!overworld()) { Theme.paragraph(g, "People can only wake up in the Overworld. Put the stone up there.", cx + 1, cy + 48, cw - 2, Theme.AMBER); return; }
		if (sure && !plate.current()) {
			int y = cy + 46;
			y += Theme.paragraph(g, "From now on everybody without a bed will wake up at this stone, new players too. Everybody is told.", cx + 1, y, cw - 2, Theme.TEXT) + 4;
			Theme.paragraph(g, now(), cx + 1, y, cw - 2, Theme.DIM);
			return;
		}
		Theme.paragraph(g, plate.current() ? "To move the town, put up another town stone and use that one." : "Whoever dies without a bed wakes up around this stone. You can move it later.", cx + 1, cy + 69, cw - 2, Theme.DIM);
	}
}
