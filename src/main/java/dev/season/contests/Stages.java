package dev.season.contests;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.season.Season;
import dev.season.api.Net;
import dev.season.api.Store;
import dev.season.contests.Msg.Said;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/** Where the stages are, and the showcase screens around them. */
public final class Stages {
	/** So far from the stage somebody still sits in the hall, and a screen still belongs to it. */
	public static final int HALL = 64;

	/** A stage plate somebody has put down. */
	public record Stage(GlobalPos at, String name) {
		static final Codec<Stage> CODEC = RecordCodecBuilder.create(i -> i.group(GlobalPos.CODEC.fieldOf("at").forGetter(Stage::at), Codec.STRING.optionalFieldOf("name", "Stage").forGetter(Stage::name)).apply(i, Stage::new));
	}

	private static final Store<List<Stage>> STAGES = new Store<>("contests_stages", Stage.CODEC.listOf(), List::of);
	/** Plates and panels that have just come into the world, by hand, with their chunk or out of a tour truck. Looked at a moment later, when they know everything about themselves. */
	private static final List<BlockEntity> NEW = new ArrayList<>();
	/** Panels a show is on, and the tick in which it was last there. */
	private static final Map<ScreenBlockEntity, Integer> LIVE = new IdentityHashMap<>();
	/** A show paints its screens every second. What it has not painted for this many ticks is no longer one of them. */
	private static final int LEFT_ALONE = 60;

	private Stages() {}

	public static List<Stage> all(MinecraftServer server) { return STAGES.get(server); }
	static Stage at(MinecraftServer server, GlobalPos at) { return all(server).stream().filter(s -> s.at.equals(at)).findFirst().orElse(null); }

	/** The worlds of tournaments are only copies: a stage plate in them is not a stage. */
	private static boolean real(Level level) { return !level.dimension().identifier().getNamespace().equals(Season.ID); }

	/** Remembers a stage, or its new name. */
	static void put(ServerLevel level, BlockPos pos, String name) {
		if (!real(level)) return;
		GlobalPos at = GlobalPos.of(level.dimension(), pos.immutable());
		Stage old = at(level.getServer(), at), now = new Stage(at, name);
		if (now.equals(old)) return;
		List<Stage> all = new ArrayList<>(all(level.getServer()));
		if (old == null) all.add(now); else all.set(all.indexOf(old), now);
		STAGES.set(level.getServer(), List.copyOf(all));
		Backstage.changed(level.getServer());
	}

	static void gone(MinecraftServer server, GlobalPos at) {
		if (at(server, at) == null) return;
		STAGES.set(server, all(server).stream().filter(s -> !s.at.equals(at)).toList());
		Backstage.stageGone(server, at);
	}

	/** Once a second. Looks only at what is loaded. */
	static void check(MinecraftServer server) {
		// Plates that were taken away in a way no block hears about.
		for (Stage s : all(server)) {
			ServerLevel level = server.getLevel(s.at.dimension());
			if (level == null || there(level, s.at.pos()) && !level.getBlockState(s.at.pos()).is(Contests.STAGE)) gone(server, s.at);
		}
		List<BlockEntity> fresh = List.copyOf(NEW);
		NEW.clear();
		for (BlockEntity be : fresh) {
			if (be.isRemoved() || !(be.getLevel() instanceof ServerLevel level) || level.getBlockEntity(be.getBlockPos()) != be) continue;
			if (be instanceof StageBlockEntity s) put(level, s.getBlockPos(), s.name());
			// A show is not saved, but the light of it is. While a part of the wall is not loaded nobody can say how large the screen is.
			else if (be instanceof ScreenBlockEntity s && (s.own() != null || be.getBlockState().getValue(ScreenBlock.LIT)) && !tidy(level, be.getBlockPos())) NEW.add(be);
		}
		// Another stage was put down nearer to the screen, or the show has moved: its picture must not stay there for ever.
		for (ScreenBlockEntity be : List.copyOf(LIVE.keySet())) {
			if (be.isRemoved()) LIVE.remove(be);
			else if (server.getTickCount() - LIVE.get(be) > LEFT_ALONE && be.getLevel() instanceof ServerLevel level) { be.live(null); tidy(level, be.getBlockPos()); }
		}
	}

