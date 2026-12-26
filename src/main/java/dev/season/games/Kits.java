package dev.season.games;

import dev.season.arena.Match;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.DyedItemColor;

/** What the games hand out. All of it stays in the arena. */
public final class Kits {
	private Kits() {}

	static ItemStack of(Item item, int count) { return new ItemStack(item, count); }
	static ItemStack named(ItemStack s, String name) { s.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(st -> st.withItalic(false).withColor(ChatFormatting.GOLD))); return s; }
	/** Leather in a colour, which never wears off. */
	static ItemStack leather(Item item, int colour) {
		ItemStack s = new ItemStack(item);
		s.set(DataComponents.DYED_COLOR, new DyedItemColor(colour));
		s.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
		return s;
	}
	static ItemStack lasting(Item item) { ItemStack s = new ItemStack(item); s.set(DataComponents.UNBREAKABLE, Unit.INSTANCE); return s; }
	static ItemStack healing() { return PotionContents.createItemStack(Items.SPLASH_POTION, Potions.STRONG_HEALING); }
	/** An id from the lists without Minecraft: Waves and RaceThings. */
	public static Item item(String id) { return BuiltInRegistries.ITEM.getValue(Identifier.parse(id)); }

	/** What one line of the wave chest means, in stacks that fit into a slot. */
	public static List<ItemStack> loot(Waves.Loot l, int players) {
		boolean potion = l.item().equals("season:healing");
		List<ItemStack> out = new ArrayList<>();
		for (int left = l.count(players); left > 0; ) {
			ItemStack s = potion ? healing() : new ItemStack(item(l.item()));
			s.setCount(Math.min(left, s.getMaxStackSize()));
			left -= s.getCount();
			out.add(s);
		}
		return out;
	}

	private static void wear(ServerPlayer p, EquipmentSlot slot, Item item) { p.setItemSlot(slot, new ItemStack(item)); }

	/** Tools to get away with or to follow: enough to dig, bridge and fight, the same for both sides, and two apples more for the one everybody is after. */
	static void hunt(Match m, ServerPlayer p, boolean runner) {
		for (Item i : new Item[] {Items.STONE_SWORD, Items.STONE_PICKAXE, Items.STONE_AXE, Items.STONE_SHOVEL}) m.give(p, of(i, 1));
		m.give(p, of(Items.COBBLESTONE, 48));
		m.give(p, of(Items.BREAD, 12));
		m.give(p, of(Items.TORCH, 12));
		m.give(p, of(Items.OAK_BOAT, 1));
		if (runner) m.give(p, of(Items.GOLDEN_APPLE, 2));
		p.setItemSlot(EquipmentSlot.OFFHAND, of(Items.SHIELD, 1));
		p.setItemSlot(EquipmentSlot.CHEST, named(leather(Items.LEATHER_CHESTPLATE, runner ? 0x3f7fb0 : 0xa83224), runner ? "Runner's jacket" : "Hunter's jacket"));
	}

	static void race(Match m, ServerPlayer p, boolean trees) {
		m.give(p, of(Games.LIST, 1));
		for (Item i : new Item[] {Items.STONE_PICKAXE, Items.STONE_AXE, Items.STONE_SHOVEL}) m.give(p, of(i, 1));
		m.give(p, of(Items.BREAD, 10));
		if (!trees) m.give(p, of(Items.OAK_LOG, 24));
	}

	static void waves(Match m, ServerPlayer p) {
		m.give(p, of(Items.IRON_SWORD, 1));
		m.give(p, of(Items.BOW, 1));
		m.give(p, of(Items.COOKED_BEEF, 6));
		m.give(p, of(Items.ARROW, 24));
		p.setItemSlot(EquipmentSlot.OFFHAND, of(Items.SHIELD, 1));
		wear(p, EquipmentSlot.HEAD, Items.CHAINMAIL_HELMET);
		wear(p, EquipmentSlot.CHEST, Items.IRON_CHESTPLATE);
		wear(p, EquipmentSlot.LEGS, Items.LEATHER_LEGGINGS);
		wear(p, EquipmentSlot.FEET, Items.LEATHER_BOOTS);
	}

	/** Red, so that hiders see from far away who is looking for them. */
	static void seeker(ServerPlayer p) {
		p.setItemSlot(EquipmentSlot.HEAD, named(leather(Items.LEATHER_HELMET, 0xb02e26), "Seeker's cap"));
		p.setItemSlot(EquipmentSlot.CHEST, named(leather(Items.LEATHER_CHESTPLATE, 0xb02e26), "Seeker's vest"));
	}
}
