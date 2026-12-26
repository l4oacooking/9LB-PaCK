package dev.season.client.jobs;

import dev.season.Season;
import dev.season.client.ClientNet;
import dev.season.client.phone.PhoneApps;
import dev.season.jobs.Board;
import dev.season.jobs.Goals;
import dev.season.jobs.Jobs;
import dev.season.jobs.JobsNet;
import dev.season.jobs.PosterBlock;
import java.util.List;
import java.util.UUID;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.world.entity.player.Inventory;

public final class JobsClient implements ClientModInitializer {
	private static final JobsNet.State NO_JOBS = new JobsNet.State(List.of(), false, 0, 0, List.of(), 0);
	private static final JobsNet.Heads NO_HEADS = new JobsNet.Heads(List.of(), List.of(), 0);
	/** The last the server has told. */
	static JobsNet.State state = NO_JOBS;
	static JobsNet.Heads heads = NO_HEADS;

	/** A menu of this part that wants to hear what came of a click. */
	interface Hears { void hear(JobsNet.Say say); }

	@Override public void onInitializeClient() {
		ClientNet.on(JobsNet.State.TYPE, m -> state = m);
		ClientNet.on(JobsNet.Heads.TYPE, m -> heads = m);
		ClientNet.on(JobsNet.Say.TYPE, m -> { if (Minecraft.getInstance().screen instanceof Hears h) h.hear(m); });
		ClientNet.on(JobsNet.Price.TYPE, m -> { if (Minecraft.getInstance().screen instanceof JobsScreen s) s.price(m); });
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> { state = NO_JOBS; heads = NO_HEADS; }));
		PhoneApps.add(Jobs.APP, "Jobs", Season.id("textures/gui/app/jobs.png"), 30, JobsScreen::new, JobsClient::ready);
		PhoneApps.add(Jobs.BOUNTIES, "Bounties", Season.id("textures/gui/app/bounties.png"), 50, BountiesScreen::new, () -> mine() == null ? 0 : mine().lines().size());
		PosterBlock.open = pos -> Minecraft.getInstance().setScreen(new PosterScreen(pos));
		BlockRenderLayerMap.putBlock(Jobs.POSTER, ChunkSectionLayer.CUTOUT);
		BlockEntityRendererRegistry.register(Jobs.POSTER_ENTITY, context -> new PosterRenderer());
		BlockEntityRendererRegistry.register(Jobs.TROPHY_ENTITY, TrophyRenderer::new);
	}

	static UUID me() { return Minecraft.getInstance().player == null ? new UUID(0, 0) : Minecraft.getInstance().player.getUUID(); }

	/** What is on the reader's own head, or null. */
	static JobsNet.Wanted mine() { UUID me = me(); return heads.wanted().stream().filter(w -> w.who().equals(me)).findFirst().orElse(null); }

	/** How many of these goods the player carries. */
	static int carries(Board.Job job) { return Minecraft.getInstance().player == null ? 0 : Goals.carries(Minecraft.getInstance().player.getInventory(), s -> Goals.fits(job.what(), s)); }

	/** Jobs whose goods are already in the pockets: the red number on the icon. */
	private static int ready() {
		if (Minecraft.getInstance().player == null) return 0;
		Inventory pockets = Minecraft.getInstance().player.getInventory();
		return (int) state.jobs().stream().filter(j -> j.what() != null && j.what().bring() && Goals.carries(pockets, s -> Goals.fits(j.what(), s)) >= j.amount()).count();
	}
}