	static void arrived(BlockEntity be) { if (be instanceof StageBlockEntity || be instanceof ScreenBlockEntity) NEW.add(be); }
	/** The world is closed; another one may be opened in the same game. */
	static void forget() { NEW.clear(); LIVE.clear(); }
	/** @param on whether a show paints on this panel right now */
	static void live(MinecraftServer server, ScreenBlockEntity be, boolean on) { if (on) LIVE.put(be, server.getTickCount()); else LIVE.remove(be); }

	// ---- screens ----

	/** The screen the panel at {@code pos} belongs to. Also works in the players' games. */
	public static Wall.Area area(Level level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (!state.is(Contests.SCREEN)) return new Wall.Area(0, 0, 1, 1);
		Direction front = state.getValue(ScreenBlock.FACING), right = right(front);
		return Wall.around((r, u) -> panel(level, pos.relative(right, r).above(u), front));
	}
	/** Where the right is for somebody who looks at the front. */
	public static Direction right(Direction front) { return front.getCounterClockWise(); }
	static boolean panel(Level level, BlockPos at, Direction front) {
		if (!there(level, at)) return false;
		BlockState s = level.getBlockState(at);
		return s.is(Contests.SCREEN) && s.getValue(ScreenBlock.FACING) == front;
	}
	/** Without making the game load anything. */
	private static boolean there(Level level, BlockPos at) { return level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4) != null; }

	/** The panel in the lower left corner: it holds the picture of the whole screen. The place itself if there is no panel any more. */
	public static BlockPos corner(Level level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (!state.is(Contests.SCREEN)) return pos;
		Wall.Area a = area(level, pos);
		return pos.relative(right(state.getValue(ScreenBlock.FACING)), a.left()).above(a.bottom());
	}

	private static List<ScreenBlockEntity> panels(Level level, BlockPos corner, Wall.Area size) {
		List<ScreenBlockEntity> out = new ArrayList<>();
		Direction right = right(level.getBlockState(corner).getValue(ScreenBlock.FACING));
		for (int u = 0; u < size.height(); u++) for (int r = 0; r < size.width(); r++) if (level.getBlockEntity(corner.relative(right, r).above(u)) instanceof ScreenBlockEntity be) out.add(be);
		return out;
	}

	/** After a wall has changed: in each of its screens the picture moves into the corner, and all panels glow or none does. False if that has to wait, because a part of the wall is not loaded. */
	static boolean tidy(ServerLevel level, BlockPos pos) {
		if (!there(level, pos)) return true;
		BlockState state = level.getBlockState(pos);
		if (!state.is(Contests.SCREEN)) return true;
		Direction front = state.getValue(ScreenBlock.FACING), right = right(front);
		boolean[] hole = {false};
		List<Wall.Area> screens = Wall.all((r, u) -> {
			BlockPos at = pos.relative(right, r).above(u);
			if (!there(level, at)) hole[0] = true;
			return panel(level, at, front);
		});
		if (hole[0]) return false;
		for (Wall.Area a : screens) {
			List<ScreenBlockEntity> all = panels(level, pos.relative(right, a.left()).above(a.bottom()), a);
			if (all.isEmpty()) continue;
			ScreenBlockEntity first = all.getFirst();
			for (ScreenBlockEntity be : all) {
				if (be == first) continue;
				if (first.own() == null) first.own(be.own());
				if (first.live() == null) first.live(be.live());
				be.own(null);
				be.live(null);
			}
			glow(level, all, first.shown() != null);
		}
		return true;
	}

	private static void glow(Level level, List<ScreenBlockEntity> all, boolean on) {
		for (ScreenBlockEntity be : all) {
			BlockState s = level.getBlockState(be.getBlockPos());
			if (s.is(Contests.SCREEN) && s.getValue(ScreenBlock.LIT) != on) level.setBlock(be.getBlockPos(), s.setValue(ScreenBlock.LIT, on), Block.UPDATE_CLIENTS);
		}
	}

	/** What somebody has put on this screen. Null = nothing any more. */
	public static void own(ServerLevel level, BlockPos pos, Slide slide) {
		tidy(level, pos);
		if (level.getBlockEntity(corner(level, pos)) instanceof ScreenBlockEntity be) be.own(slide);
		tidy(level, pos);
	}

	/** Whether a show uses this screen. */
	static boolean busy(ServerLevel level, BlockPos pos) { return level.getBlockEntity(corner(level, pos)) instanceof ScreenBlockEntity be && be.live() != null; }

	private static List<ScreenBlockEntity> around(ServerLevel level, BlockPos stage) {
		List<ScreenBlockEntity> out = new ArrayList<>();
		for (int x = stage.getX() - HALL >> 4; x <= stage.getX() + HALL >> 4; x++) for (int z = stage.getZ() - HALL >> 4; z <= stage.getZ() + HALL >> 4; z++) {
			LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
			if (chunk != null) for (BlockEntity be : chunk.getBlockEntities().values()) if (be instanceof ScreenBlockEntity s && !s.isRemoved() && belongs(level, s.getBlockPos(), stage)) out.add(s);
		}
		return out;
	}
	/** Between two stages every screen belongs to the nearer one. */
	private static boolean belongs(ServerLevel level, BlockPos screen, BlockPos stage) {
		double far = screen.distSqr(stage);
		// Exactly in the middle one of them must give way, or two shows would take turns on it.
		return far <= HALL * HALL && all(level.getServer()).stream().noneMatch(s -> s.at.dimension() == level.dimension() && (screen.distSqr(s.at.pos()) < far || screen.distSqr(s.at.pos()) == far && s.at.pos().asLong() < stage.asLong()));
	}

	/** Shows this on all screens of the stage; null = the show is over, and what was there before comes back. */
	static void show(MinecraftServer server, GlobalPos stage, Slide slide) {
		ServerLevel level = server.getLevel(stage.dimension());
		if (level == null) return;
		for (ScreenBlockEntity be : around(level, stage.pos())) {
			boolean corner = corner(level, be.getBlockPos()).equals(be.getBlockPos()), was = be.shown() != null;
			be.live(corner ? slide : null);
			if (corner && was != (be.shown() != null)) glow(level, panels(level, be.getBlockPos(), area(level, be.getBlockPos())), !was);
		}
	}

	// ---- the menus of the blocks ----

	static void change(Msg.Block m, ServerPlayer p) {
		if (!Net.near(p, m.at()) || !Backstage.free(p)) return;
		String no = change(p.level(), m, p);
		if (no != null) Net.send(p, new Said(no, true, 0));
	}
	/** Returns why not, or null. */
	public static String change(ServerLevel level, Msg.Block m, ServerPlayer p) {
		String text = Words.clean(m.text(), m.what() == Msg.Block.What.NAME ? Words.TITLE : Words.LINE);
		BlockEntity be = level.getBlockEntity(m.at());
		if (m.what() == Msg.Block.What.NAME) {
			if (!(be instanceof StageBlockEntity stage)) return "The stage plate is gone.";
			if (text.isEmpty()) return "A stage needs a name.";
			stage.name(text);
			put(level, m.at(), text);
			return null;
		}
		if (!(be instanceof ScreenBlockEntity)) return "The screen is gone.";
		if (busy(level, m.at())) return "A show is running on this screen.";
		Slide old = level.getBlockEntity(corner(level, m.at())) instanceof ScreenBlockEntity c ? c.own() : null;
		ItemStack thing = old == null ? ItemStack.EMPTY : old.thing();
		switch (m.what()) {
			case SHOW_HAND -> {
				ItemStack hand = p.getMainHandItem().isEmpty() ? p.getOffhandItem() : p.getMainHandItem();
				if (hand.isEmpty()) return "Take a photo or a thing into your hand first.";
				own(level, m.at(), Slide.still(Slide.copy(hand), text));
			}
			case WRITE -> own(level, m.at(), thing.isEmpty() && text.isEmpty() ? null : Slide.still(thing, text));
			default -> own(level, m.at(), null);
		}
		return null;
	}
}
