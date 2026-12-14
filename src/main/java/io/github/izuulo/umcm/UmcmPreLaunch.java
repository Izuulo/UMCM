package io.github.izuulo.umcm;

import io.github.izuulo.umcm.core.UmcmPaths;
import io.github.izuulo.umcm.core.importing.PendingApplier;
import io.github.izuulo.umcm.core.report.ImportReport;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/**
 * Runs before Minecraft reads options.txt and before any mod initializer reads its config. This is the only
 * reliable moment to apply configuration files of mods that have no reload API. Must not touch Minecraft
 * classes (they are not initialized yet).
 */
public class UmcmPreLaunch implements PreLaunchEntrypoint
{
	/** Result of the startup phase, shown to the user once the game is up. */
	public static volatile PendingApplier.StartupResult startupResult;

	@Override
	public void onPreLaunch()
	{
		UmcmPaths paths = new UmcmPaths(FabricLoader.getInstance().getGameDir());
		try
		{
			startupResult = PendingApplier.onStartup(paths);
			startupResult.recoveredCrash().ifPresent(j -> Reference.LOGGER.warn(
				"Rolled back an interrupted operation '{}' (backup {})", j.label(), j.backupId()));
			startupResult.report().ifPresent(r -> Reference.LOGGER.info(
				"Applied staged import '{}': status {}, {}", r.sourceName, r.status, r.counts()));
		}
		catch (Throwable t)
		{
			// Never prevent the game from starting.
			Reference.LOGGER.error("Applying the staged configuration import failed", t);
		}
	}

	public static ImportReport startupReport()
	{
		PendingApplier.StartupResult r = startupResult;
		return r == null ? null : r.report().orElse(null);
	}
}
