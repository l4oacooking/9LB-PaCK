package dev.season.client.museum;

import dev.season.client.ui.Btn;
import dev.season.client.ui.Field;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Theme;
import dev.season.museum.Hunts;
import dev.season.museum.MuseumNet;
import dev.season.museum.TreasureMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;

/** What will stand on the treasure map: its name, a riddle, and whether it shows the way from the town. The chest stays open behind it. */
final class BuryScreen extends PanelScreen {
	/** What was typed so far. It belongs to the open chest, so going back to put something in, or another size of the window, loses nothing. */
	static final class Draft { String title = "", riddle = ""; boolean town = true; }

	private final TreasureMenu menu;
	private final String from;
	private final Draft draft;
	private MultiLineEditBox text;
	private Btn way;

	BuryScreen(TreasureMenu menu, String from, Draft draft) { super("The treasure map", 308, 218); this.menu = menu; this.from = from; this.draft = draft; }

	/** The town is in another world, so no way leads here from it. */
	private boolean cut() { return minecraft.level.getRespawnData().dimension() != minecraft.level.dimension(); }

	private int paperTop() { return cy + 24; }
	private int paperHeight() { return ch - 24 - 58; }

	@Override protected void build() {
		Field name = field(cx + 36, cy, cw - 36, 18, "A name for the map", Hunts.TITLE);
		name.setValue(draft.title);
		name.setResponder(s -> draft.title = s);
		text = addRenderableWidget(MultiLineEditBox.builder().setX(cx + 8).setY(paperTop() + 6).setTextColor(Theme.INK).setTextShadow(false).setCursorColor(Theme.INK).setShowBackground(false).setShowDecorations(false)
			.build(font, cw - 20, paperHeight() - 12, Component.literal("Riddle")));
		text.setCharacterLimit(Hunts.RIDDLE);
		text.setValue(draft.riddle);
		text.setValueListener(s -> draft.riddle = s);
		way = button(cx, cy + ch - 52, cw, 18, "", () -> { draft.town = !draft.town; update(); });
		update();
		int back = 64;
		button(cx, cy + ch - 20, back, 20, "Back", this::onClose);
		mainButton(cx + back + 6, cy + ch - 20, cw - back - 6, 20, "Lock it and draw the map", () -> Live.send(new MuseumNet.Bury(draft.title, draft.riddle, draft.town)));
		if (draft.title.isEmpty()) setInitialFocus(name);
	}

	private void update() { way.active = !cut(); way.on = draft.town && !cut(); way.label(way.on ? "The map shows the way from the town" : "The map shows only the land around it"); }

	@Override public void tick() { super.tick(); if (minecraft.player.containerMenu != menu) onClose(); }

	/** Back to the open chest, if the server has not closed it by now. */
	@Override public void onClose() { minecraft.setScreen(minecraft.player.containerMenu == menu ? new TreasureScreen(menu, minecraft.player.getInventory(), from, draft) : null); }

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		Theme.text(g, "Name", cx, cy + 5, 34, Theme.DIM);
		int w = cw, h = paperHeight();
		g.blit(RenderPipelines.GUI_TEXTURED, Sheets.sheet(w, h, 5), cx, paperTop(), 0, 0, w, h, w, h);
		// The box's own hint has a shadow, which looks wrong on paper.
		if (draft.riddle.isEmpty() && !text.isFocused()) Theme.text(g, "A riddle, a warning or nothing at all", cx + 12, paperTop() + 10, w - 24, 0xff8a7350);
		Theme.textCenter(g, way.on ? "And how far it is, in words." : way.active ? "Harder: nobody knows where to begin." : "The town is in another world.", cx + cw / 2, cy + ch - 31, cw, Theme.FAINT);
	}
}
