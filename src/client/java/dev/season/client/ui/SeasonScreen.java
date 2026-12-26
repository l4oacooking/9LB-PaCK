package dev.season.client.ui;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;

/**
 * What every menu shares. Put widgets into {@link #build()} and drawing into {@link #draw}, both inside the area {@link #cx}, {@link #cy}, {@link #cw}, {@link #ch}.
 * When a new state arrives, change your fields and call {@link #refresh()}. The world stays visible behind it and the game goes on.
 */
public abstract class SeasonScreen extends Screen {
	/** The area for the content: left, top, width, height. */
	protected int cx, cy, cw, ch;
	protected int px, py, pw, ph;
	private String message = "";
	private boolean bad;
	private long until;

	protected SeasonScreen(String title) { super(Component.literal(title)); }

	/** Works out where the frame and the content go. */
	protected abstract void place();
	protected abstract void frame(GuiGraphics g, int mouseX, int mouseY);
	/** Adds the widgets. Runs again after every change of size and every {@link #refresh()}. */
	protected abstract void build();
	/** Draws on top of the frame, below the widgets. */
	protected abstract void draw(GuiGraphics g, int mouseX, int mouseY, float partial);

	@Override protected final void init() { place(); build(); }
	/** Builds the widgets again. Text that is being typed gets lost, so keep it in a field and put it back. */
	protected final void refresh() { if (width > 0) rebuildWidgets(); }

	protected Btn button(int x, int y, int w, int h, String label, Runnable action) { return addRenderableWidget(new Btn(x, y, w, h, label, Btn.Kind.QUIET, action)); }
	protected Btn mainButton(int x, int y, int w, int h, String label, Runnable action) { return addRenderableWidget(new Btn(x, y, w, h, label, Btn.Kind.MAIN, action)); }
	protected Btn dangerButton(int x, int y, int w, int h, String label, Runnable action) { return addRenderableWidget(new Btn(x, y, w, h, label, Btn.Kind.DANGER, action)); }
	protected Field field(int x, int y, int w, int h, String hint, int most) { return addRenderableWidget(new Field(x, y, w, h, hint, most)); }
	protected Field numberField(int x, int y, int w, int h, String hint) { return addRenderableWidget(Field.number(x, y, w, h, hint)); }
	protected <T> Rows<T> rows(int x, int y, int w, int h, int row, Rows.Painter<T> painter, Consumer<T> click) { return addRenderableWidget(new Rows<>(x, y, w, h, row, painter, click)); }

	/** Tabs across the top of the content. Returns the height they take; start the rest below it. */
	protected int tabs(int chosen, java.util.function.IntConsumer choose, String... names) {
		int w = (cw - (names.length - 1) * 2) / names.length;
		for (int i = 0; i < names.length; i++) {
			int n = i;
			button(cx + i * (w + 2), cy, w, 15, names[i], () -> choose.accept(n)).on = i == chosen;
		}
		return 19;
	}

	/** At the top, over the title, for a few seconds: what worked, or why not. Never over the buttons, so the mistake can be corrected at once. */
	public final void say(String text, boolean bad) { message = text; this.bad = bad; until = Util.getMillis() + 5000 + 40L * Math.max(0, text.length() - 40); }

	@Override public final void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		frame(g, mouseX, mouseY);
		draw(g, mouseX, mouseY, partial);
		super.render(g, mouseX, mouseY, partial);
		over(g, mouseX, mouseY);
		if (Util.getMillis() < until) {
			List<FormattedCharSequence> lines = font.split(FormattedText.of(message), cw - 12);
			int w = 12, h = 5 + lines.size() * 10, y = Math.max(2, cy - 21);
			for (FormattedCharSequence l : lines) w = Math.max(w, font.width(l) + 12);
			int x = cx + (cw - w) / 2;
			g.nextStratum();
			Theme.chip(g, x - 1, y - 1, w + 2, h + 2, bad ? Theme.RED : Theme.GREEN);
			Theme.chip(g, x, y, w, h, bad ? 0xff5c2219 : 0xff2f4a22);
			for (int i = 0; i < lines.size(); i++) g.drawString(font, lines.get(i), cx + (cw - font.width(lines.get(i))) / 2, y + 4 + i * 10, Theme.TEXT, false);
		}
	}

	/** Draws above the widgets: tooltips and the like. */
	protected void over(GuiGraphics g, int mouseX, int mouseY) {}

	@Override public boolean isPauseScreen() { return false; }
	/** Dims the world a little instead of blurring it. */
	@Override public boolean isInGameUi() { return true; }
}
