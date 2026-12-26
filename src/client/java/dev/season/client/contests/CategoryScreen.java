package dev.season.client.contests;

import dev.season.client.ui.AppScreen;
import dev.season.client.ui.Field;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.contests.Contest.Mode;
import dev.season.contests.Contests;
import dev.season.contests.Msg;
import dev.season.contests.Words;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/** The host adds a category to an awards day that is already announced. */
final class CategoryScreen extends AppScreen implements Live.Watcher {
	private final int id;
	private String name = "";
	private boolean person;
	private Field typing;

	CategoryScreen(int id) { super(Contests.APP, "New category"); this.id = id; }

	@Override protected void back() { minecraft.setScreen(new ContestPage(id)); }
	@Override public void changed() { if (Live.get(id) == null || Live.get(id).on()) back(); else if (typing == null || !typing.isFocused()) refresh(); }

	private void add(String what, Mode mode) { Live.act(Live.get(id), Msg.Act.ADD_CATEGORY, mode.ordinal(), what); back(); }

	@Override protected void build() {
		Msg.View v = Live.get(id);
		if (v == null) return;
		typing = field(cx, cy, cw, 16, "Name, like \"Worst joke\"", Words.CATEGORY);
		typing.setValue(name);
		typing.setResponder(s -> name = s);
		int half = (cw - 2) / 2;
		button(cx, cy + 19, half, 16, "Photo or thing", () -> { person = false; refresh(); }).on = !person;
		button(cx + half + 2, cy + 19, cw - half - 2, 16, "A person", () -> { person = true; refresh(); }).on = person;
		mainButton(cx, cy + 38, cw, 17, "Add it", () -> { if (Words.clean(name, Words.CATEGORY).isEmpty()) say("Give your category a name first.", true); else add(name, person ? Mode.PERSON : Mode.THING); });
		List<ContestsScreen.Idea> left = ContestsScreen.IDEAS.stream().filter(i -> v.categories().stream().noneMatch(c -> c.name().equalsIgnoreCase(i.name()))).toList();
		Rows<ContestsScreen.Idea> rows = rows(cx, cy + 74, cw, ch - 74, 16, (g, i, x, y, w, h, hot) -> { int n = Theme.text(g, i.name(), x + 6, y + 4, w - 12, Theme.TEXT); Theme.textRight(g, i.hint(), x + w - 6, y + 4, w - n - 20, Theme.FAINT); }, i -> add(i.name(), i.mode()));
		rows.empty = "All our ideas are in already.";
		rows.set(left);
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) { Theme.text(g, "Or one of these:", cx + 1, cy + 62, cw - 2, Theme.DIM); }
}
