package dev.season.client.workers;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.season.Season;
import dev.season.workers.Cloth;
import dev.season.workers.Face;
import dev.season.workers.Mood;
import dev.season.workers.Trade;
import dev.season.workers.Worker;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.Identifier;

/** Draws workers: first the person with a face for every mood, and over it the clothes, the way the game dresses its villagers. */
final class WorkerRenderer extends HumanoidMobRenderer<Worker, WorkerState, WorkerModel> {
	private static final Map<String, Identifier> PICTURES = new HashMap<>();

	WorkerRenderer(EntityRendererProvider.Context context) {
		super(context, new WorkerModel(context.bakeLayer(WorkerModel.LAYER)), 0.5f);
		addLayer(new RenderLayer<>(this) {
			@Override public void submit(PoseStack stack, SubmitNodeCollector out, int light, WorkerState s, float yaw, float pitch) { coloredCutoutModelCopyLayerRender(getParentModel(), clothes(s.cloth, rolled(s.trade)), stack, out, light, s, -1, 1); }
		});
	}

	private static Identifier picture(String name) { return PICTURES.computeIfAbsent(name, n -> Season.id("textures/entity/workers/" + n + ".png")); }
	private static Identifier skin(Trade t, Mood m, Face f) { return picture(t.look() + "_" + m.look() + f.ending); }
	private static Identifier clothes(Cloth c, boolean rolled) { return picture("clothes_" + c.look() + (rolled ? "_rolled" : "")); }
	/** Those who work with stone and earth have their sleeves rolled up. */
	private static boolean rolled(Trade t) { return t == Trade.MINER || t == Trade.NAVVY || t == Trade.MASON; }

	@Override public WorkerState createRenderState() { return new WorkerState(); }
	@Override public Identifier getTextureLocation(WorkerState s) { return skin(s.trade, s.mood, s.face); }

	@Override public void extractRenderState(Worker w, WorkerState s, float partial) {
		super.extractRenderState(w, s, partial);
		s.trade = w.trade();
		s.face = w.looks();
		s.cloth = w.wears();
		s.mood = w.mood();
		s.act = w.act();
		s.loaded = w.loaded();
		s.isPassenger = s.act == Worker.Act.SIT;
		if (s.isPassenger && s.nameTagAttachment != null) s.nameTagAttachment = s.nameTagAttachment.add(0, -0.55, 0);
	}
}
