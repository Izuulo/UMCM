package io.github.izuulo.umcm.gui;

import io.github.izuulo.umcm.Reference;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * Opens folders and reveals files in the OS file manager (Finder / Explorer / the Linux default).
 * Plain Java on purpose: identical on every Minecraft version (vanilla's helper differs between 1.21.x and 26.x
 * and cannot highlight a file).
 */
public final class SystemFiles
{
	private static final String OS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);

	private SystemFiles() {}

	public static void openFolder(Path dir)
	{
		try
		{
			Files.createDirectories(dir);
		}
		catch (IOException e)
		{
			Reference.LOGGER.warn("Could not create {}", dir, e);
		}
		Path abs = dir.toAbsolutePath().normalize();
		if (OS.contains("mac")) run(List.of("open", abs.toString()));
		else if (OS.contains("win")) run(List.of("explorer.exe", abs.toString()));
		else run(List.of("xdg-open", abs.toString()));
	}

	/** Opens the file's folder with the file selected (Linux file managers can't select: opens the folder). */
	public static void revealFile(Path file)
	{
		Path abs = file.toAbsolutePath().normalize();
		if (!Files.exists(abs))
		{
			openFolder(abs.getParent());
			return;
		}
		if (OS.contains("mac")) run(List.of("open", "-R", abs.toString()));
		else if (OS.contains("win")) run(List.of("explorer.exe", "/select," + abs));
		else run(List.of("xdg-open", abs.getParent().toString()));
	}

	/** Standard places users keep files they download or want to find again. */
	public static Path downloads()
	{
		return Path.of(System.getProperty("user.home"), "Downloads");
	}

	public static Path desktop()
	{
		return Path.of(System.getProperty("user.home"), "Desktop");
	}

	/**
	 * Shows the operating system's folder picker (Finder / Windows / zenity or kdialog). The callback runs on the
	 * game thread with the chosen folder, or not at all if the user cancels. {@code onUnavailable} runs if no
	 * picker could be shown.
	 */
	public static void chooseFolder(String prompt, Path initial, java.util.function.Consumer<Path> onChosen, Runnable onUnavailable)
	{
		String init = existingDir(initial).toString();
		List<List<String>> attempts;
		if (OS.contains("mac"))
		{
			attempts = List.of(List.of("osascript", "-e", "POSIX path of (choose folder with prompt " + q(prompt)
				+ " default location (POSIX file " + q(init) + "))"));
		}
		else if (OS.contains("win"))
		{
			attempts = List.of(List.of("powershell.exe", "-NoProfile", "-STA", "-Command",
				"Add-Type -AssemblyName System.Windows.Forms; $o = New-Object System.Windows.Forms.Form -Property @{TopMost=$true};"
					+ "$d = New-Object System.Windows.Forms.FolderBrowserDialog; $d.Description = " + ps(prompt) + "; $d.SelectedPath = " + ps(init) + ";"
					+ "if ($d.ShowDialog($o) -eq 'OK') { $d.SelectedPath }"));
		}
		else
		{
			attempts = List.of(List.of("zenity", "--file-selection", "--directory", "--title=" + prompt, "--filename=" + init + "/"),
				List.of("kdialog", "--getexistingdirectory", init, "--title", prompt));
		}
		pick(attempts, onChosen, onUnavailable);
	}

	/** Like {@link #chooseFolder}, for picking one file (filtered to {@code extension} where the OS supports it). */
	public static void chooseFile(String prompt, Path initialDir, String extension, java.util.function.Consumer<Path> onChosen, Runnable onUnavailable)
	{
		String init = existingDir(initialDir).toString();
		List<List<String>> attempts;
		if (OS.contains("mac"))
		{
			attempts = List.of(List.of("osascript", "-e", "POSIX path of (choose file with prompt " + q(prompt)
				+ " default location (POSIX file " + q(init) + "))"));
		}
		else if (OS.contains("win"))
		{
			attempts = List.of(List.of("powershell.exe", "-NoProfile", "-STA", "-Command",
				"Add-Type -AssemblyName System.Windows.Forms; $o = New-Object System.Windows.Forms.Form -Property @{TopMost=$true};"
					+ "$d = New-Object System.Windows.Forms.OpenFileDialog; $d.Title = " + ps(prompt) + "; $d.InitialDirectory = " + ps(init) + ";"
					+ "$d.Filter = 'UMCM export (*." + extension + ")|*." + extension + "|All files (*.*)|*.*';"
					+ "if ($d.ShowDialog($o) -eq 'OK') { $d.FileName }"));
		}
		else
		{
			attempts = List.of(List.of("zenity", "--file-selection", "--title=" + prompt, "--filename=" + init + "/",
					"--file-filter=UMCM export | *." + extension, "--file-filter=All files | *"),
				List.of("kdialog", "--getopenfilename", init, "*." + extension, "--title", prompt));
		}
		pick(attempts, onChosen, onUnavailable);
	}

	private static void pick(List<List<String>> attempts, java.util.function.Consumer<Path> onChosen, Runnable onUnavailable)
	{
		Thread t = new Thread(() -> {
			for (List<String> cmd : attempts)
			{
				try
				{
					Process p = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
					String out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim();
					p.waitFor();
					// Non-zero exit with no output = the user cancelled: do nothing.
					if (!out.isEmpty())
					{
						Path chosen = Path.of(out);
						net.minecraft.client.Minecraft.getInstance().execute(() -> onChosen.accept(chosen));
					}
					return;
				}
				catch (IOException e)
				{
					// Tool not installed: try the next one.
				}
				catch (InterruptedException e)
				{
					Thread.currentThread().interrupt();
					return;
				}
			}
			net.minecraft.client.Minecraft.getInstance().execute(onUnavailable);
		}, "UMCM file picker");
		t.setDaemon(true);
		t.start();
	}

	private static Path existingDir(Path p)
	{
		Path cur = p == null ? null : p.toAbsolutePath().normalize();
		while (cur != null && !Files.isDirectory(cur)) cur = cur.getParent();
		return cur != null ? cur : Path.of(System.getProperty("user.home"));
	}

	/** AppleScript string literal. */
	private static String q(String s)
	{
		return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
	}

	/** PowerShell single-quoted literal. */
	private static String ps(String s)
	{
		return "'" + s.replace("'", "''") + "'";
	}

	private static void run(List<String> cmd)
	{
		Thread t = new Thread(() -> {
			try
			{
				new ProcessBuilder(cmd).redirectErrorStream(true).start();
			}
			catch (IOException e)
			{
				Reference.LOGGER.warn("Could not open the file manager ({})", cmd, e);
			}
		}, "UMCM file manager");
		t.setDaemon(true);
		t.start();
	}
}
