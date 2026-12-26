package dev.season.contests;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** A trophy that tells what it was won for. */
public final class TrophyItem extends BlockItem {
	public TrophyItem(TrophyBlock block, Properties p) { super(block, p); }

	@Override public Component getName(ItemStack stack) {
		Engraving e = stack.get(Contests.ENGRAVING);
		return e == null ? super.getName(stack) : Component.literal(e.award());
	}

	@SuppressWarnings("deprecation") @Override public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		Engraving e = stack.get(Contests.ENGRAVING);
		if (e == null) return;
		out.accept(Component.literal(e.winner()).withColor(0xf0d48a));
		out.accept(Component.literal((e.contest().isEmpty() ? "Game day " : e.contest() + ", game day ") + e.day()).withStyle(ChatFormatting.GRAY));
	}
}
