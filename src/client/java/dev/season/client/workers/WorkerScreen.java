package dev.season.client.workers;

import dev.season.Season;
import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.client.ClientNet;
import dev.season.client.ui.Btn;
import dev.season.client.ui.PanelScreen;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.workers.Box;
import dev.season.workers.Cloth;
import dev.season.workers.Face;
import dev.season.workers.Goods;
import dev.season.workers.Haggle;
import dev.season.workers.Mood;
import dev.season.workers.Pace;
import dev.season.workers.Talk;
import dev.season.workers.Talk.Hole;
import dev.season.workers.Talk.Kind;
import dev.season.workers.Talk.Status;
import dev.season.workers.Talk.View;
import dev.season.workers.Talk.What;
import dev.season.workers.Talk.Wish;
import dev.season.workers.Trade;
import dev.season.workers.Worker;
import dev.season.workers.Workers;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** Talking to a worker: who they are on the left, what they say and what they would do for how much on the right. */
final class WorkerScreen extends PanelScreen {
	private static final Identifier BACKDROP = gui("backdrop"), DIG = gui("dig"), FETCH = gui("fetch");
	private static final int BACK_W = 96, BACK_H = 146;
	private static final int BUBBLE = 38, FOOT = 60;

	private View v;
	/** What was clicked last. The price on the screen counts only if the server answered to exactly this. */
	private Wish wish = Wish.NONE;
	private Goods.Group group = Goods.Group.WOOD;
	private final Worker body;
	private String line = "";
	private long lineSince;
	private boolean sure;
	private final List<Btn> groups = new ArrayList<>();

	private WorkerScreen(View v) {
		super(v.name() + ", " + v.trade().title, 384, 236);
		body = Workers.WORKER.create(Minecraft.getInstance().level, EntitySpawnReason.LOAD);
		take(v);
	}

	private static Identifier gui(String name) { return Season.id("textures/gui/workers/" + name + ".png"); }

