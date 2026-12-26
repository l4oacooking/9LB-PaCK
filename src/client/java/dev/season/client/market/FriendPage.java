package dev.season.client.market;

import dev.season.client.ui.Field;
import dev.season.client.ui.Rows;
import dev.season.client.ui.Theme;
import dev.season.market.Group;
import dev.season.market.MarketNet.Act;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.FormattedText;

/** Picks the friend who gets or borrows a licence. */
final class FriendPage extends MarketPage {
	private final Group group;
	private final boolean lend;
	private Rows<UUID> friends;
	private Field price;
	private String typed = "";

	FriendPage(Group group, boolean lend) { super(lend ? "Lend it to" : "Sell it to"); this.group = group; this.lend = lend; }

	@Override protected void back() { minecraft.setScreen(new LicencePage(group)); }

	@Override protected void build() {
		int top = cy + font.split(FormattedText.of(help()), cw - 4).size() * 10 + 4;
		if (!lend) {
			price = numberField(cx, top, cw, 18, "Price in $, 0 = a present");
			price.setValue(typed);
			price.setResponder(s -> typed = s);
			top += 22;
		}
		friends = rows(cx, top, cw, cy + ch - top, 22, (g, who, x, y, w, h, hot) -> {
			MarketData.face(g, who, x + 5, y + 4, 14);
			Theme.text(g, MarketData.state.name(who), x + 26, y + 7, w - 90, Theme.TEXT);
			boolean here = minecraft.getConnection() != null && minecraft.getConnection().getPlayerInfo(who) != null;
			Theme.textRight(g, here ? "online" : "away", x + w - 6, y + 7, 60, here ? Theme.GREEN : Theme.FAINT);
		}, this::pick);
		friends.empty = "You are the only one here so far.";
		fill();
	}

	private String help() { return lend ? "Both of you may sell \"" + group.title + "\" then. You can take it back at any time." : "They get your offer for \"" + group.title + "\" and can say yes or no."; }

	private void fill() {
		if (MarketData.state == null) return;
		List<UUID> all = MarketData.state.names().keySet().stream().filter(u -> !u.equals(MarketData.me())).sorted(Comparator.comparing(MarketData.state::name, String.CASE_INSENSITIVE_ORDER)).toList();
		friends.set(all);
	}
	@Override protected void changed() { fill(); }

	private void pick(UUID who) {
		if (!lend && price.number().isEmpty()) { note("Type a price first.", true); setFocused(price); return; }
		MarketData.send(lend ? Act.LEND : Act.OFFER, group, lend ? 0 : price.number().getAsLong(), who);
		back();
	}

	@Override protected void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
		if (waiting(g)) return;
		Theme.paragraph(g, help(), cx + 2, cy, cw - 4, Theme.DIM);
	}
}
