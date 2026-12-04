package com.musicplayer.client.gui;

import java.awt.FileDialog;
import java.awt.Frame;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opens the operating system's own file picker for choosing songs to import.
 *
 * <p>On Windows the native dialog is shown by a short PowerShell helper: an AWT
 * window inside the game process frequently never appears, while a separate
 * process always does. Other systems fall back to AWT.
 */
public final class MusicFileDialog {
	private static final Logger LOGGER = LoggerFactory.getLogger("musicplayer");
	private static final String WINDOWS_FILTER = "Music|*.mp3;*.ogg;*.wav|All files|*.*";

	private MusicFileDialog() {
	}

	/** Blocks until the player picks files or cancels. Call it off the render thread. */
	public static List<Path> choose() {
		if (isWindows()) {
			List<Path> chosen = chooseWithPowerShell();

			if (!chosen.isEmpty()) {
				return chosen;
			}

			LOGGER.info("Windows picker returned nothing, trying the AWT dialog");
		}

		return chooseWithAwt();
	}

	private static boolean isWindows() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
	}

	private static List<Path> chooseWithPowerShell() {
		List<Path> chosen = new ArrayList<>();
		String script = "Add-Type -AssemblyName System.Windows.Forms;"
				+ "$d = New-Object System.Windows.Forms.OpenFileDialog;"
				+ "$d.Multiselect = $true;"
				+ "$d.Title = 'Choose music files';"
				+ "$d.Filter = '" + WINDOWS_FILTER + "';"
				+ "if ($d.ShowDialog() -eq [System.Windows.Forms.DialogResult]::OK) {"
				+ "  foreach ($f in $d.FileNames) { Write-Output $f } }";

		try {
			ProcessBuilder builder = new ProcessBuilder("powershell.exe", "-NoProfile", "-STA", "-Command", script);
			builder.redirectErrorStream(false);
			Process process = builder.start();
			String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
			process.waitFor();

			for (String line : output.split("\\R")) {
				String trimmed = line.trim();

				if (!trimmed.isEmpty() && isSupported(trimmed)) {
					chosen.add(Path.of(trimmed));
				}
			}
		} catch (Throwable throwable) {
			LOGGER.warn("Could not open the Windows file picker: {}", throwable.toString());
		}

		return chosen;
	}

	private static List<Path> chooseWithAwt() {
		List<Path> chosen = new ArrayList<>();

		try {
			FileDialog dialog = new FileDialog((Frame) null, "Choose music files", FileDialog.LOAD);
			dialog.setMultipleMode(true);
			dialog.setFilenameFilter((directory, name) -> isSupported(name));
			dialog.setVisible(true);

			File[] files = dialog.getFiles();

			if (files != null) {
				for (File file : files) {
					if (file != null && file.isFile() && isSupported(file.getName())) {
						chosen.add(file.toPath());
					}
				}
			}

			dialog.dispose();
		} catch (Throwable throwable) {
			LOGGER.warn("Could not open the AWT file picker: {}", throwable.toString());
		}

		return chosen;
	}

	private static boolean isSupported(String name) {
		String lower = name.toLowerCase(Locale.ROOT);
		return lower.endsWith(".ogg") || lower.endsWith(".wav") || lower.endsWith(".mp3");
	}
}
