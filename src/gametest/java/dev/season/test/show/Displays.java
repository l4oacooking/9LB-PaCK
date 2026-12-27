package dev.season.test.show;

import dev.season.Season;
import dev.season.api.Money;
import dev.season.market.Group;
import dev.season.market.LicenceDesk;
import dev.season.market.MarketNet;
import dev.season.market.StallEntity;
import dev.season.market.Stalls;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** A little fireworks shop made of shop items: on the floor, on shelves, on a counter, at the wall and under the ceiling, one empty and one sold out. */
public class Displays extends Studio {
	/** The middle of the floor, one above it. The shop is open to the south. */
	private BlockPos m;
	private Actor nora, kai, luna;

	@Override protected void scenes() {
		scene("shop", () -> {
			server(s -> { if (item() == Items.AIR) throw new IllegalStateException("The game has no shop item. Make .check/studio again, see shoot.cjs."); });
			m = flat(ask(s -> top(s.overworld(), 40, 40)), 14);
			nora = actor("Nora", 3);
			kai = actor("Kai", 12);
			luna = actor("Luna", 7);
			server(s -> { build(s.overworld()); fill(s); nora.at(m.getX() + 3.4, m.getY(), m.getZ() - 1.2, 20); kai.at(m.getX() - 2.8, m.getY(), m.getZ() + 2.6, 200); luna.at(m.getX() + 40, m.getY(), m.getZ(), 0); });
			wait(20);

			fov(50);
			camera(m.getX() + .5, m.getY() + 2.6, m.getZ() + 8.5, m.getX() + .5, m.getY() + 2, m.getZ() - 2);
			drawn();
			photo("1 overview");

			// As a player who stands at the counter.
			fov(70);
			stand(-.2, 2.4, aim(0, 1, 0));
			view("2 label");
			t.runOnClient(mc -> { if (!(mc.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(m.offset(0, 1, 0))) note("does not look at the rocket but at " + mc.hitResult); else mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit); });
			wait(15);
			menu("3 buyer");
			close();

			// One's own: a stack of lanterns.
			stand(3.2, 2.6, aim(2, 1, 0));
			t.runOnClient(mc -> { if (mc.hitResult instanceof BlockHitResult hit) mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit); });
			wait(15);
			view("4 owner");
			server(s -> me(s).closeContainer());
		});
	}

	private Vec3 aim(int x, int y, int z) { return Vec3.atBottomCenterOf(m.offset(x, y, z)).add(0, .3, 0); }

	/** Puts the one at the PC down on their feet, so there is a crosshair and a hand's reach. */
	private void stand(double x, double z, Vec3 to) {
		server(s -> { ServerPlayer p = me(s); p.setGameMode(GameType.SURVIVAL); p.getInventory().clearContent(); p.teleportTo(s.overworld(), m.getX() + .5 + x, m.getY(), m.getZ() + z, java.util.Set.of(), 180, 0, false); });
		wait(10);
		look(to);
		wait(5);
	}

	// ---- the building: a rocket one can walk into ----

	private void build(ServerLevel l) {
		box(l, m.offset(-5, -1, -4), m.offset(5, -1, 4), Blocks.SPRUCE_PLANKS);
		for (int x = -5; x <= 5; x++) for (int y = 0; y <= 4; y++) {
			set(l, m.offset(x, y, -4), Math.abs(x) == 5 ? Blocks.RED_CONCRETE : Blocks.WHITE_CONCRETE);
			if (y == 4) set(l, m.offset(x, y, 2), x % 2 == 0 ? Blocks.RED_CONCRETE : Blocks.WHITE_CONCRETE);
		}
		for (int side : new int[] { -5, 5 }) for (int z = -3; z <= 2; z++) for (int y = 0; y <= 4; y++) set(l, m.offset(side, y, z), z % 2 == 0 ? Blocks.RED_CONCRETE : Blocks.WHITE_CONCRETE);
		// The tip and the stick.
		for (int i = 0; i <= 3; i++) box(l, m.offset(-5 + i, 5 + i, -4 + i), m.offset(5 - i, 5 + i, 2 - i > -4 + i ? 2 - i : -4 + i), i % 2 == 0 ? Blocks.RED_CONCRETE : Blocks.RED_TERRACOTTA);
		for (int x : new int[] { -3, 0, 3 }) set(l, m.offset(x, 5, -1), Blocks.SEA_LANTERN);
		// Two shelves and the counter.
		for (int x : new int[] { -4, -3, -2, 2, 3, 4 }) set(l, m.offset(x, 1, -3), Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
		for (int x = -2; x <= 2; x++) set(l, m.offset(x, 0, 0), x % 2 == 0 ? Blocks.STRIPPED_DARK_OAK_WOOD : Blocks.DARK_OAK_PLANKS);
	}

	// ---- what it sells ----

	private static Item item() { return BuiltInRegistries.ITEM.getValue(Season.id("market_display")); }

	private static FireworkExplosion bang(FireworkExplosion.Shape shape, int... colors) { return new FireworkExplosion(shape, IntList.of(colors), IntList.of(0xfff0c0), true, true); }
	private static ItemStack rocket(int count, int flight, FireworkExplosion... bangs) {
		ItemStack s = new ItemStack(Items.FIREWORK_ROCKET, count);
		s.set(DataComponents.FIREWORKS, new Fireworks(flight, List.of(bangs)));
		return s;
	}
	private static ItemStack star(FireworkExplosion bang) {
		ItemStack s = new ItemStack(Items.FIREWORK_STAR, 24);
		s.set(DataComponents.FIREWORK_EXPLOSION, bang);
		return s;
	}

	private void fill(MinecraftServer s) {
		ServerPlayer me = me(s), nora = this.nora.p, kai = this.kai.p, luna = this.luna.p;
		me.setGameMode(GameType.SURVIVAL);
		Money.earn(s, me.getUUID(), 2500, Money.Source.REFUND, "Photo");
		take(nora, Group.ROCKETS);
		take(kai, Group.TOOLS);
		take(luna, Group.REDSTONE);
		take(me, Group.LIGHTS);
		FireworkExplosion red = bang(FireworkExplosion.Shape.LARGE_BALL, 0xc8412f), blue = bang(FireworkExplosion.Shape.STAR, 0x3b7fd0, 0x86b6d9), gold = bang(FireworkExplosion.Shape.BURST, 0xf0c040), green = bang(FireworkExplosion.Shape.CREEPER, 0x5fae3c);
		BlockPos counter = m, shelf = m.offset(0, 1, -3), wall = m.offset(0, 2, -4);
		// The counter.
		put(nora, counter, Direction.UP, 8, 120, rocket(64, 3, red, blue, gold));
		put(luna, counter.offset(-2, 0, 0), Direction.UP, 4, 80, new ItemStack(Items.TNT, 32));
		put(me, counter.offset(2, 0, 0), Direction.UP, 8, 45, new ItemStack(Items.LANTERN, 64), new ItemStack(Items.LANTERN, 40));
		// The shelves. The things on the outside look a bit to the middle.
		put(nora, shelf.offset(-4, 0, 0), Direction.UP, 16, 30, 155, rocket(64, 1));
		put(nora, shelf.offset(-3, 0, 0), Direction.UP, 1, 6, star(red));
		put(nora, shelf.offset(-2, 0, 0), Direction.UP, 1, 8, star(blue));
		put(nora, shelf.offset(2, 0, 0), Direction.UP, 1, 7, star(gold));
		put(nora, shelf.offset(3, 0, 0), Direction.UP, 1, 12, star(green));
		put(me, shelf.offset(4, 0, 0), Direction.UP, 1, 20, 205, new ItemStack(Items.CHEST, 12));
		// The wall.
		put(nora, wall, Direction.SOUTH, 1, 2400, new ItemStack(Items.ELYTRA));
		ItemStack bow = new ItemStack(Items.CROSSBOW);
		bow.enchant(s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MULTISHOT), 1);
		put(kai, wall.offset(-1, 1, 0), Direction.SOUTH, 1, 180, bow);
		put(nora, wall.offset(1, 1, 0), Direction.SOUTH, 16, 40, new ItemStack(Items.GUNPOWDER, 64));
		// The floor: one that is sold out and one that nobody has filled yet. And one that hangs.
		StallEntity gone = put(nora, m.offset(-4, -1, 0), Direction.UP, 1, 300, 150, rocket(3, 3, green, gold));
		if (gone != null) gone.stock().clearContent();
		put(nora, m.offset(4, -1, 1), Direction.UP, 0, 0, 215);
		put(me, m.offset(0, 4, 2), Direction.DOWN, 1, 25, new ItemStack(Items.SOUL_LANTERN, 9));
	}

	private static void take(ServerPlayer p, Group g) {
		String no = LicenceDesk.act(p, new MarketNet.Paper(MarketNet.Act.TAKE, g, 0, Optional.empty()));
		if (no != null) note(g + ": " + no);
	}

	private static StallEntity put(ServerPlayer p, BlockPos on, Direction side, int pack, long price, ItemStack... goods) { return put(p, on, side, pack, price, 180, goods); }
	/** Everything as a player does it: places the item, puts the goods in, types the price. @param yaw where they look; the thing looks back at them */
	private static StallEntity put(ServerPlayer p, BlockPos on, Direction side, int pack, long price, float yaw, ItemStack... goods) {
		Vec3 was = p.position();
		BlockPos at = on.relative(side);
		p.setPos(Vec3.atBottomCenterOf(at));
		p.setYRot(yaw);
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item()));
		p.getMainHandItem().useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(on).relative(side, .5), side, on, false)));
		StallEntity be = p.level().getBlockEntity(at) instanceof StallEntity found ? found : null;
		if (be == null) note("no shop item at " + at);
		else if (goods.length > 0) {
			for (int i = 0; i < goods.length; i++) be.stock().setItem(i, goods[i]);
			p.level().getBlockState(at).useWithoutItem(p.level(), p, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
			String no = Stalls.price(p, pack, price);
			if (no != null) note(goods[0] + ": " + no);
			p.closeContainer();
		}
		p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		p.setPos(was);
		return be;
	}
}
