package dev.season.contests;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.item.ItemStack;

/** Saves a choice by its name, and things to look at. A class of its own, because the records of {@link Contest} and {@link Slide} need it before those classes are ready. */
final class Named {
	/** A thing from a mod that is gone, or that the game cannot read any more, becomes nothing. Otherwise no contest at all could be read, and the money in them would be lost. */
	static final MapCodec<ItemStack> THING = ItemStack.OPTIONAL_CODEC.lenientOptionalFieldOf("thing", ItemStack.EMPTY);

	private Named() {}

	/** What an older or newer version called differently becomes {@code other}. */
	static <E extends Enum<E>> Codec<E> of(E[] all, E other) {
		return Codec.STRING.xmap(s -> { for (E e : all) if (e.name().equals(s)) return e; return other; }, Enum::name);
	}
}
