package dev.season.client.contests;

import dev.season.client.ClientNet;
import dev.season.client.ui.Field;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Theme;
import dev.season.contests.Contest.Kind;
import dev.season.contests.Msg;
import dev.season.contests.StageBlockEntity;
import dev.season.contests.Words;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.GlobalPos;

/** The menu of the stage plate: its name, and what is on here. */
final class PlateScreen extends PanelScreen implements Live.Watcher {
	private final StageBlockEntity plate;
	private final GlobalPos at;
	private Field name;
	private String typed;

	PlateScreen(StageBlockEntity plate) {
		super("Stage", 250, 142);
		this.plate = plate;
		at = GlobalPos.of(plate.getLevel().dimension(), plate.getBlockPos());
		typed = plate.name();
	}

	private Msg.View on() { return Live.state.contests().stream().filter(v -> v.stage().equals(at)).findFirst().orElse(null); }
	@Override public void changed() { if (name == null || !name.isFocused()) refresh(); }

	@Override protected void build() {
		name = field(cx, cy + 12, cw - 46, 17, "Name of the stage", Words.TITLE);
		name.setValue(typed);
		name.setResponder(s -> typed = s);
		button(cx + cw - 44, cy + 12, 44, 17, "Save", this::save);
		int y = cy + ch - 20, half = (cw - 3) / 2;
		Msg.View v = on();
		if (v != null) { mainButton(cx, y, cw, 20, v.on() ? "Go to the show" : "Take part", () -> minecraft.setScreen(new ContestPage(v.id()))); return; }
		mainButton(cx, y, half, 20, "Awards day", () -> minecraft.setScreen(ContestsScreen.fresh(Kind.AWARDS, at)));
		mainButton(cx + half + 3, y, cw - half - 3, 20, "Karaoke contest", () -> minecraft.setScreen(ContestsScreen.fresh(Kind.KARAOKE, at)));
	}

	private void save() { ClientNet.send(new Msg.Block(plate.getBlockPos(), Msg.Block.What.NAME, typed)); say("Saved", false); }

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		Theme.text(g, "Name", cx + 1, cy + 1, cw - 2, Theme.DIM);
		Msg.View v = on();
		int y = cy + 36;
		if (v != null) {
			Theme.text(g, v.title(), cx + 1, y, cw - 2, Theme.BRASS_LIGHT);
			Theme.text(g, v.on() ? "The show is running. Look at the screen!" : v.hostName() + " prepares it. You can still take part.", cx + 1, y + 11, cw - 2, Theme.TEXT);
		} else Theme.paragraph(g, "Showcase screens within 64 blocks belong to this stage and show what is going on. What do you want to start here?", cx + 1, y, cw - 2, Theme.DIM);
	}

	@Override public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
		if (name != null && name.isFocused() && e.isConfirmation()) { save(); return true; }
		return super.keyPressed(e);
	}
	@Override public void tick() { super.tick(); if (plate.isRemoved() || minecraft.player == null || !minecraft.player.isWithinBlockInteractionRange(plate.getBlockPos(), 4)) onClose(); }
}
