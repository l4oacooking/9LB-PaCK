package dev.season.test.show;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;

/** Shows that the studio works. */
public class Trial extends Studio {
	@Override protected void scenes() {
		scene("people", () -> {
			BlockPos at = ask(s -> top(s.overworld(), me(s).getBlockX(), me(s).getBlockZ()));
			camera(at.getX() - 6, at.getY() + 4, at.getZ() + 9, at.getX(), at.getY() + 1, at.getZ());
			BlockPos m = flat(at, 10);
			drawn();
			Actor a = actor("Nora", 0), b = actor("Milo", 7), c = actor("Zed", 12);
			server(s -> {
				a.at(m.getX() - 2, m.getY(), m.getZ(), 0).holds(Items.IRON_SWORD).wears(Items.IRON_HELMET, Items.IRON_CHESTPLATE, null, null);
				b.at(m.getX() + 2, m.getY(), m.getZ(), 0).watch(a.p);
				c.at(m.getX() + 6, m.getY(), m.getZ() - 6, 0).run(m.getX() - 6, m.getZ() + 2);
				note("actors " + a.p.position() + " " + b.p.position() + " me " + me(s).position());
			});
			wait(20);
			photo("people");
			server(s -> { a.p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, b.p.position()); a.walk(b.p.getX() - 1.5, b.p.getZ()); });
			wait(20);
			server(s -> { a.hit(b.p); note("c " + c.p.position() + " there " + c.there()); });
			wait(3);
			cmd("time set 12600");
			wait(20);
			photo("fight");
			open(() -> dev.season.client.phone.PhoneApps.get("bank").open().get());
			menu("bank");
		});
	}
}
