package dev.season.market;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/** What licences a stack needs. A box counts with what is in it, or a shulker box would be a way around every licence. */
public final class Goods {
	private Goods() {}

	/** Empty = anybody may sell it. */
	public static List<Group> groups(ItemStack stack) {
		Set<Group> out = new LinkedHashSet<>();
		collect(stack, out, 0);
		return List.copyOf(out);
	}

	private static void collect(ItemStack stack, Set<Group> out, int depth) {
		if (stack.isEmpty() || depth > 8) return;
		Group.of(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()).ifPresent(out::add);
		var box = stack.get(DataComponents.CONTAINER);
		if (box != null) for (ItemStack s : box.nonEmptyItems()) collect(s, out, depth + 1);
		var bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
		if (bundle != null) for (ItemStack s : bundle.items()) collect(s, out, depth + 1);
	}

	/** One piece without what is inside it, for lists that are sent to everybody. */
	static ItemStack light(ItemStack stack) {
		ItemStack one = stack.copyWithCount(1);
		one.remove(DataComponents.CONTAINER);
		one.remove(DataComponents.BUNDLE_CONTENTS);
		if (one.has(DataComponents.WRITTEN_BOOK_CONTENT)) {
			// Hundreds of pages stay at home, the title does not.
			one.set(DataComponents.ITEM_NAME, stack.getHoverName());
			one.remove(DataComponents.WRITTEN_BOOK_CONTENT);
		}
		return one;
	}

	public static String name(ItemStack stack) { return stack.getHoverName().getString(); }
	/** "16 Oak Planks", or only "Diamond Sword" for a single one. */
	public static String name(ItemStack stack, int count) { return count == 1 ? name(stack) : count + " " + name(stack); }
}
