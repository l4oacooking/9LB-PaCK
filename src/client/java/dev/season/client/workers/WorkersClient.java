package dev.season.client.workers;

import dev.season.Season;
import dev.season.client.ClientNet;
import dev.season.workers.Glows;
import dev.season.workers.Talk;
import dev.season.workers.Workers;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;

public final class WorkersClient implements ClientModInitializer {
	@Override public void onInitializeClient() {
		EntityModelLayerRegistry.registerModelLayer(WorkerModel.LAYER, WorkerModel::create);
		EntityRendererRegistry.register(Workers.WORKER, WorkerRenderer::new);
		ClientNet.on(Glows.Marks.TYPE, m -> Marks.ores(m.list()));
		ClientNet.on(Talk.Hint.TYPE, m -> Marks.hint(m.text()));
		ClientNet.on(Talk.View.TYPE, WorkerScreen::show);
		ClientNet.on(Talk.Closed.TYPE, m -> { if (Minecraft.getInstance().screen instanceof WorkerScreen s && s.with(m.worker())) s.onClose(); });
		ClientTickEvents.END_CLIENT_TICK.register(Marks::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(Marks::forget));
		WorldRenderEvents.END_EXTRACTION.register(context -> Marks.box());
		WorldRenderEvents.BEFORE_ENTITIES.register(Marks::draw);
		HudElementRegistry.addLast(Season.id("workers_stick"), (g, delta) -> Marks.hud(g));
	}
}
