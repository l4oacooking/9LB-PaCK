import java.nio.file.Path;
import java.util.Set;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;

/** Runs the unit tests check.cjs has compiled. */
public class RunTests {
	public static void main(String[] a) {
		SummaryGeneratingListener l = new SummaryGeneratingListener();
		LauncherFactory.create().execute(LauncherDiscoveryRequestBuilder.request().selectors(DiscoverySelectors.selectClasspathRoots(Set.of(Path.of(a[0])))).build(), l);
		var s = l.getSummary();
		s.getFailures().forEach(f -> { System.out.println("FAILED " + f.getTestIdentifier().getDisplayName() + ": " + f.getException()); for (var e : f.getException().getStackTrace()) if (e.getClassName().startsWith("dev.season")) System.out.println("    " + e); });
		System.out.println(s.getTestsSucceededCount() + " tests passed, " + s.getTestsFailedCount() + " failed, " + s.getTestsSkippedCount() + " skipped");
		System.exit(s.getTestsFailedCount() > 0 || s.getTestsFoundCount() == 0 ? 1 : 0);
	}
}
