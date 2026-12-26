package dev.season.client.museum;

import dev.season.api.Apps;
import dev.season.api.Money;
import dev.season.client.ClientNet;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Theme;
import dev.season.museum.Exhibit;
import dev.season.museum.Kinds;
import dev.season.museum.Museum;
import dev.season.museum.MuseumNet;
import dev.season.museum.StandBlock;
import dev.season.museum.StandEntity;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/** What stands on a pedestal, in a case or in a frame, and its story. Empty stands say what is still missing. */
final class StandScreen extends PanelScreen implements Watching {
	private static final int BOX = 74;
	private final BlockPos pos;
	private final List<Exhibit> ideas = new ArrayList<>();
	private ItemStack shown = ItemStack.EMPTY;
	private boolean told, mine;

	StandScreen(BlockPos pos, StandBlock.Look look) { super(Character.toUpperCase(look.title.charAt(0)) + look.title.substring(1), 272, 168); this.pos = pos; }

	@Override public void added() { super.added(); if (!told) { told = true; ClientNet.send(new Apps.Looking(MuseumNet.APP)); } }
	@Override public void removed() { super.removed(); told = false; ClientNet.send(new Apps.Looking("")); }
	@Override public void changed() {
		if (!ideas.isEmpty()) return;
		// A few missing things, cheap ones more often, others every time.
		List<Exhibit> missing = new ArrayList<>(Kinds.all().stream().filter(e -> !Live.FINDS.containsKey(e.id()) && e.pay() <= 200).toList());
		Collections.shuffle(missing, new Random());
		ideas.addAll(missing.subList(0, Math.min(7, missing.size())));
	}

	private StandEntity stand() { return minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof StandEntity be ? be : null; }

	@Override public void tick() {
		super.tick();
		StandEntity be = stand();
		if (be == null || !minecraft.player.isAlive() || !minecraft.player.isWithinBlockInteractionRange(pos, 4)) { onClose(); return; }
		if (be.item() != shown || be.mine(minecraft.player) != mine) refresh();
	}

	private void act(MuseumNet.Act act) { MuseumNet.Do what = new MuseumNet.Do(act, pos); if (act == MuseumNet.Act.TURN) ClientNet.send(what); else Live.send(what); }

	@Override protected void build() {
		StandEntity be = stand();
		if (be == null) return;
		shown = be.item();
		mine = be.mine(minecraft.player);
		if (shown.isEmpty()) return;
		int y = cy + ch - 20, w = (cw - 8) / 3;
		button(cx + cw - w, y, w, 20, "Turn it", () -> act(MuseumNet.Act.TURN));
		if (shown.is(Museum.TREASURE_MAP)) mainButton(cx + cw - 2 * w - 4, y, w, 20, "Unfold it", () -> act(MuseumNet.Act.READ));
		if (mine) button(cx, y, w, 20, "Take it back", () -> act(MuseumNet.Act.TAKE));
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		StandEntity be = stand();
		if (be == null) return;
		StandEntity.Plate plate = be.plate();
		int x = cx + BOX + 12, w = cw - BOX - 12;
		Live.picture(g, "showcase", cx, cy + 2, BOX, BOX);
		if (be.item().isEmpty()) {
			if (!plate.kind().isEmpty()) { Live.item(g, plate.kind(), cx + 21, cy + 21, 2); g.fill(cx + 19, cy + 19, cx + 55, cy + 55, 0xd0140e0a); }
			Theme.text(g, "Nothing on it", x, cy + 4, w, Theme.TEXT);
			Theme.paragraph(g, "Take something into your hand and right-click here. The first one of its kind in this world brings money.", x, cy + 17, w, Theme.DIM);
			if (!plate.kind().isEmpty()) {
				String who = name(plate.kind()) + (plate.first() ? ", found by " : ", shown by ") + plate.who(), day = plate.first() ? ", day " + plate.day() : "";
				Live.plate(g, font.width(who + day) <= cw - 14 ? who + day : who, cx, cy + BOX + 7, cw);
			}
			else if (!ideas.isEmpty()) Theme.text(g, "Still missing in the museum:", cx, cy + BOX + 9, cw, Theme.FAINT);
			if (plate.kind().isEmpty()) for (int i = 0; i < ideas.size() && (i + 1) * 23 < cw; i++) { Live.picture(g, "niche", cx + i * 23, cy + BOX + 21, 20, 20); g.renderFakeItem(Live.stack(ideas.get(i)), cx + i * 23 + 2, cy + BOX + 23); }
			return;
		}
		Live.item(g, be.item(), cx + 13, cy + 12, 3);
		Exhibit e = Kinds.of(be.item(), minecraft.level.registryAccess());
		int y = cy + 4;
		Theme.text(g, e == null ? name(be.item()) : be.item().getCustomName() != null ? name(be.item()) : Live.name(e), x, y, w, Theme.BRASS_LIGHT);
		if (e != null) { int used = Theme.text(g, e.rank().title, x, y + 12, w, Live.color(e.rank())); Theme.text(g, ", " + e.wing().title, x + used, y + 12, w - used, Theme.DIM); }
		else Theme.text(g, "Not in the museum's catalogue", x, y + 12, w, Theme.DIM);
		MuseumNet.Entry first = e == null ? null : Live.FINDS.get(e.id());
		String story = plate.first() ? "The first one of this world. The museum paid " + Money.text(plate.pay()) + " for it."
			: first != null ? "The first one of this world was found by " + (first.who().equals(Live.me()) ? "you" : Live.name(first.who())) + " on day " + first.day() + "."
			: e == null ? "It brings no money, but everybody can look at it." : Live.state != null ? "Nobody was paid for one yet: this stand is too far from the museum's desk, or there is none." : "";
		Theme.paragraph(g, story, x, y + 28, w, Theme.TEXT);
		Live.plate(g, plate.line(), cx, cy + BOX + 7, cw);
	}

	private static String name(ItemStack s) { return Kinds.name(s); }

	@Override protected void over(GuiGraphics g, int mouseX, int mouseY) {
		StandEntity be = stand();
		if (be == null) return;
		if (!be.item().isEmpty()) { if (mouseX >= cx && mouseX < cx + BOX && mouseY >= cy + 2 && mouseY < cy + 2 + BOX) g.setTooltipForNextFrame(font, be.item(), mouseX, mouseY); return; }
		if (!be.plate().kind().isEmpty()) return;
		int i = (mouseX - cx) / 23;
		if (mouseX >= cx && mouseY >= cy + BOX + 21 && mouseY < cy + BOX + 41 && i < ideas.size() && (i + 1) * 23 < cw && (mouseX - cx) % 23 < 20)
			g.setTooltipForNextFrame(net.minecraft.network.chat.Component.literal(Live.name(ideas.get(i)) + ": " + Money.text(ideas.get(i).pay())), mouseX, mouseY);
	}
}
