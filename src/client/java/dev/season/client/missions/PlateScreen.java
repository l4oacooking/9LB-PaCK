package dev.season.client.missions;

import dev.season.api.Apps;
import dev.season.client.ClientNet;
import dev.season.client.ui.Field;
import dev.season.client.ui.PanelScreen;
import dev.season.missions.MissionsNet;
import dev.season.missions.PlateBlockEntity;

/** What the menus of the home sign and the town stone share: a name to type, and closing when the block is gone. */
abstract class PlateScreen extends PanelScreen {
	protected final PlateBlockEntity plate;
	protected Field name;
	private String typed;
	private boolean was, open, told;

	protected PlateScreen(String title, int w, int h, PlateBlockEntity plate) {
		super(title, w, h);
		this.plate = plate;
		was = plate.current();
		open = plate.open();
		typed = written();
	}

	/** What is on the plate now. */
	protected abstract String written();

	// The map tells where the town is at the moment.
	@Override public void added() { super.added(); if (!told) { told = true; ClientNet.send(new Apps.Looking("home")); } }
	@Override public void removed() { super.removed(); told = false; ClientNet.send(new Apps.Looking("")); }

	protected void nameField(int x, int y, int w, String hint) {
		name = field(x, y, w, 17, hint, MissionsNet.NAME);
		name.setValue(typed);
		name.setResponder(s -> typed = s);
	}

	protected String typed() { return typed; }
	protected void save() { ClientNet.send(new MissionsNet.Name(plate.getBlockPos(), typed)); }

	@Override public void tick() {
		super.tick();
		if (plate.isRemoved() || minecraft.player == null || !minecraft.player.isWithinBlockInteractionRange(plate.getBlockPos(), 4)) { onClose(); return; }
		if (was != plate.current() || open != plate.open()) { was = plate.current(); open = plate.open(); refresh(); }
	}
}
