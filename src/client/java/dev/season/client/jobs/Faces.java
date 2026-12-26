package dev.season.client.jobs;

import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ResolvableProfile;

/** The faces of players, also of those who are not here. */
final class Faces {
	private Faces() {}

	static Identifier skin(UUID who) {
		Minecraft mc = Minecraft.getInstance();
		PlayerInfo here = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(who);
		return (here != null ? here.getSkin() : mc.playerSkinRenderCache().getOrDefault(ResolvableProfile.createUnresolved(who)).playerSkin()).body().texturePath();
	}

	/** @param tint white = as it is */
	static void draw(GuiGraphics g, UUID who, int x, int y, int size, int tint) { PlayerFaceRenderer.draw(g, skin(who), x, y, size, true, false, tint); }
}
