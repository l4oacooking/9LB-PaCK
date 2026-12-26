package dev.season.events;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.api.Away;
import dev.season.api.Clock;
import dev.season.api.Money;
import dev.season.api.Notify;
import dev.season.api.Store;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** A bag from the money cart. Heavy, glowing, and only worth something at a bank counter. */
public final class MoneyBagItem extends Item {
	/** @param id the number on the bag; every number is paid once */
	public record Bag(int id, long dollars) {
		static final Codec<Bag> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("id").forGetter(Bag::id), Codec.LONG.fieldOf("dollars").forGetter(Bag::dollars)).apply(i, Bag::new));
		static final StreamCodec<RegistryFriendlyByteBuf, Bag> STREAM = StreamCodec.composite(ByteBufCodecs.VAR_INT, Bag::id, ByteBufCodecs.VAR_LONG, Bag::dollars, Bag::new);
	}

	/** Bags that are somewhere out there, by their number, and what is in them. */
	private static final Store<Map<String, Long>> OUT = new Store<>("events_bags", Codec.unboundedMap(Codec.STRING, Codec.LONG), Map::of);
	private static final Store<Integer> NUMBER = new Store<>("events_bag_number", Codec.INT, () -> 0);

	MoneyBagItem(Properties p) { super(p); }

	/** Nobody hides the glow by putting it into a shulker box they carry. */
	@Override public boolean canFitInsideContainerItems() { return false; }

	/**
	 * Nor into a chest, an ender chest or the bags of a donkey: that would bring the money home without anybody seeing it. Runs every tick, but only for menus that are open while there are bags.
	 */
	public static void unpack(ServerPlayer p) {
		if (p.containerMenu == p.inventoryMenu || p.isSpectator() || Away.is(p) || OUT.get(p.level().getServer()).isEmpty()) return;
		for (Slot slot : p.containerMenu.slots) {
			if (slot.container == p.getInventory() || !is(slot.getItem())) continue;
			ItemStack bag = slot.getItem().copy();
			slot.set(ItemStack.EMPTY);
			// A slot that only shows something.
			if (!slot.getItem().isEmpty()) continue;
			if (!p.getInventory().add(bag)) p.drop(bag, false);
			p.displayClientMessage(Component.literal("Too bulky for any box. Carry it, or leave it on the ground."), true);
		}
	}

	public static ItemStack make(MinecraftServer server, long dollars) {
		int id = NUMBER.get(server) + 1;
		NUMBER.set(server, id);
		Map<String, Long> out = new HashMap<>(OUT.get(server));
		out.put("" + id, dollars);
		OUT.set(server, out);
		ItemStack s = new ItemStack(Events.BAG);
		s.set(Events.BAG_DATA, new Bag(id, dollars));
		return s;
	}

	static boolean is(ItemStack s) { return s.is(Events.BAG); }
	public static boolean carries(Player p) {
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (is(p.getInventory().getItem(i))) return true;
		return false;
	}

	/** Whether this is the counter of the part {@code bank}. The parts do not know each other, so it goes by the name. */
	public static boolean counter(BlockState state) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		return id.getNamespace().equals(dev.season.Season.ID) && id.getPath().contains("bank") && !id.getPath().contains("sign");
	}

	/** Whether somebody has lived around this counter for a game day. Otherwise the robber could carry one along and put it down right beside the cart. */
	public static boolean livedIn(ServerLevel level, BlockPos counter) { return level.getChunkAt(counter).getInhabitedTime() >= Clock.DAY; }

	@Override public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
		if (entity.tickCount % 20 != 0 || !(entity instanceof ServerPlayer p) || Away.is(p) || p.isSpectator()) return;
		p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 50, 0, false, false, true));
		p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 0, false, false, true));
	}

	@Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer p) p.displayClientMessage(Component.literal("Right-click a bank counter where people live."), true);
		return InteractionResult.SUCCESS;
	}

	@Override public void appendHoverText(ItemStack s, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		Bag b = s.get(Events.BAG_DATA);
		if (b != null) out.accept(Component.literal(Money.text(b.dollars) + ", No. " + b.id).withStyle(ChatFormatting.GOLD));
		out.accept(Component.literal("Take it to a bank counter").withStyle(ChatFormatting.GRAY));
		out.accept(Component.literal("Whoever carries it is slow and glows").withStyle(ChatFormatting.GRAY));
		out.accept(Component.literal("Too bulky for any chest").withStyle(ChatFormatting.GRAY));
	}

	/** Hands in every bag the player has. Returns the money that was in them. */
	public static long hand(ServerPlayer p) {
		if (Away.is(p) || !p.isAlive() || p.isSpectator()) return 0;
		MinecraftServer server = p.level().getServer();
		Map<String, Long> out = new HashMap<>(OUT.get(server));
		long all = 0;
		int n = 0;
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			ItemStack s = p.getInventory().getItem(i);
			if (!is(s)) continue;
			Bag b = s.get(Events.BAG_DATA);
			Long dollars = b == null ? null : out.remove("" + b.id);
			p.getInventory().setItem(i, ItemStack.EMPTY);
			if (dollars != null) { all += dollars; n++; }
		}
		OUT.set(server, out);
		if (all <= 0) return 0;
		long got = Money.earn(server, p.getUUID(), all, Money.Source.FOUND, n == 1 ? "A bag from the money cart" : n + " bags from the money cart");
		p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, .7f, .8f);
		p.level().playSound(null, p.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.PLAYERS, .7f, 1);
		Notify.send(p, Reporter.APP, "+" + Money.text(got), got == all ? "The clerk asks no questions." : Money.text(all - got) + " of it went to your loan.");
		Reporter.write(server, "cart.paid", 52, "bags", p.getUUID(), Map.of("n", Money.text(all)), "money", null);
		return all;
	}

	/** A blow that kills, unless there is a totem. The bags fall down already now: who is caught for a bounty is saved in the last moment and keeps everything, but this money was never theirs. */
	static void struck(ServerPlayer p, DamageSource by) {
		if (Away.is(p) || !by.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && (p.getMainHandItem().has(DataComponents.DEATH_PROTECTION) || p.getOffhandItem().has(DataComponents.DEATH_PROTECTION))) return;
		dropAll(p);
	}

	/** Whoever dies loses the bags, also if they keep everything else. */
	static void dropAll(ServerPlayer p) {
		List<ItemStack> bags = new ArrayList<>();
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (is(p.getInventory().getItem(i))) { bags.add(p.getInventory().getItem(i)); p.getInventory().setItem(i, ItemStack.EMPTY); }
		for (ItemStack s : bags) p.level().addFreshEntity(new ItemEntity(p.level(), p.getX(), p.getY() + .5, p.getZ(), s));
		if (!bags.isEmpty()) Notify.send(p, Reporter.APP, bags.size() == 1 ? "You have lost the money bag" : "You have lost " + bags.size() + " money bags", "Look for the glow where you fell. Whoever is first may take it to the bank.");
	}

	/** Lies there until somebody takes it, and can be seen from afar. */
	static void lying(ItemEntity e) {
		if (!is(e.getItem())) return;
		e.setUnlimitedLifetime();
		e.setInvulnerable(true);
		e.setGlowingTag(true);
	}

	public static int outside(MinecraftServer server) { return OUT.get(server).size(); }
}
