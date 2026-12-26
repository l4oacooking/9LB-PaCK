package dev.season.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.season.events.CartEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.animal.llama.LlamaModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LlamaRenderState;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The money cart: a wagon with turning wheels, a grumpy driver, and two llamas in front. */
final class CartRenderer extends EntityRenderer<CartEntity, CartRenderer.State> {
	static final class State extends EntityRenderState {
		final ItemStackRenderState wagon = new ItemStackRenderState(), top = new ItemStackRenderState(), door = new ItemStackRenderState(), big = new ItemStackRenderState(), small = new ItemStackRenderState(), pole = new ItemStackRenderState();
		final LlamaRenderState[] llamas = {new LlamaRenderState(), new LlamaRenderState()};
		final VillagerRenderState driver = new VillagerRenderState();
		float yaw, pitch, rolled, shake, sway;
		boolean open;
	}

	private static final ItemStack WAGON = Things.model("events_cart_wagon"), TOP = Things.model("events_cart_top"), DOOR = Things.model("events_cart_door"), BIG = Things.model("events_cart_wheel"), SMALL = Things.model("events_cart_wheel_small"), POLE = Things.model("events_cart_pole");
	private static final Identifier[] FUR = {Identifier.withDefaultNamespace("textures/entity/llama/creamy.png"), Identifier.withDefaultNamespace("textures/entity/llama/brown.png")};
	private static final Identifier TRADER = Identifier.withDefaultNamespace("textures/entity/wandering_trader.png");
	/** Half the size of the wheels, in pixels. */
	private static final double BIG_R = 10, SMALL_R = 8;

	private final Things things;
	private final LlamaModel llama, decor;
	private final VillagerModel villager;
	private final EquipmentLayerRenderer equipment;

	CartRenderer(EntityRendererProvider.Context c) {
		super(c);
		things = new Things(c);
		llama = new LlamaModel(c.bakeLayer(ModelLayers.LLAMA));
		decor = new LlamaModel(c.bakeLayer(ModelLayers.LLAMA_DECOR));
		villager = new VillagerModel(c.bakeLayer(ModelLayers.WANDERING_TRADER));
		equipment = c.getEquipmentRenderer();
		shadowRadius = 1.6f;
	}

	@Override public State createRenderState() { return new State(); }
	@Override protected AABB getBoundingBoxForCulling(CartEntity e) { return e.getBoundingBox().inflate(4.5); }

