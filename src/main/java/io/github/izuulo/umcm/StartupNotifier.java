package io.github.izuulo.umcm;

import fi.dy.masa.malilib.gui.Message;
import fi.dy.masa.malilib.interfaces.IClientTickHandler;
import fi.dy.masa.malilib.util.InfoUtils;
import io.github.izuulo.umcm.config.UmcmConfigs;
import io.github.izuulo.umcm.core.UmcmPaths;
import io.github.izuulo.umcm.core.importing.PendingApplier;
import io.github.izuulo.umcm.core.report.ImportReport;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

/**
 * Once the game has fully started (title screen reached), checks whether mods kept the files UMCM wrote
 * during pre-launch, then tells the user how the import went.
 */
public class StartupNotifier implements IClientTickHandler
{
	private boolean done;

	@Override
	public void onClientTick(Minecraft mc)
	{
		if (this.done || !(io.github.izuulo.umcm.compat.McCompat.currentScreen(mc) instanceof TitleScreen || mc.level != null)) return;
		this.done = true;
		try
		{
			PendingApplier.StartupResult sr = UmcmPreLaunch.startupResult;
			if (sr != null && sr.recoveredCrash().isPresent())
			{
				InfoUtils.showGuiOrInGameMessage(Message.MessageType.WARNING, 15000,
					"umcm.message.recovered_crash", sr.recoveredCrash().get().label());
			}
			ImportReport report = PendingApplier.verifyAfterStartup(new UmcmPaths(FabricLoader.getInstance().getGameDir())).orElse(null);
			if (report == null) report = UmcmPreLaunch.startupReport();
			if (report != null && UmcmConfigs.Generic.SHOW_STARTUP_REPORT.getBooleanValue())
			{
				boolean ok = !"failed".equals(report.status);
				InfoUtils.showGuiOrInGameMessage(ok ? Message.MessageType.SUCCESS : Message.MessageType.ERROR, 15000,
					ok ? "umcm.message.startup_import_done" : "umcm.message.startup_import_failed", report.sourceName);
			}
		}
		catch (Exception e)
		{
			Reference.LOGGER.error("Post-startup verification failed", e);
		}
	}
}
