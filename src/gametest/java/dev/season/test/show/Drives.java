package dev.season.test.show;

import dev.season.api.Money;
import dev.season.cars.Car;
import dev.season.cars.Garage;
import dev.season.cars.Model;
import dev.season.client.phone.PhoneApps;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The cars: every one from near and far, by night, from the seat, and really driven with the keys. SEASON_CARS: only these, with commas. */
public final class Drives extends Studio {
	private final List<Model> models = new ArrayList<>();
	private final List<UUID> ids = new ArrayList<>();
	private BlockPos o;

	@Override protected void scenes() {
		String only = System.getenv().getOrDefault("SEASON_CARS", "");
		for (Model m : Model.values()) if (Drives.class.getResource("/assets/season/cars/" + m.name().toLowerCase(java.util.Locale.ROOT) + ".bin") != null && (only.isEmpty() || Arrays.asList(only.toUpperCase(java.util.Locale.ROOT).split(",")).contains(m.name()))) models.add(m);
		o = flat(ask(s -> top(s.overworld(), 0, 0)), 60);
		server(s -> { box(s.overworld(), o.offset(-9, -1, -58), o.offset(9, -1, 58), Blocks.SMOOTH_STONE); for (int z = -56; z < 56; z += 6) box(s.overworld(), o.offset(0, -1, z), o.offset(0, -1, z + 2), Blocks.WHITE_CONCRETE); });
		camera(o.getX() + .5, o.getY() + 2, o.getZ() + 12, o.getX() + .5, o.getY() + 1, o.getZ());
		drawn();
		server(s -> {
			ServerPlayer p = me(s);
			Money.earn(s, p.getUUID(), 1_000_000, Money.Source.GIFT, "test");
			p.setGameMode(GameType.CREATIVE);
			for (int i = 0; i < models.size(); i++) {
				String no = Garage.buy(p, models.get(i));
				if (!no.isEmpty()) note(models.get(i) + ": " + no);
				for (Garage.Owned w : Garage.of(s, p.getUUID())) if (!ids.contains(w.id())) ids.add(w.id());
				park(i, x(i), 0, 180);
			}
		});
		wait(30);
		scene("day", this::day);
		scene("night", this::night);
		scene("seat", this::seat);
		scene("drive", this::drive);
		scene("phone", this::phone);
	}

	private double x(int i) { return (i - (models.size() - 1) / 2.0) * 3.4; }
	private void park(int i, double x, double z, float yaw) { Car c = Garage.body(ids.get(i)); if (c == null) { note("no body of " + models.get(i)); return; } c.setPos(o.getX() + .5 + x, o.getY(), o.getZ() + .5 + z); c.setYRot(yaw); c.settle(); }
	private void eye(double x, double y, double z, double tx, double ty, double tz) { camera(o.getX() + .5 + x, o.getY() + y, o.getZ() + .5 + z, o.getX() + .5 + tx, o.getY() + ty, o.getZ() + .5 + tz); }

	private void day() {
		fov(50);
		for (int i = 0; i < models.size(); i++) {
			String n = models.get(i).name().toLowerCase(java.util.Locale.ROOT);
			int k = i;
			server(s -> park(k, 0, 24, 180)); wait(12);
			eye(3.9, 1.9, 24 - 5.2, 0, .8, 24); wait(4); photo("day-" + n + "-front");
			eye(-4.1, 2.2, 24 + 5.4, 0, .8, 24); wait(4); photo("day-" + n + "-rear");
			eye(7.6, 1.2, 24, 0, .8, 24); wait(4); photo("day-" + n + "-side");
			server(s -> park(k, x(k), 0, 180)); wait(4);
		}
		eye(4, 3.2, -11, 0, .6, 0); wait(6); photo("day-all");
		note("frames a second with " + models.size() + " cars near by: " + t.computeOnClient(mc -> mc.getFps()));
		eye(6, 5, -30, 0, .6, 0); wait(6); photo("day-all-middle");
		eye(8, 9, -58, 0, .6, 0); fov(25); wait(6); photo("day-all-far");
		fov(70);
	}

