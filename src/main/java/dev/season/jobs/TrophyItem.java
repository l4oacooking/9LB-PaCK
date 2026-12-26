package dev.season.jobs;

import dev.season.api.Money;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** The head of somebody who was caught, on a walnut board with a brass plate. */
public final class TrophyItem extends BlockItem {
	public TrophyItem(TrophyBlock block, Properties properties) { super(block, properties); }

	@Override public Component getName(ItemStack stack) {
		Trophy t = stack.get(Jobs.TROPHY_STORY);
		return t == null ? super.getName(stack) : Component.translatable("block.season.jobs_trophy.of", t.name());
	}

	@SuppressWarnings("deprecation") @Override public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		Trophy t = stack.get(Jobs.TROPHY_STORY);
		if (t == null) return;
		out.accept(Component.literal("Caught by " + t.hunter() + " for " + Money.text(t.sum())).withColor(0xf0d48a));
		out.accept(Component.literal("Game day " + t.day()).withStyle(ChatFormatting.GRAY));
	}
}