	@Override public void extractRenderState(CartEntity e, State s, float partial) {
		super.extractRenderState(e, s, partial);
		s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
		s.pitch = Mth.lerp(partial, e.xRotO, e.getXRot());
		s.rolled = Mth.lerp(partial, e.rolledBefore, e.rolled);
		float pace = Mth.lerp(partial, e.paceBefore, e.pace);
		s.sway = Mth.sin(s.ageInTicks * .35f) * pace * .9f;
		s.shake = e.knocked > 0 ? Mth.sin(s.ageInTicks * 2.6f) * e.knocked * 2.4f : 0;
		s.open = e.open();
		things.set(s.wagon, WAGON, e);
		things.set(s.top, TOP, e);
		things.set(s.door, DOOR, e);
		things.set(s.big, BIG, e);
		things.set(s.small, SMALL, e);
		things.set(s.pole, POLE, e);
		if (s.nameTag != null) s.nameTagAttachment = new Vec3(0, 3.1, 0).add(new Vec3(0, 0, .9).yRot(-s.yaw * Mth.DEG_TO_RAD));
		// The driver and the llamas look at whoever is near.
		Player p = Minecraft.getInstance().player;
		float look = 0, down = 0;
		if (p != null && p.distanceToSqr(e) < 144) {
			look = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(e.getX() - p.getX(), p.getZ() - e.getZ())) - s.yaw);
			down = (float) Math.toDegrees(Math.atan2(e.getY() + 2.6 - p.getEyeY(), Math.max(1, p.position().subtract(e.position()).horizontalDistance())));
		}
		s.driver.yRot = Mth.clamp(look, -65, 65);
		s.driver.xRot = Mth.clamp(down, -20, 35);
		s.driver.isUnhappy = e.stopped() || s.shake != 0;
		s.driver.ageInTicks = s.ageInTicks;
		s.driver.lightCoords = s.lightCoords;
		for (int i = 0; i < 2; i++) {
			LlamaRenderState l = s.llamas[i];
			l.ageInTicks = s.ageInTicks + i * 37;
			l.walkAnimationPos = s.rolled * 5 + i * 2.1f;
			l.walkAnimationSpeed = pace * .55f;
			l.yRot = Mth.clamp(look, -28, 28) * (pace < .3f ? 1 : .2f) + Mth.sin(l.ageInTicks * .05f) * 6;
			l.xRot = Mth.sin(l.ageInTicks * .07f) * 4;
			l.isTraderLlama = true;
			l.lightCoords = s.lightCoords;
			l.outlineColor = s.outlineColor;
		}
	}

	@Override public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		pose.pushPose();
		// In here +z is ahead and +x is left.
		pose.mulPose(Axis.YP.rotationDegrees(-s.yaw));
		pose.mulPose(Axis.XP.rotationDegrees(s.pitch));
		for (int side = -1; side <= 1; side += 2) {
			wheel(s, s.big, pose, out, side * 16.5, BIG_R, -15, side);
			wheel(s, s.small, pose, out, side * 16.5, SMALL_R, 14, side);
		}
		part(s, s.pole, pose, out, 8, 42);
		pose.pushPose();
		pose.mulPose(Axis.ZP.rotationDegrees(s.sway + s.shake));
		part(s, s.wagon, pose, out, 8, 0);
		part(s, s.top, pose, out, 24, 0);
		pose.pushPose();
		if (s.open) {
			// The door hangs on the left at the back.
			pose.translate(11 / 16.0, 0, -22 / 16.0);
			pose.mulPose(Axis.YP.rotationDegrees(-118));
			pose.translate(-11 / 16.0, 0, 22 / 16.0);
		}
		part(s, s.door, pose, out, 16, -10);
		pose.popPose();
		pose.pushPose();
		stand(pose, 0, 15 / 16.0, 17 / 16.0);
		out.submitModel(villager, s.driver, pose, RenderTypes.entityCutoutNoCull(TRADER), s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor, null);
		pose.popPose();
		pose.popPose();
		for (int i = 0; i < 2; i++) {
			pose.pushPose();
			stand(pose, i == 0 ? .56 : -.56, 0, 3.35);
			out.submitModel(llama, s.llamas[i], pose, RenderTypes.entityCutoutNoCull(FUR[i]), s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor, null);
			equipment.renderLayers(EquipmentClientInfo.LayerType.LLAMA_BODY, EquipmentAssets.TRADER_LLAMA, decor, s.llamas[i], ItemStack.EMPTY, pose, out, s.lightCoords, s.outlineColor);
			pose.popPose();
		}
		pose.popPose();
		super.submit(s, pose, out, camera);
	}

	/** From here on the models of living things can be drawn: they hang upside down and look back. */
	private static void stand(PoseStack pose, double x, double y, double z) {
		pose.translate(x, y, z);
		pose.mulPose(Axis.YP.rotationDegrees(180));
		pose.scale(-1, -1, 1);
		pose.translate(0, -1.501f, 0);
	}

	/** A piece of the wagon. No model may be larger than three blocks, so some were moved to fit; {@code y} and {@code z} put them back, in pixels. */
	private static void part(State s, ItemStackRenderState model, PoseStack pose, SubmitNodeCollector out, double y, double z) {
		pose.pushPose();
		pose.translate(0, y / 16, z / 16);
		model.submit(pose, out, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor);
		pose.popPose();
	}

	private static void wheel(State s, ItemStackRenderState model, PoseStack pose, SubmitNodeCollector out, double x, double r, double z, int side) {
		pose.pushPose();
		pose.translate(x / 16, r / 16, z / 16);
		pose.mulPose(Axis.XP.rotation((float) (s.rolled / (r / 16))));
		if (side < 0) pose.mulPose(Axis.YP.rotationDegrees(180));
		model.submit(pose, out, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor);
		pose.popPose();
	}
}
