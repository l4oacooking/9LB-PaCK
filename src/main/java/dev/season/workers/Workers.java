package dev.season.workers;

import dev.season.Season;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

/** People from the villages who dig and fetch things for money. */
public final class Workers implements ModInitializer {
	/** Never saved with the world: who they are is in {@link Crew}. */
	public static final EntityType<Worker> WORKER = Season.entity("workers_worker", EntityType.Builder.<Worker>of(Worker::new, MobCategory.MISC).sized(0.6f, 1.9f).eyeHeight(1.65f).clientTrackingRange(10).noSave().fireImmune().noLootTable());
	public static final DataComponentType<Plan> PLAN = Season.component("workers_plan", Plan.CODEC, Plan.STREAM);
	public static final MarkingStick STICK = Season.hiddenItem("workers_stick", MarkingStick::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON).component(PLAN, Plan.EMPTY));
	/** Holds the chunks somebody works in, and those somebody only has a look at. Both end by themselves when nobody asks for them again. */
	static final TicketType WORKING = ticket("workers_working", TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE), LOOKING = ticket("workers_looking", TicketType.FLAG_LOADING);

	private static TicketType ticket(String name, int flags) { return Registry.register(BuiltInRegistries.TICKET_TYPE, Season.id(name), new TicketType(100, flags)); }

	@Override public void onInitialize() {
		FabricDefaultAttributeRegistry.register(WORKER, Worker.attributes());
		Talk.init();
		Glows.init();
		MarkingStick.init();
		Crew.init();
	}
}
