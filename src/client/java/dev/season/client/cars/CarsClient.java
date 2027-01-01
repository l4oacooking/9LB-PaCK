package dev.season.client.cars;

import dev.season.Season;
import dev.season.cars.Car;
import dev.season.cars.Cars;
import dev.season.cars.CarsNet;
import dev.season.client.ClientNet;
import dev.season.client.phone.PhoneApps;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;

public final class CarsClient implements ClientModInitializer {
	/** How many sat in each car a moment ago: a door sounds when somebody gets in or out. */
	private static final Map<Integer, Integer> INSIDE = new HashMap<>();

	@Override public void onInitializeClient() {
		EntityRendererRegistry.register(Cars.CAR, CarRenderer::new);
		PhoneApps.add(CarsNet.APP, "Cars", Season.id("textures/gui/app/cars.png"), 25, CarsScreen::new);
		ClientNet.on(CarsNet.State.TYPE, m -> { if (Minecraft.getInstance().screen instanceof CarsScreen s) s.hear(m); else CarsScreen.state = m; });
		ClientNet.on(CarsNet.Back.TYPE, Wheel::back);
		Car.driver = Wheel::tick;
		ClientTickEvents.START_CLIENT_TICK.register(Wheel::before);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level == null || mc.isPaused()) return;
			Wheel.trail(mc);
			Sounds.tick(mc);
			Beams.tick(mc);
			doors(mc);
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> { CarsScreen.state = CarsScreen.NOTHING; Wheel.forget(); Marks.forget(); Sounds.forget(); Beams.forget(); INSIDE.clear(); }));
		WorldRenderEvents.BEFORE_ENTITIES.register(Marks::draw);
		HudElementRegistry.addLast(Season.id("cars"), (g, delta) -> Needle.draw(g));
	}

	private static void doors(Minecraft mc) {
		if (mc.player == null) return;
		for (Car c : mc.level.getEntitiesOfClass(Car.class, mc.player.getBoundingBox().inflate(32))) {
			Integer was = INSIDE.put(c.getId(), c.getPassengers().size());
			if (was != null && was != c.getPassengers().size()) Sounds.door(c);
		}
	}
}
