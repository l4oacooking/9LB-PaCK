package dev.season.games;

import dev.season.arena.Match;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;

/**
 * Colours the names above the heads, or hides them: a name can be seen through walls, and that would end every hide and seek.
 * The game does that with teams. These exist on the players' screens only, the world's own scoreboard never hears of them, so nothing can stay behind.
 */
final class Names {
	private final Match match;
	private final PlayerTeam team;
	private final boolean visible;
	private final Set<UUID> told = new HashSet<>();

	Names(Match match, String id, ChatFormatting colour, boolean visible) {
		this.match = match;
		this.visible = visible;
		team = new PlayerTeam(new Scoreboard(), "season_games_" + id);
		team.setColor(colour);
		team.setNameTagVisibility(visible ? Team.Visibility.ALWAYS : Team.Visibility.NEVER);
		team.setSeeFriendlyInvisibles(false);
	}

	/** Everybody inside sees these players in this team now, and nobody else in it. Hidden names are only hidden from those who play; whoever watches may see them. */
	void show(Collection<UUID> members) {
		team.getPlayers().clear();
		for (UUID id : members) { ServerPlayer p = Cues.find(match, id); if (p != null) team.getPlayers().add(p.getScoreboardName()); }
		for (ServerPlayer p : visible ? match.everyone() : match.alive()) tell(p);
	}

	void tell(ServerPlayer p) {
		if (!told.add(p.getUUID())) p.connection.send(ClientboundSetPlayerTeamPacket.createRemovePacket(team));
		p.connection.send(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(team, true));
	}

	void clear(ServerPlayer p) { if (told.remove(p.getUUID())) p.connection.send(ClientboundSetPlayerTeamPacket.createRemovePacket(team)); }
}
