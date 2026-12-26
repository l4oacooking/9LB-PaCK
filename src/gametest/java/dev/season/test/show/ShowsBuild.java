package dev.season.test.show;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Builds stages from words. x is to the right of somebody who looks at the stage, z goes from the stage to the people, y 0 is the first block above the ground. The whole thing can be turned. */
final class ShowsBuild {
	final ServerLevel l;
	final BlockPos o;
	/** Quarter turns: 0 = the stage looks south, 1 = east, 2 = north, 3 = west. */
	final int turns;
	final Random random = new Random(11);
	private final Map<String, BlockState> states = new HashMap<>();
	private final List<BlockPos> joining = new ArrayList<>();
	private static final Pattern FACING = Pattern.compile("(facing|axis)=(\\w+)");
	private static final List<String> ROUND = List.of("south", "east", "north", "west");

	ShowsBuild(ServerLevel l, BlockPos o, int turns) { this.l = l; this.o = o; this.turns = turns; }

	BlockPos at(int x, int y, int z) { for (int i = 0; i < turns; i++) { int a = x; x = z; z = -a; } return o.offset(x, y, z); }
	/** 0 is the middle of block 0, sideways. */
	Vec3 vec(double x, double y, double z) { for (int i = 0; i < turns; i++) { double a = x; x = z; z = -a; } return new Vec3(o.getX() + .5 + x, o.getY() + y, o.getZ() + .5 + z); }
	/** 0 looks at the people, 180 at the stage, 90 to the left of somebody who looks at the stage. */
	float yaw(float y) { return y - 90 * turns; }

	private String turned(String name) {
		Matcher m = FACING.matcher(name);
		StringBuilder out = new StringBuilder();
		while (m.find()) {
			String to = m.group(2);
			if (m.group(1).equals("axis")) { if (turns % 2 == 1 && !to.equals("y")) to = to.equals("x") ? "z" : "x"; }
			else if (ROUND.contains(to)) to = ROUND.get((ROUND.indexOf(to) + turns) % 4);
			m.appendReplacement(out, m.group(1) + "=" + to);
		}
		return m.appendTail(out).toString();
	}
	private static String mirrored(String name) { return name.replace("facing=east", "facing=#").replace("facing=west", "facing=east").replace("facing=#", "facing=west"); }

	BlockState b(String name) {
		return states.computeIfAbsent(name, n -> {
			try { return BlockStateParser.parseForBlock(l.registryAccess().lookupOrThrow(Registries.BLOCK), turned(n), false).blockState(); }
			catch (CommandSyntaxException e) { throw new IllegalArgumentException(n + ": " + e.getMessage()); }
		});
	}
	void set(int x, int y, int z, String name) {
		BlockPos p = at(x, y, z);
		BlockState s = b(name);
		l.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		if (BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().matches(".*(fence|pane|bars|_wall|cinema_seat|stairs)")) joining.add(p);
	}
	/** One of several blocks, by chance. */
	void any(int x, int y, int z, String... names) { set(x, y, z, names[random.nextInt(names.length)]); }
	void two(int x, int y, int z, String name) { set(x, y, z, name); set(-x, y, z, mirrored(name)); }
	void fill(int x1, int y1, int z1, int x2, int y2, int z2, String name) {
		for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) set(x, y, z, name);
	}
	void both(int x1, int y1, int z1, int x2, int y2, int z2, String name) { fill(x1, y1, z1, x2, y2, z2, name); fill(-x1, y1, z1, -x2, y2, z2, mirrored(name)); }
	/** Light that cannot be seen itself. */
	void glow(int x, int y, int z, int strength) { if (l.getBlockState(at(x, y, z)).isAir()) set(x, y, z, "light[level=" + strength + "]"); }
	/** A block that is three wide. */
	void booth(int x, int y, int z) {
		set(x, y, z, "groovebox:dj_booth[facing=south,part=center]");
		set(x + 1, y, z, "groovebox:dj_booth[facing=south,part=right]");
		set(x - 1, y, z, "groovebox:dj_booth[facing=south,part=left]");
	}
	void join() {
		for (BlockPos p : joining) {
			BlockState s = l.getBlockState(p), now = Block.updateFromNeighbourShapes(s, l, p);
			if (now != s) l.setBlock(p, now, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
		joining.clear();
	}

	void run(String command) { l.getServer().getCommands().performPrefixedCommand(l.getServer().createCommandSourceStack().withSuppressedOutput(), command); }
	void feature(int x, int z, String what) { BlockPos p = Studio.top(l, at(x, 0, z).getX(), at(x, 0, z).getZ()); run("place feature " + what + " " + p.getX() + " " + p.getY() + " " + p.getZ()); }

	/** Somebody for the back rows: Minecraft's own mannequin. look: 0 to 17 like the test players. @param tag to find them again @param hat an item with components as in commands, or empty */
	void fan(double x, double y, double z, float yaw, int look, String tag, String hat) {
		UUID id = UUID.randomUUID();
		while (Math.floorMod(id.hashCode(), 18) != look) id = UUID.randomUUID();
		long a = id.getMostSignificantBits(), c = id.getLeastSignificantBits();
		Vec3 v = vec(x, y, z);
		run(String.format(java.util.Locale.ROOT, "summon minecraft:mannequin %.3f %.3f %.3f {Rotation:[%.1ff,0f],Tags:[\"%s\"],immovable:true,hide_description:true,Invulnerable:1b,profile:{name:\"Fan\",id:[I;%d,%d,%d,%d]}%s}",
			v.x, v.y, v.z, yaw(yaw), tag, (int) (a >> 32), (int) a, (int) (c >> 32), (int) c, hat.isEmpty() ? "" : ",equipment:{head:" + hat + "}"));
	}
}
