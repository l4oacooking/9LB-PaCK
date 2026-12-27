package dev.season.client.phone;

import dev.season.Season;
import dev.season.client.phone.mixin.ContainerPlace;
import dev.season.client.ui.Theme;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/** The phone's own place: beside the hotbar, across from the shield, and above the shield in the inventory. It is only a picture, so it takes no slot and cannot be lost. */
public final class PhoneSlot {
	private static final Identifier LEFT = Identifier.withDefaultNamespace("hud/hotbar_offhand_left"), RIGHT = Identifier.withDefaultNamespace("hud/hotbar_offhand_right"), SLOT = Identifier.withDefaultNamespace("container/slot");
	private static final ItemStack PHONE = new ItemStack(Season.PHONE);

	private PhoneSlot() {}

	public static void init(KeyMapping key) {
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, Season.id("phone"), (g, delta) -> hud(g, key));
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof InventoryScreen && screen instanceof ContainerPlace place && mc.player != null && !mc.player.hasInfiniteMaterials() && here()) Screens.getButtons(screen).add(new Place(place, key));
		});
	}

	/** Only where the server has this mod, too. */
	private static boolean here() { return Minecraft.getInstance().getConnection() != null && ClientPlayNetworking.getSendable().stream().anyMatch(id -> id.getNamespace().equals(Season.ID)); }

	private static void hud(GuiGraphics g, KeyMapping key) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.gameMode == null || mc.options.hideGui || mc.gameMode.getPlayerMode() == GameType.SPECTATOR || !here()) return;
		boolean right = mc.player.getMainArm() == HumanoidArm.RIGHT;
		// The bar that shows how soon one can hit again may be there, too.
		int beside = 91 + (mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR ? 20 : 0), mid = g.guiWidth() / 2, y = g.guiHeight() - 23;
		g.blitSprite(RenderPipelines.GUI_TEXTURED, right ? RIGHT : LEFT, right ? mid + beside : mid - beside - 29, y, 29, 24);
		phone(g, right ? mid + beside + 10 : mid - beside - 26, y + 4, key);
	}

	/** The phone, its key, and how much waits in the apps. */
	private static void phone(GuiGraphics g, int x, int y, KeyMapping key) {
		String name = key.isUnbound() ? "" : key.getTranslatedKeyMessage().getString();
		g.renderItem(PHONE, x, y);
		g.renderItemDecorations(Theme.font(), PHONE, x, y, name.length() > 2 ? "" : name);
		int n = PhoneApps.all().stream().mapToInt(a -> a.badge().getAsInt()).sum();
		if (n <= 0) return;
		String s = n > 9 ? "9+" : "" + n;
		int w = Math.max(9, Theme.font().width(s) + 4);
		Theme.chip(g, x - 2, y - 3, w, 11, 0xffc8412f);
		g.drawString(Theme.font(), s, x - 2 + (w - Theme.font().width(s) + 1) / 2, y - 1, 0xffffffff, false);
	}

	/** In the inventory. A click puts the window away and opens the phone. */
	private static final class Place extends AbstractWidget {
		private final ContainerPlace window;
		private final KeyMapping key;

		Place(ContainerPlace window, KeyMapping key) {
			super(0, 0, 18, 18, Component.literal("Phone"));
			this.window = window;
			this.key = key;
			setTooltip(Tooltip.create(Component.literal(key.isUnbound() ? "Open your phone" : "Open your phone (" + key.getTranslatedKeyMessage().getString() + ")")));
			move();
		}

		private void move() { setPosition(window.season$left() + 76, window.season$top() + 43); }
		@Override public boolean isMouseOver(double mx, double my) { move(); return super.isMouseOver(mx, my); }

		@Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
			move();
			g.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT, getX(), getY(), 18, 18);
			if (isHovered()) g.fill(getX() + 1, getY() + 1, getX() + 17, getY() + 17, 0x80ffffff);
			phone(g, getX() + 1, getY() + 1, key);
		}

		@Override public void onClick(MouseButtonEvent e, boolean twice) {
			Minecraft mc = Minecraft.getInstance();
			// Tells the server as well, so that what hangs on the mouse goes back into the pockets.
			if (mc.player != null) mc.player.closeContainer();
			HomeScreen.open();
		}

		@Override protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
	}
}
