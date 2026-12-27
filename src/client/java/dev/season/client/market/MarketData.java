package dev.season.client.market;

import dev.season.Season;
import dev.season.api.Money;
import dev.season.client.ClientNet;
import dev.season.client.ui.Theme;
import dev.season.market.Group;
import dev.season.market.MarketNet;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** What the server has told us about the market, and small things all its menus draw. */
final class MarketData {
	/** Null until the app was opened for the first time. */
	static MarketNet.State state;
	static MarketNet.Compare compare = new MarketNet.Compare(ItemStack.EMPTY, 0, 0);
	static int offers;
	static long balance;
	private static long arrived;
	/** Licences whose page has already opened by itself, because a shop item lacks them. */
	static final java.util.Set<Group> TOLD = java.util.EnumSet.noneOf(Group.class);

	private MarketData() {}

	static void set(MarketNet.State s) { state = s; arrived = Util.getMillis(); }
	static void clear() { state = null; offers = 0; balance = 0; TOLD.clear(); compare = new MarketNet.Compare(ItemStack.EMPTY, 0, 0); }
	/** The clock of the server, counted on between messages. */
	static long now() { return state.now() + (Util.getMillis() - arrived) / 50; }
	static UUID me() { return Minecraft.getInstance().player.getUUID(); }
	static void send(MarketNet.Act act, Group g, long amount, UUID friend) { ClientNet.send(new MarketNet.Paper(act, g, amount, Optional.ofNullable(friend))); }

	/** 12.5 becomes "$12.50", 0.4 becomes "$0.40", 250 stays "$250". */
	static String cents(double dollars) { return dollars >= 100 || dollars == Math.rint(dollars) ? Money.text(Math.round(dollars)) : "$" + String.format(java.util.Locale.ROOT, "%.2f", dollars); }
	/** "3 packs left", or "3 left" where a pack is a single piece. */
	static String left(dev.season.market.Deal deal, int packs) { return packs + (deal.amount() == 1 ? " left" : packs == 1 ? " pack left" : " packs left"); }
	/** "4:07" */
	static String clock(long ticks) { long s = Math.max(0, ticks) / 20; return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60; }

	/** What makes this one special: enchantments, effects, what is inside, how worn it is. The part of its tooltip below the name. */
	static List<String> details(ItemStack stack) {
		Minecraft mc = Minecraft.getInstance();
		List<Component> all = stack.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL);
		List<String> out = new ArrayList<>();
		// After an empty line come the numbers that every such thing has.
		for (int i = 1; i < all.size() && !all.get(i).getString().isBlank(); i++) out.add(all.get(i).getString().strip());
		if (stack.isDamaged()) out.add(stack.getMaxDamage() - stack.getDamageValue() + " of " + stack.getMaxDamage() + " uses left");
		return out;
	}

	static ItemStack item(String name) { return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(name))); }

	/** An item larger than usual. {@code scale} 2 = 32 pixels. */
	static void item(GuiGraphics g, ItemStack stack, int x, int y, float scale) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		g.renderItem(stack, 0, 0);
		g.pose().popMatrix();
	}

	/** The real face while the player is here, else one of the game's own, always the same for a player. */
	static void face(GuiGraphics g, UUID who, int x, int y, int size) {
		PlayerInfo info = Minecraft.getInstance().getConnection() == null ? null : Minecraft.getInstance().getConnection().getPlayerInfo(who);
		g.fill(x - 1, y - 1, x + size + 1, y + size + 1, 0xff0d0906);
		PlayerFaceRenderer.draw(g, info != null ? info.getSkin() : DefaultPlayerSkin.get(who), x, y, size);
	}

	private static final Identifier DIAL = Season.id("textures/gui/market/dial.png"), NEEDLE = Season.id("textures/gui/market/needle.png");
	static final int DIAL_SIZE = 48;

	/** A brass compass. @param turn degrees to the right of where the player looks */
	static void compass(GuiGraphics g, int x, int y, double turn) {
		int s = DIAL_SIZE;
		g.blit(RenderPipelines.GUI_TEXTURED, DIAL, x, y, 0, 0, s, s, s, s, s, s);
		g.pose().pushMatrix();
		g.pose().translate(x + s / 2f, y + s / 2f);
		g.pose().rotate((float) Math.toRadians(turn));
		g.blit(RenderPipelines.GUI_TEXTURED, NEEDLE, -s / 2, -s / 2, 0, 0, s, s, s, s, s, s);
		g.pose().popMatrix();
	}

	/** A dark hole for an item. */
	static void slot(GuiGraphics g, int x, int y) {
		g.fill(x - 1, y - 1, x + 17, y + 17, 0xff0d0906);
		g.fill(x, y, x + 16, y + 16, 0xff1f1610);
		g.fill(x, y + 16, x + 17, y + 17, Theme.LINE);
		g.fill(x + 16, y, x + 17, y + 16, Theme.LINE);
	}
}
