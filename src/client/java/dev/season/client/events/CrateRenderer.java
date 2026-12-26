package dev.season.client.events;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.season.events.CrateEntity;
import dev.season.events.Events;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The crate from the sky, stuck in the ground at an angle, with a lid that swings open. */
final class CrateRenderer extends EntityRenderer<CrateEntity, CrateRenderer.State> {
	static final class State extends EntityRenderState {
		final ItemStackRenderState body = new ItemStackRenderState(), lid = new ItemStackRenderState(), dial = new ItemStackRenderState();
		float yaw, open, turned;
		/** Set for the menus: there is no crate then, only this thing. */
		ItemStackRenderState only;
	}

	private static final ItemStack BODY = Things.model("events_crate_body"), LID = Things.model("events_crate_lid"), DIAL = Things.model("events_crate_dial");
	private final Things things;

	CrateRenderer(EntityRendererProvider.Context c) {
		super(c);
		things = new Things(c);
		shadowRadius = 1;
	}

	@Override public State createRenderState() { return new State(); }

	/** A thing as large as wanted and still sharp. In its slots the game only has pictures of 16 pixels, so this goes through the window in which the inventory shows the player. */
	static void still(GuiGraphics g, ItemStack thing, int x, int y, int size) {
		Minecraft mc = Minecraft.getInstance();
		State s = new State();
		s.entityType = Events.CRATE;
		s.only = new ItemStackRenderState();
		mc.getItemModelResolver().updateForTopItem(s.only, thing, ItemDisplayContext.GUI, mc.level, mc.player, 0);
		g.submitEntityRenderState(s, size, new Vector3f(), new Quaternionf(), null, x, y, x + size, y + size);
	}

	@Override public void extractRenderState(CrateEntity e, State s, float partial) {
		super.extractRenderState(e, s, partial);
		s.yaw = e.getYRot();
		float t = Mth.lerp(partial, e.lidBefore, e.lid);
		// Swings past the end and back.
		s.open = t <= 0 ? 0 : (float) (1 + 2.2 * Math.pow(t - 1, 3) + 1.2 * Math.pow(t - 1, 2));
		s.turned = e.lock() * 6.5f + (e.lock() > 0 && !e.rivals() && !e.open() ? Mth.sin(s.ageInTicks * .9f) * .03f : 0);
		things.set(s.body, BODY, e);
		things.set(s.lid, LID, e);
		things.set(s.dial, DIAL, e);
	}

	@Override public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		if (s.only != null) {
			Minecraft.getInstance().gameRenderer.getLighting().setupFor(s.only.usesBlockLight() ? Lighting.Entry.ITEMS_3D : Lighting.Entry.ITEMS_FLAT);
			pose.pushPose();
			pose.scale(1, -1, -1);
			s.only.submit(pose, out, s.lightCoords, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
			return;
		}
		pose.pushPose();
		pose.mulPose(Axis.YP.rotationDegrees(-s.yaw));
		pose.mulPose(Axis.ZP.rotationDegrees(6));
		pose.mulPose(Axis.XP.rotationDegrees(-5));
		// The models have their ground at y = 0 and their middle at 8, 8; a little of the crate is in the earth.
		pose.translate(0, 6 / 16.0, 0);
		s.body.submit(pose, out, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor);
		pose.pushPose();
		pose.translate(0, (14 - 8) / 16.0, -13 / 16.0);
		pose.mulPose(Axis.XP.rotationDegrees(-112 * s.open));
		pose.translate(0, -(14 - 8) / 16.0, 13 / 16.0);
		s.lid.submit(pose, out, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor);
		pose.popPose();
		if (s.open <= 0) {
			pose.pushPose();
			pose.translate(0, (10.5 - 8) / 16.0, 0);
			pose.mulPose(Axis.ZP.rotation(s.turned));
			pose.translate(0, -(10.5 - 8) / 16.0, 0);
			s.dial.submit(pose, out, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor);
			pose.popPose();
		}
		pose.popPose();
		super.submit(s, pose, out, camera);
	}
}
