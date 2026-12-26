package dev.season.museum;

import dev.season.Season;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.InstrumentComponent;

/** Which {@link Exhibit} a real item is, and the other way round. */
public final class Kinds {
	private static List<Exhibit> there;

	private Kinds() {}

	/** What this thing counts as, or null if the museum does not collect it. */
	public static Exhibit of(ItemStack stack, HolderLookup.Provider registries) {
		if (stack.isEmpty()) return null;
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		if (stack.is(Items.GOAT_HORN)) {
			InstrumentComponent sound = stack.get(DataComponents.INSTRUMENT);
			id += "/" + (sound == null ? "" : sound.unwrap(registries).flatMap(h -> h.unwrapKey()).map(k -> k.identifier().getPath()).orElse(""));
		}
		return Exhibit.of(id);
	}

	/** One piece to look at. Empty if a thing of another part of the mod is not there. */
	public static ItemStack stack(Exhibit e, HolderLookup.Provider registries) {
		Item item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(e.item())).orElse(Items.AIR);
		if (item == Items.AIR) return ItemStack.EMPTY;
		ItemStack s = new ItemStack(item);
		if (!e.variant().isEmpty()) registries.lookupOrThrow(Registries.INSTRUMENT).get(ResourceKey.create(Registries.INSTRUMENT, Identifier.withDefaultNamespace(e.variant()))).ifPresent(h -> s.set(DataComponents.INSTRUMENT, new InstrumentComponent(h)));
		return s;
	}

	/** Everything that can really be collected in this game. */
	public static List<Exhibit> all() {
		if (there == null) {
			there = Exhibit.all().stream().filter(e -> BuiltInRegistries.ITEM.containsKey(Identifier.parse(e.item()))).toList();
			if (there.size() < Exhibit.all().size()) Season.LOG.warn("The museum misses {} kinds of things", Exhibit.all().size() - there.size());
		}
		return there;
	}

	/** Only what is needed to write its name on a plate, never what is inside. */
	static ItemStack light(ItemStack stack) {
		ItemStack s = new ItemStack(stack.getItem());
		copy(stack, s, DataComponents.CUSTOM_NAME);
		copy(stack, s, DataComponents.ITEM_NAME);
		copy(stack, s, DataComponents.INSTRUMENT);
		copy(stack, s, Museum.MAP);
		return s;
	}
	private static <T> void copy(ItemStack from, ItemStack to, DataComponentType<T> what) { T v = from.get(what); if (v != null) to.set(what, v); }

	public static String name(ItemStack stack) { return stack.getHoverName().getString(); }
}
