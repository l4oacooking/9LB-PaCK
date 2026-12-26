package dev.season.client.phone;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;

/** The apps on the phone. Register them in the client entrypoint of the part. */
public final class PhoneApps {
	/** @param icon a 32x32 texture, {@code Season.id("textures/gui/app/bank.png")} @param badge a red number on the icon, 0 = none */
	public record App(String id, String title, Identifier icon, int order, Supplier<Screen> open, IntSupplier badge) {}

	private static final List<App> ALL = new ArrayList<>();

	private PhoneApps() {}

	/** @param order bank 10, market 20, jobs 30, missions 40, bounties 50, tournaments 60, concerts 70, contests 80, news 90, museum 100, home 110 */
	public static void add(String id, String title, Identifier icon, int order, Supplier<Screen> open) { add(id, title, icon, order, open, () -> 0); }

	public static void add(String id, String title, Identifier icon, int order, Supplier<Screen> open, IntSupplier badge) {
		ALL.add(new App(id, title, icon, order, open, badge));
		ALL.sort(Comparator.comparingInt(App::order));
	}

	static List<App> all() { return ALL; }
	/** The app with this id, or null. */
	public static App get(String id) { return ALL.stream().filter(a -> a.id.equals(id)).findFirst().orElse(null); }
}
