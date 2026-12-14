package io.github.izuulo.umcm.config;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fi.dy.masa.malilib.config.ConfigUtils;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.config.IConfigHandler;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigHotkey;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigString;
import fi.dy.masa.malilib.hotkeys.IHotkey;
import fi.dy.masa.malilib.util.FileUtils;
import fi.dy.masa.malilib.util.data.json.JsonUtils;
import io.github.izuulo.umcm.Reference;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class UmcmConfigs implements IConfigHandler
{
	private static final String FILE = Reference.MOD_ID + ".json";

	private static final String GENERIC_KEY = Reference.MOD_ID + ".config.generic";

	public static class Generic
	{
		public static final ConfigHotkey OPEN_GUI = new ConfigHotkey("openMainMenu", "U,C", "Opens the Universal Config Manager menu").apply(GENERIC_KEY);
		public static final ConfigInteger BACKUP_RETENTION = new ConfigInteger("backupRetention", 10, 1, 100,
			"How many automatic backups to keep (oldest are deleted after each import)").apply(GENERIC_KEY);
		public static final ConfigBoolean EXPORT_SERVER_LIST = new ConfigBoolean("exportServerListByDefault", false,
			"Pre-select the multiplayer server list (servers.dat) when exporting").apply(GENERIC_KEY);
		public static final ConfigBoolean IMPORT_MACHINE_SPECIFIC = new ConfigBoolean("importMachineSpecificByDefault", false,
			"Pre-select hardware-specific vanilla settings (fullscreen, resolution, sound device, graphics backend) when importing").apply(GENERIC_KEY);
		public static final ConfigString EXPORT_DIRECTORY = new ConfigString("exportDirectory", "",
			"Folder new exports are saved to. Empty = .minecraft/umcm/exports").apply(GENERIC_KEY);
		public static final ConfigBoolean SHOW_STARTUP_REPORT = new ConfigBoolean("showStartupReport", true,
			"Show a message after an import that was completed during game startup").apply(GENERIC_KEY);

		public static final List<IHotkey> HOTKEYS = ImmutableList.of(OPEN_GUI);
		public static final List<IConfigBase> OPTIONS = ImmutableList.of(OPEN_GUI, BACKUP_RETENTION, EXPORT_DIRECTORY, EXPORT_SERVER_LIST,
			IMPORT_MACHINE_SPECIFIC, SHOW_STARTUP_REPORT);
	}

	@Override
	public void load()
	{
		Path file = FileUtils.getConfigDirectory().resolve(FILE);
		if (Files.isReadable(file))
		{
			JsonElement el = JsonUtils.parseJsonFile(file);
			if (el != null && el.isJsonObject())
			{
				ConfigUtils.readConfigBase(el.getAsJsonObject(), "Generic", Generic.OPTIONS);
			}
		}
	}

	@Override
	public void save()
	{
		Path dir = FileUtils.getConfigDirectory();
		try
		{
			Files.createDirectories(dir);
		}
		catch (java.io.IOException e)
		{
			Reference.LOGGER.error("Could not create config directory", e);
			return;
		}
		JsonObject root = new JsonObject();
		ConfigUtils.writeConfigBase(root, "Generic", Generic.OPTIONS);
		JsonUtils.writeJsonToFile(root, dir.resolve(FILE));
	}
}
