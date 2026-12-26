package dev.season.client.events;

import dev.season.Season;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Models from the resource pack that are drawn as a part of an entity: {@code assets/season/items/<name>.json}. */
final class Things {
	private final ItemModelResolver models;

	Things(EntityRendererProvider.Context context) { models = context.getItemModelResolver(); }

	static ItemStack model(String name) {
		ItemStack s = new ItemStack(Items.STICK);
		s.set(DataComponents.ITEM_MODEL, Season.id(name));
		return s;
	}

	void set(ItemStackRenderState state, ItemStack model, Entity of) { models.updateForNonLiving(state, model, ItemDisplayContext.NONE, of); }
}