	private void night() {
		cmd("time set 18000");
		ride(0, 0, 20, 0);
		t.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		tap("key.swapOffhand"); wait(25);
		view("night-lights-behind");
		t.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT)); wait(10);
		view("night-lights-front");
		tap("key.swapOffhand"); wait(6);
		leave();
		cmd("time set 6000");
	}

	private void seat() {
		for (int i = 0; i < models.size(); i++) {
			ride(i, 0, 20, 0);
			t.runOnClient(mc -> { mc.options.setCameraType(CameraType.FIRST_PERSON); mc.player.setYRot(mc.player.getVehicle().getYRot()); mc.player.setXRot(6); });
			wait(8);
			view("seat-" + models.get(i).name().toLowerCase(java.util.Locale.ROOT));
			t.runOnClient(mc -> { mc.player.setYRot(mc.player.getVehicle().getYRot() + 70); mc.player.setXRot(8); }); wait(3);
			view("seat-" + models.get(i).name().toLowerCase(java.util.Locale.ROOT) + "-right");
			leave();
			int k = i;
			server(s -> park(k, x(k), 0, 180));
		}
	}

	private void drive() {
		for (int i = 0; i < models.size(); i++) {
			String n = models.get(i).name().toLowerCase(java.util.Locale.ROOT);
			ride(i, 0, -50, 0);
			t.runOnClient(mc -> { mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); mc.player.setYRot(mc.player.getVehicle().getYRot()); mc.player.setXRot(14); });
			hold("key.forward", true); wait(30);
			if (models.get(i).gears > 0) { tap("key.use"); wait(24); tap("key.use"); }
			wait(24);
			view("drive-" + n + "-fast");
			String fast = where();
			hold("key.right", true); hold("key.jump", true); wait(12); hold("key.jump", false); wait(12);
			view("drive-" + n + "-drift");
			note(n + ": " + fast + ", in the bend " + where());
			hold("key.right", false); hold("key.forward", false); hold("key.back", true); wait(30); hold("key.back", false);
			String client = where();
			wait(5);
			int k = i;
			note(n + " stands at " + client + ", on the server " + ask(s -> { Car c = Garage.body(ids.get(k)); return "%.1f %.1f %.1f".formatted(c.getX(), c.getY(), c.getZ()); }));
			leave();
			server(s -> park(k, x(k), 0, 180));
		}
	}
	private String where() { return t.computeOnClient(mc -> mc.player.getVehicle() instanceof Car c ? "%.1f %.1f %.1f, %.0f km/h, %s".formatted(c.getX(), c.getY(), c.getZ(), c.drive().ahead * 3.6, c.shows(Car.DRIFT) ? "drifts" : "rolls") : "not in a car"); }

	private void phone() {
		t.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		server(s -> me(s).setGameMode(GameType.CREATIVE));
		open(() -> PhoneApps.get("cars").open().get()); menu("phone-mine");
		t.runOnClient(mc -> click(mc, "Buy")); wait(8); menu("phone-buy");
		t.runOnClient(mc -> { var r = mc.screen.children().stream().filter(c -> c instanceof dev.season.client.ui.Rows<?>).map(c -> (dev.season.client.ui.Rows<?>) c).findFirst().orElseThrow(); mc.screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(r.getX() + 20, r.getY() + 20, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false); }); wait(8); menu("phone-car");
		close();
		open(() -> PhoneApps.get("cars").open().get()); t.runOnClient(mc -> click(mc, "Friends")); wait(8); menu("phone-friends");
	}
	private static void click(net.minecraft.client.Minecraft mc, String label) { mc.screen.children().stream().filter(c -> c instanceof dev.season.client.ui.Btn b && b.getMessage().getString().equals(label)).map(c -> (dev.season.client.ui.Btn) c).findFirst().orElseThrow().onPress(null); }

	private void ride(int i, double x, double z, float yaw) {
		server(s -> { ServerPlayer p = me(s); p.stopRiding(); p.setGameMode(GameType.SURVIVAL); p.getAbilities().flying = false; p.onUpdateAbilities(); park(i, x, z, yaw); Car c = Garage.body(ids.get(i)); p.teleportTo(s.overworld(), c.getX() + 2, c.getY(), c.getZ(), java.util.Set.of(), yaw, 0, false); });
		wait(6);
		server(s -> { if (!me(s).startRiding(Garage.body(ids.get(i)))) note("could not get into " + models.get(i)); });
		wait(12);
	}
	private void leave() { server(s -> me(s).stopRiding()); t.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON)); wait(6); }
	private void hold(String key, boolean down) { t.runOnClient(mc -> KeyMapping.get(key).setDown(down)); }
	private void tap(String key) { t.runOnClient(mc -> KeyMapping.click(key(key))); t.waitTicks(2); }
	private static com.mojang.blaze3d.platform.InputConstants.Key key(String name) { return com.mojang.blaze3d.platform.InputConstants.getKey(KeyMapping.get(name).saveString()); }
}
