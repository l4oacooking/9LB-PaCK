package dev.season.client.workers;

import dev.season.workers.Cloth;
import dev.season.workers.Face;
import dev.season.workers.Mood;
import dev.season.workers.Trade;
import dev.season.workers.Worker;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/** What the picture of a worker needs to know. */
final class WorkerState extends HumanoidRenderState {
	Trade trade = Trade.MINER;
	Face face = Face.BEARD;
	Cloth cloth = Cloth.GREY_BLUE;
	Mood mood = Mood.CALM;
	Worker.Act act = Worker.Act.STAND;
	boolean loaded;
}
