package dev.season.events;

import dev.season.api.Away;
import dev.season.api.Money;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** Money that monsters and crates hold. Right-click opens it and the money is in the account. */
public final class PurseItem extends Item {
	PurseItem(Properties p) { super(p); }

	public static ItemStack of(long dollars) {
		ItemStack s = new ItemStack(Events.PURSE);
		s.set(Events.DOLLARS, dollars);
		return s;
	}

	@Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
		ItemStack s = p.getItemInHand(hand);
		long dollars = s.getOrDefault(Events.DOLLARS, 0L);
		if (Away.is(p) || p.isSpectator()) return InteractionResult.FAIL;
		s.shrink(1);
		if (dollars > 0) {
			long got = Money.earn(p.level().getServer(), p.getUUID(), dollars, Money.Source.FOUND, "Found in a purse");
			p.displayClientMessage(Component.literal(got == dollars ? "+" + Money.text(dollars) : "+" + Money.text(got) + ", the rest went to your loan").withStyle(ChatFormatting.GOLD), true);
		} else p.displayClientMessage(Component.literal("Empty."), true);
		level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.PLAYERS, .8f, 1.2f);
		level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, .3f, 1.6f);
		return InteractionResult.SUCCESS;
	}

	@Override public void appendHoverText(ItemStack s, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		out.accept(Component.literal(Money.text(s.getOrDefault(Events.DOLLARS, 0L))).withStyle(ChatFormatting.GOLD));
		out.accept(Component.literal("Right-click to take the money").withStyle(ChatFormatting.GRAY));
	}
}
