import java.nio.file.*;
import net.minecraft.client.renderer.block.model.BlockModel;

/** Reads every block and item model with Minecraft's own reader: node outside.cjs <project> Models.java <project>/src/main/resources/assets/<id>/models */
public class Models {
	public static void main(String[] a) throws Exception {
		int read = 0, refused = 0;
		try (var all = Files.walk(Path.of(a[0]))) {
			for (Path p : all.filter(f -> f.toString().endsWith(".json")).toList()) {
				read++;
				try (var r = Files.newBufferedReader(p)) {
					BlockModel.fromStream(r);
				} catch (Throwable e) {
					refused++;
					System.out.println(p.getFileName() + ": " + e);
				}
			}
		}
		System.out.println(read + " models read, " + refused + " refused");
		if (refused > 0) System.exit(1);
	}
}