	/** A new state from the server. It opens the menu only when the player has just clicked on somebody. */
	static void show(View v) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.screen instanceof WorkerScreen s && s.with(v.worker())) { s.take(v); s.refresh(); }
		else if (v.open() && mc.level != null && (mc.screen == null || mc.screen instanceof WorkerScreen)) mc.setScreen(new WorkerScreen(v));
		else if (v.open()) ClientNet.send(new Talk.Do(v.worker(), What.BYE));
	}

	boolean with(UUID worker) { return v.worker().equals(worker); }

	private void take(View next) {
		boolean other = v == null || v.status() != next.status();
		v = next;
		if (other) { wish = Wish.NONE; sure = false; }
		if (!v.line().equals(line)) { line = v.line(); lineSince = Util.getMillis(); }
		if (body == null) return;
		body.trade(v.trade());
		body.looks(Face.of(v.worker(), v.name()));
		body.wears(Cloth.of(v.worker()));
		body.mood(v.mood());
		body.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(v.trade().tool))));
	}

	@Override public void removed() { super.removed(); ClientNet.send(new Talk.Do(v.worker(), What.BYE)); }

	private void ask(Wish next) { wish = next; ClientNet.send(new Talk.Ask(v.worker(), wish)); refresh(); }
	private void act(What what) { ClientNet.send(new Talk.Do(v.worker(), what)); }
	/** Whether the numbers belong to what is chosen right now. */
	private boolean fits() { return v.wish().equals(wish); }
	private boolean priced() { return fits() && v.price() > 0 && v.problem().isEmpty(); }

	// ---- where things are ----

	private int lw() { return cw >= 320 ? BACK_W : 74; }
	private int rx() { return cx + lw() + 9; }
	private int rw() { return cw - lw() - 9; }
	private int top() { return cy + BUBBLE + 5; }
	private int foot() { return cy + ch - FOOT; }
	private int perRow() { return Math.max(1, rw() / 18); }

	@Override protected void build() {
		groups.clear();
		int x = rx(), w = rw(), y = top(), bottom = cy + ch;
		switch (v.status()) {
			case FREE -> { if (wish.kind() == Kind.DIG) dig(x, y, w); else if (wish.kind() == Kind.GOODS) goods(x, y, w); else home(x, y, w); }
			case DIGGING -> dangerButton(x, bottom - 17, w, 17, sure ? "Really stop? The rest is paid back" : "Stop digging", () -> { if (sure) act(What.STOP); else { sure = true; refresh(); } });
			case FETCHING, OTHER, REFUSES -> { travel(x, bottom - 35, w); button(x, bottom - 17, w, 17, v.status() == Status.REFUSES ? "Walk away slowly" : "See you later", this::onClose); }
		}
	}

	/** Come with me, stay here, go back: what this player can tell them right now. If they cannot come along and there is a reason for it, the button is there but dark. */
	private List<What> ways() {
		List<What> all = new ArrayList<>();
		if (v.come() || v.status() == Status.FREE && !v.tie().isEmpty() && !v.stay() && !v.back()) all.add(What.COME);
		if (v.stay()) all.add(What.STAY);
		if (v.back()) all.add(What.BACK);
		return all;
	}
	/** Where these buttons begin on the first page. */
	private int bottom() { return cy + ch - (ways().isEmpty() ? 0 : 18); }

	private void travel(int x, int y, int w) {
		List<What> all = ways();
		// The way back has the longest name.
		int first = all.size() == 1 ? w : w * 2 / 5;
		for (int i = 0; i < all.size(); i++) {
			What k = all.get(i);
			button(i == 0 ? x : x + first + 2, y, i == 0 ? first : w - first - 2, 16, k == What.COME ? "Come with me" : k == What.STAY ? "Stay here" : "Go back to your village", () -> act(k)).active = k != What.COME || v.come();
		}
	}

	private void home(int x, int y, int w) {
		travel(x, cy + ch - 16, w);
		int bottom = bottom() - (v.stick() || v.tie().isEmpty() ? 0 : 22), row = (bottom - 20 - y - 2) / 2;
		Rows<Kind> cards = rows(x, y, w, row * 2 + 2, row, (g, k, rx, ry, rw, rh, hot) -> {
			boolean dig = k == Kind.DIG;
			g.blit(RenderPipelines.GUI_TEXTURED, dig ? DIG : FETCH, rx + 7, ry + (rh - 32) / 2, 0, 0, 32, 32, 32, 32);
			int up = Math.max(4, (rh - 44) / 2);
			int used = Theme.text(g, dig ? "Dig a hole" : "Get things", rx + 47, ry + up, rw - 52, hot ? Theme.BRASS_LIGHT : Theme.TEXT);
			// What they like to do costs less.
			String loved = dig ? v.trade() == Trade.MINER ? "10% off" : "" : java.util.Arrays.stream(Goods.Group.values()).filter(q -> q.lovedBy == v.trade()).findFirst().map(q -> q.title + ": 10% off").orElse("");
			if (!loved.isEmpty()) Theme.textRight(g, loved, rx + rw - 6, ry + up, rw - 60 - used, Theme.GREEN);
			Theme.paragraph(g, dig ? "You mark it, I dig it. All of it goes into your chest." : "Wood, stone, food, flowers. It comes straight into your pockets.", rx + 47, ry + up + 12, rw - 52, Theme.DIM);
		}, k -> ask(new Wish(k, 0, 1, Pace.NORMAL, -1, -1)));
		cards.set(List.of(Kind.DIG, Kind.GOODS));
		if (!v.stick()) button(x, bottom - 16, w, 16, "Take a marking stick", () -> act(What.STICK));
	}

	private void dig(int x, int y, int w) {
		button(x, y, 16, 15, "<", () -> ask(Wish.NONE));
		if (!v.stick()) { mainButton(x, cy + ch - 20, w, 20, "Take the marking stick", () -> act(What.STICK)); return; }
		Hole h = v.hole().orElse(null);
		if (h == null) { mainButton(x, cy + ch - 20, w, 20, "I'll go and mark it", this::onClose); return; }
		int up = wish.up() < 0 ? h.up() : wish.up(), down = wish.down() < 0 ? h.down() : wish.down(), room = Box.LONGEST - h.h();
		steps(x, y + 18, w, down, room, n -> ask(new Wish(Kind.DIG, wish.goods(), wish.stacks(), wish.pace(), up, n)));
		steps(x, y + 33, w, up, room, n -> ask(new Wish(Kind.DIG, wish.goods(), wish.stacks(), wish.pace(), n, down)));
		offer(x, w);
	}

	/** Four buttons at the right end of a line: far down, down, up, far up. */
	private void steps(int x, int y, int w, int now, int room, java.util.function.IntConsumer set) {
		int[] by = { -10, -1, 1, 10 };
		for (int i = 0; i < 4; i++) {
			int to = Math.clamp(now + by[i], 0, now + Math.max(0, room));
			button(x + w - 106 + i * 27, y, 25, 13, (by[i] > 0 ? "+" : "") + by[i], () -> set.accept(to)).active = to != now;
		}
	}

	private void goods(int x, int y, int w) {
		button(x, y, 16, 15, "<", () -> ask(Wish.NONE));
		int each = (w - 18 - 8) / 5;
		for (Goods.Group k : Goods.Group.values()) {
			Btn b = button(x + 18 + k.ordinal() * (each + 2), y, each, 17, "", () -> { group = k; ask(new Wish(Kind.GOODS, first(k), wish.stacks(), wish.pace(), -1, -1)); });
			b.on = k == group;
			groups.add(b);
		}
		int n = wish.stacks();
		button(x + w - 48, foot() - 16, 23, 13, "-1", () -> ask(stacks(n - 1))).active = n > 1;
		button(x + w - 23, foot() - 16, 23, 13, "+1", () -> ask(stacks(n + 1))).active = n < Goods.MOST_STACKS;
		offer(x, w);
	}

	private Wish stacks(int n) { return new Wish(Kind.GOODS, wish.goods(), Math.clamp(n, 1, Goods.MOST_STACKS), wish.pace(), -1, -1); }
	private static int first(Goods.Group k) { for (int i = 0; i < Goods.ALL.size(); i++) if (Goods.ALL.get(i).group() == k) return i; return 0; }
	private static List<Integer> of(Goods.Group k) { List<Integer> all = new ArrayList<>(); for (int i = 0; i < Goods.ALL.size(); i++) if (Goods.ALL.get(i).group() == k) all.add(i); return all; }
	private static ItemStack stack(Goods g) { return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(g.id()))); }

	/** How fast, what the player says to the price, and the handshake. The same for both kinds of work. */
	private void offer(int x, int w) {
		int y = foot(), each = (w - 4) / 3;
		for (Pace p : Pace.values()) button(x + p.ordinal() * (each + 2), y, each, 15, p.title, () -> ask(new Wish(wish.kind(), wish.goods(), wish.stacks(), p, wish.up(), wish.down()))).on = p == wish.pace();
		int less = w * 36 / 100, half = w * 21 / 100;
		push(x, y + 18, less, Haggle.Move.LESS);
		push(x + less + 2, y + 18, half, Haggle.Move.HALF);
		push(x + less + half + 4, y + 18, w - less - half - 4, Haggle.Move.LAST);
		mainButton(x + w - 64, y + 38, 64, 22, "Deal!", () -> ClientNet.send(new Talk.Deal(v.worker(), wish, v.price()))).active = priced();
	}

	private void push(int x, int y, int w, Haggle.Move m) { button(x, y, w, 15, m.words, () -> ClientNet.send(new Talk.Push(v.worker(), m, wish))).active = priced() && !v.over(); }

	// ---- drawing ----

	@Override protected void draw(GuiGraphics g, int mx, int my, float partial) {
		Theme.textRight(g, Money.text(v.balance()), px + pw - 12, py + 12, 90, Theme.GREEN);
		portrait(g, mx, my);
		bubble(g);
		int x = rx(), y = top(), w = rw();
		switch (v.status()) {
			case FREE -> { if (wish.kind() == Kind.DIG) drawDig(g, x, y, w); else if (wish.kind() == Kind.GOODS) drawGoods(g, x, y, w, mx, my); else drawHome(g, x, w); }
			case DIGGING, FETCHING -> {
				boolean dig = v.status() == Status.DIGGING;
				Theme.text(g, dig ? "Digging for you" : "Getting your things", x, y + 4, w - 34, Theme.BRASS_LIGHT);
				Theme.textRight(g, Math.round(v.progress() * 100) + "%", x + w, y + 4, 34, Theme.TEXT);
				Theme.bar(g, x, y + 17, w, 8, v.progress(), Theme.BRASS);
				Theme.outline(g, x - 1, y + 16, w + 2, 10, Theme.LINE, Theme.LINE, Theme.LINE);
				int at = y + 31 + Theme.paragraph(g, v.about(), x, y + 31, w, Theme.TEXT) + 4;
				Theme.paragraph(g, dig ? "You can go away. The work goes on, and you get a message at the end." : "Go and do your own things. It comes straight into your pockets, wherever you are, and you get a message.", x, at, w, Theme.DIM);
			}
			case OTHER, REFUSES -> {
				int at = y + 6 + Theme.paragraph(g, v.about(), x, y + 6, w, Theme.TEXT) + 4;
				Theme.paragraph(g, v.status() == Status.OTHER ? "There are more of them. Every village has some people who work." : "Other villages, other people. And next time a little less pushing.", x, at, w, Theme.DIM);
			}
		}
	}

	/** Two small lines above the buttons: who they are with, or how to use the stick. */
	private void drawHome(GuiGraphics g, int x, int w) {
		if (!v.tie().isEmpty()) Theme.paragraph(g, v.tie(), x, bottom() - 20, w, Theme.DIM);
		else if (v.stick()) Theme.paragraph(g, "To talk to " + v.name() + " from anywhere, point the stick at the sky and right-click.", x, bottom() - 20, w, Theme.FAINT);
	}

	private void portrait(GuiGraphics g, int mx, int my) {
		int w = lw(), h = Math.min(ch - 50, BACK_H), x = cx, y = cy;
		Theme.outline(g, x - 1, y - 1, w + 2, h + 2, Theme.BRASS_LIGHT, Theme.BRASS, Theme.BRASS_DARK);
		g.blit(RenderPipelines.GUI_TEXTURED, BACKDROP, x, y, (BACK_W - w) / 2f, BACK_H - h, w, h, BACK_W, BACK_H);
		if (body != null) {
			body.tickCount = (int) (Util.getMillis() / 50 % 100000);
			InventoryScreen.renderEntityInInventoryFollowsMouse(g, x, y, x + w, y + h, Math.min(66, w * 3 / 4), 0.22f, mx, my, body);
		}
		int ty = y + h + 6;
		Theme.text(g, v.name(), x, ty, w, Theme.TEXT);
		Theme.text(g, v.trade().title, x, ty + 11, w, Theme.DIM);
		g.blit(RenderPipelines.GUI_TEXTURED, gui("mood_" + v.mood().look()), x, ty + 21, 0, 0, 12, 12, 12, 12);
		String mood = v.mood().words;
		Theme.text(g, font.width(mood) <= w - 15 ? mood : v.mood().look(), x + 15, ty + 23, w - 15, v.mood() == Mood.ANGRY ? Theme.RED : v.mood() == Mood.ANNOYED ? Theme.AMBER : v.mood() == Mood.HAPPY ? Theme.GREEN : Theme.DIM);
		Theme.text(g, v.deals() == 0 ? "New customer" : v.deals() == 1 ? "1 job done" : v.deals() + " jobs done", x, ty + 35, w, Theme.FAINT);
	}

	/** What they say, on paper, letter by letter. */
	private void bubble(GuiGraphics g) {
		int x = rx(), y = cy, w = rw();
		Theme.paper(g, x, y, w, BUBBLE);
		for (int i = 0; i < 6; i++) { g.fill(x - 6 + i, y + 16 - i, x - 5 + i, y + 17 + i / 2, Theme.PAPER); }
		int[] left = { (int) ((Util.getMillis() - lineSince) / 18) };
		List<FormattedCharSequence> lines = font.split(FormattedText.of(line), w - 14);
		int ty = y + Math.max(4, (BUBBLE - lines.size() * 10) / 2 + 1);
		for (FormattedCharSequence s : lines) {
			g.drawString(font, (FormattedCharSequence) sink -> s.accept((i, style, letter) -> left[0]-- <= 0 || sink.accept(i, style, letter)), x + 7, ty, Theme.INK, false);
			ty += 10;
		}
	}

	private void drawDig(GuiGraphics g, int x, int y, int w) {
		Hole h = v.hole().orElse(null);
		Theme.text(g, "Dig a hole", x + 21, y + 4, w - 21, Theme.BRASS_LIGHT);
		if (!v.stick() || h == null) {
			String[] steps = { "Take the marking stick in your hand.", "Right-click two corners of the hole. A glowing box shows it.", "Right-click a chest. No chest? Then it all lies at the edge.", "Come back, or point the stick at the sky to talk to " + v.name() + "." };
			int at = y + 21;
			for (int i = 0; i < steps.length; i++) {
				Theme.chip(g, x, at - 1, 11, 11, i == 0 && v.stick() ? Theme.BRASS_DARK : Theme.LINE);
				Theme.textCenter(g, "" + (i + 1), x + 6, at + 1, 10, Theme.BRASS_LIGHT);
				at += Theme.paragraph(g, steps[i], x + 16, at + 1, w - 16, i == 0 && v.stick() ? Theme.FAINT : Theme.TEXT) + 3;
			}
			return;
		}
		Theme.textRight(g, h.w() + " x " + h.h() + " x " + h.d(), x + w, y + 4, w - 84, Theme.TEXT);
		int down = wish.down() < 0 ? h.down() : wish.down(), up = wish.up() < 0 ? h.up() : wish.up();
		Theme.text(g, "Deeper by " + down, x, y + 21, w - 110, down > 0 ? Theme.TEXT : Theme.DIM);
		Theme.text(g, "Higher by " + up, x, y + 36, w - 110, up > 0 ? Theme.TEXT : Theme.DIM);
		int at = y + 49, room = foot() - at;
		if (h.counting() || !fits()) Theme.text(g, "Having a look at it" + ".".repeat((int) (Util.getMillis() / 400 % 4)), x, at + 5, w, Theme.DIM);
		else if (h.blocks() > 0) {
			int each = Math.max(36, w / 5), shown = Math.min(h.kinds().size(), w / each);
			for (int i = 0; i < shown; i++) {
				g.renderItem(new ItemStack(h.kinds().get(i).item()), x + i * each, at);
				Theme.text(g, few(h.kinds().get(i).count()), x + i * each + 17, at + 5, each - 18, Theme.TEXT);
			}
		} else Theme.text(g, "Nothing to dig in there", x, at + 5, w, Theme.RED);
		// Two short lines, the most important first.
		List<String> notes = new ArrayList<>();
		if (h.foreign() > 0) notes.add(few(h.foreign()) + (h.foreign() == 1 ? " stays" : " stay") + ": not your land");
		if (v.chest().isEmpty()) notes.add("No chest: it all lies at the edge");
		else if (v.chest().equals("far")) notes.add("Chest too far away: all at the edge");
		if (h.left() > 0) notes.add(few(h.left()) + (h.left() == 1 ? " stays: an ore, or full" : " stay: ores, or full of things"));
		if (notes.isEmpty()) notes.add("It all goes into your chest");
		for (int i = 0; i < notes.size() && 18 + (i + 1) * 9 <= room; i++) Theme.text(g, notes.get(i), x, at + 19 + i * 9, w, i == 0 && h.foreign() > 0 ? Theme.AMBER : Theme.DIM);
		drawOffer(g, x, w);
	}

	private void drawGoods(GuiGraphics g, int x, int y, int w, int mx, int my) {
		List<Integer> all = of(group);
		for (int i = 0; i < all.size(); i++) {
			int gx = x + i % perRow() * 18, gy = y + 19 + i / perRow() * 18;
			boolean on = all.get(i) == wish.goods(), hot = mx >= gx && mx < gx + 18 && my >= gy && my < gy + 18;
			Theme.chip(g, gx, gy, 17, 17, on ? Theme.BRASS : hot ? Theme.CARD_HOT : Theme.CARD);
			if (on) g.fill(gx + 1, gy + 1, gx + 16, gy + 16, 0xff4a3823);
			g.renderItem(stack(Goods.ALL.get(all.get(i))), gx, gy);
		}
		ItemStack one = stack(Goods.ALL.get(wish.goods()));
		int n = wish.stacks();
		Theme.text(g, n + " x " + one.getMaxStackSize() + " " + one.getHoverName().getString(), x, foot() - 13, w - 52, Theme.TEXT);
		drawOffer(g, x, w);
	}

	private void drawOffer(GuiGraphics g, int x, int w) {
		int y = foot() + 37, room = w - 70;
		if (!v.problem().isEmpty() && fits()) { Theme.paragraph(g, v.problem(), x, y + 3, room, Theme.RED); return; }
		if (!priced()) { Theme.big(g, "...", x, y + 2, 1.5f, Theme.FAINT); return; }
		String price = Money.text(v.price());
		boolean poor = v.price() > v.balance();
		Theme.big(g, price, x, y + 1, 1.5f, poor ? Theme.RED : Theme.TEXT);
		int from = x + (int) (font.width(price) * 1.5f) + 6;
		if (v.full() != v.price()) {
			int fw = Theme.text(g, Money.text(v.full()), from, y + 5, x + room - from, v.full() > v.price() ? Theme.FAINT : Theme.RED);
			if (fw > 0) g.fill(from - 1, y + 8, from + fw + 1, y + 9, v.full() > v.price() ? Theme.DIM : Theme.RED);
		}
		Theme.text(g, poor ? "You have " + Money.text(v.balance()) : "takes " + Clock.text(v.ticks()), x, y + 15, room, poor ? Theme.RED : Theme.DIM);
	}

	@Override protected void over(GuiGraphics g, int mx, int my) {
		if (v.status() != Status.FREE || wish.kind() != Kind.GOODS) return;
		for (int i = 0; i < groups.size(); i++) {
			Btn b = groups.get(i);
			Goods.Group k = Goods.Group.values()[i];
			g.renderItem(stack(Goods.ALL.get(first(k))), b.getX() + (b.getWidth() - 16) / 2, b.getY());
			if (b.isHovered()) g.setTooltipForNextFrame(font, Component.literal(k.title + (k.lovedBy == v.trade() ? ", " + v.name() + "'s favourite: 10% off" : "")), mx, my);
		}
		int i = cell(mx, my);
		if (i < 0) return;
		String name = stack(Goods.ALL.get(i)).getHoverName().getString();
		g.setTooltipForNextFrame(font, Component.literal(i < v.perStack().size() ? name + ", " + Money.text(v.perStack().get(i)) + " a stack" : name), mx, my);
	}

	/** The thing under the mouse, or -1. */
	private int cell(double mx, double my) {
		if (v.status() != Status.FREE || wish.kind() != Kind.GOODS) return -1;
		int x = rx(), y = top() + 19;
		if (mx < x || my < y || mx >= x + perRow() * 18) return -1;
		List<Integer> all = of(group);
		int i = (int) ((my - y) / 18) * perRow() + (int) ((mx - x) / 18);
		return i < all.size() ? all.get(i) : -1;
	}

	@Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean twice) {
		int i = cell(e.x(), e.y());
		if (e.button() == 0 && i >= 0) {
			Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1));
			ask(new Wish(Kind.GOODS, i, wish.stacks(), wish.pace(), -1, -1));
			return true;
		}
		return super.mouseClicked(e, twice);
	}

	/** Short numbers: 940, 1.2k, 38k. */
	static String few(int n) { return n < 1000 ? "" + n : n < 10_000 ? String.format(Locale.ROOT, "%.1fk", n / 1000.0) : n / 1000 + "k"; }
}
