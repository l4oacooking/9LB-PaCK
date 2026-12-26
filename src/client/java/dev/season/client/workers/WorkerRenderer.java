package dev.season.client.workers;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.season.Season;
import dev.season.workers.Mood;
import dev.season.workers.Trade;
import dev.season.workers.Worker;
import java.util.Map;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/** Draws workers: one skin for every trade and mood, and the miner's lamp shines in the dark. */
final class WorkerRenderer extends HumanoidMobRenderer<Worker, WorkerState, WorkerModel> {
	private static final Map<String, Identifier> SKINS = new java.util.HashMap<>();
	static { for (Trade t : Trade.values()) for (Mood m : Mood.values()) SKINS.put(t.look() + "_" + m.look(), Season.id("textures/entity/workers/" + t.look() + "_" + m.look() + ".png")); }
	private static final RenderType LAMP = RenderTypes.eyes(Season.id("textures/entity/workers/lamp.png"));

	WorkerRenderer(EntityRendererProvider.Context context) {
		super(context, new WorkerModel(context.bakeLayer(WorkerModel.LAYER)), 0.5f);
		addLayer(new EyesLayer<>(this) {
			@Override public RenderType renderType() { return LAMP; }
			@Override public void submit(PoseStack stack, SubmitNodeCollector out, int light, WorkerState s, float yaw, float pitch) { if (s.trade == Trade.MINER) super.submit(stack, out, light, s, yaw, pitch); }
		});
	}

	@Override public WorkerState createRenderState() { return new WorkerState(); }
	@Override public Identifier getTextureLocation(WorkerState s) { return SKINS.get(s.trade.look() + "_" + s.mood.look()); }

	@Override public void extractRenderState(Worker w, WorkerState s, float partial) {
		super.extractRenderState(w, s, partial);
		s.trade = w.trade();
		s.mood = w.mood();
		s.act = w.act();
		s.loaded = w.loaded();
		s.isPassenger = s.act == Worker.Act.SIT;
		if (s.isPassenger && s.nameTagAttachment != null) s.nameTagAttachment = s.nameTagAttachment.add(0, -0.55, 0);
	}
}
