package dev.season.client.contests;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.season.Season;
import dev.season.client.contests.mixin.GuiGraphicsAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.gui.render.state.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix3f;
import org.joml.Vector2f;

/** A thing drawn large and sharp in a menu, with what is written on it. A slot has 16 by 16 points, far too few for a photo. */
final class LargeThing extends PictureInPictureRenderer<LargeThing.State> {
	/** The game cuts off what is nearer or further than 1000 points. */
	private static final float DEEPEST = 900;
	/** It went wrong once, so from now on the small picture of a slot has to do. */
	private static boolean broken;

	/** @param size how large the thing is, in pixels of the menu @param dx and @param dy how far its middle is from the middle of the box, so that it moves smoothly */
	record State(ItemStackRenderState thing, float size, float dx, float dy, int x0, int y0, int x1, int y1, ScreenRectangle scissorArea, ScreenRectangle bounds) implements PictureInPictureRenderState {
		@Override public float scale() { return 1; }
	}

	LargeThing(MultiBufferSource.BufferSource buffers) { super(buffers); }

	/**
	 * False if somebody else has to draw it.
	 * @param x and @param y the middle, on whatever the menu is drawn on right now @param room the box around it; while a thing grows this stays the same, so that the picture need not be made anew every time @param cut what can be seen of the menu
	 */
	static boolean draw(GuiGraphics g, ItemStack stack, float x, float y, float size, float room, ScreenRectangle cut) {
		Minecraft mc = Minecraft.getInstance();
		if (broken || stack.isEmpty() || mc.level == null || !((Object) g instanceof GuiGraphicsAccess list)) return false;
		ItemStackRenderState thing = new ItemStackRenderState();
		ScreenRenderer.resolve(mc.getItemModelResolver(), thing, stack, mc.level);
		if (thing.isEmpty()) return false;
		float k = g.pose().m00;
		Vector2f at = g.pose().transformPosition(x, y, new Vector2f());
		int side = Math.max(2, (int) Math.ceil(Math.max(size, room) * k)), x0 = Math.round(at.x - side / 2f), y0 = Math.round(at.y - side / 2f);
		ScreenRectangle bounds = PictureInPictureRenderState.getBounds(x0, y0, x0 + side, y0 + side, cut);
		if (bounds != null) list.season$contests$list().submitPicturesInPictureState(new State(thing, size * k, at.x - x0 - side / 2f, at.y - y0 - side / 2f, x0, y0, x0 + side, y0 + side, cut, bounds));
		return true;
	}

	@Override public Class<State> getRenderStateClass() { return State.class; }
	@Override protected String getTextureLabel() { return "season thing"; }
	@Override protected float getTranslateY(int height, int guiScale) { return height / 2f; }

	@Override protected void renderToTexture(State s, PoseStack stack) {
		try { render(s, stack); } catch (RuntimeException e) { broken = true; Season.LOG.warn("Contests: things cannot be drawn large in menus", e); }
	}

	private static void render(State s, PoseStack stack) {
		Minecraft mc = Minecraft.getInstance();
		boolean solid = s.thing.usesBlockLight();
		AABB box = s.thing.getModelBoundingBox();
		float k = (float) (s.size / Math.max(.05, Math.max(box.getXsize(), box.getYsize())));
		// As in a slot: y goes up, and z comes towards the one who looks.
		stack.scale(1, -1, -1);
		stack.translate(s.dx, -s.dy, 0);
		stack.scale(k, k, k);
		Matrix3f light = new Matrix3f(stack.last().normal());
		stack.scale(1, 1, (float) Math.min(1, DEEPEST / Math.max(1, box.getZsize() * k * mc.getWindow().getGuiScale())));
		stack.last().normal().set(light);
		if (!solid) stack.mulPose(Axis.YP.rotationDegrees(180));
		stack.translate(-box.getCenter().x, -box.getCenter().y, -box.getCenter().z);
		mc.gameRenderer.getLighting().setupFor(solid ? Lighting.Entry.ITEMS_3D : Lighting.Entry.ITEMS_FLAT);
		var features = mc.gameRenderer.getFeatureRenderDispatcher();
		s.thing.submit(stack, features.getSubmitNodeStorage(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
		features.renderAllFeatures();
	}
}
