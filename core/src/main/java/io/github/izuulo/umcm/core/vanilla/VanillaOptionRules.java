package io.github.izuulo.umcm.core.vanilla;

import java.util.Set;

/**
 * Classification of {@code options.txt} keys, derived from {@code net.minecraft.client.Options}
 * (26.4: {@code processDumpedOptions} / {@code processOptions}). Unknown keys (e.g. added in a later
 * version, or by mods that piggy-back on options.txt) are treated as portable preferences in group OTHER.
 */
public final class VanillaOptionRules
{
	public enum Transfer
	{
		/** A user preference: transferred by default. */
		PORTABLE,
		/** Depends on this machine's hardware/OS/display: only transferred if the user opts in. */
		MACHINE_SPECIFIC,
		/** Instance state or personal data: never exported. */
		NEVER
	}

	private static final Set<String> NEVER = Set.of(
		"version", // handled separately (data version)
		"lastServer", "tutorialStep", "joinedFirstServer", "skipMultiplayerWarning", "onboardAccessibility",
		"startedCleanly", "incompatibleResourcePacks"
	);

	private static final Set<String> MACHINE = Set.of(
		"fullscreen", "exclusiveFullscreen", "fullscreenResolution", "overrideWidth", "overrideHeight",
		"soundDevice", "preferredGraphicsBackend", "preferDXGIPresent", "macFullscreenMenuVisibility",
		"glDebugVerbosity", "syncChunkWrites", "useNativeTransport"
	);

	private static final Set<String> VIDEO = Set.of(
		"ao", "biomeBlendRadius", "chunkSectionFadeInTime", "cutoutLeaves", "enableVsync", "entityDistanceScaling",
		"entityShadows", "fov", "gamma", "graphicsPreset", "prioritizeChunkUpdates", "guiScale", "debugGuiScale",
		"maxAnisotropyBit", "textureFiltering", "maxFps", "improvedFog", "improvedTransparency", "inactivityFpsLimit",
		"mipmapLevels", "particles", "renderClouds", "cloudRange", "renderDistance", "simulationDistance",
		"vignette", "weatherRadius", "bobView", "attackIndicator", "showAutosaveIndicator",
		"fullscreen", "exclusiveFullscreen", "fullscreenResolution", "overrideWidth", "overrideHeight",
		"preferredGraphicsBackend", "preferDXGIPresent", "macFullscreenMenuVisibility"
	);

	private static final Set<String> AUDIO = Set.of("soundDevice", "directionalAudio", "showSubtitles", "musicToast", "musicFrequency");

	private static final Set<String> CONTROLS = Set.of(
		"autoJump", "rotateWithMinecart", "discrete_mouse_scroll", "invertXMouse", "invertYMouse", "toggleCrouch",
		"toggleSprint", "toggleAttack", "toggleUse", "sprintWindow", "mouseSensitivity", "mouseWheelSensitivity",
		"allowCursorChanges", "quitShortcuts", "ctrlClickEmulatesRightClick", "operatorItemsTab"
	);

	private static final Set<String> CHAT = Set.of(
		"chatColors", "chatLinks", "chatLinksPrompt", "chatVisibility", "chatOpacity", "chatLineSpacing",
		"chatHeightFocused", "chatHeightUnfocused", "chatDelay", "chatScale", "chatWidth", "autoSuggestions",
		"hideMatchedNames", "onlyShowSecureChat", "saveChatDrafts", "backgroundForChatOnly"
	);

	private static final Set<String> ACCESSIBILITY = Set.of(
		"narrator", "narratorHotkey", "highContrast", "highContrastBlockOutline", "screenEffectScale",
		"fovEffectScale", "darknessEffectScale", "glintSpeed", "glintStrength", "damageTiltStrength",
		"hideLightningFlashes", "hideSplashTexts", "darkMojangStudiosBackground", "notificationDisplayTime",
		"panoramaScrollSpeed", "menuBackgroundBlurriness", "textBackgroundOpacity", "reducedDebugInfo"
	);

	private static final Set<String> LANGUAGE = Set.of("lang", "forceUnicodeFont", "japaneseGlyphVariants");

	private VanillaOptionRules() {}

	public static Transfer transfer(String key)
	{
		if (NEVER.contains(key)) return Transfer.NEVER;
		if (MACHINE.contains(key)) return Transfer.MACHINE_SPECIFIC;
		return Transfer.PORTABLE;
	}

	public static OptionGroup group(String key)
	{
		if (key.startsWith("key_")) return OptionGroup.CONTROLS;
		if (key.startsWith("soundCategory_")) return OptionGroup.AUDIO;
		if (key.startsWith("modelPart_") || key.equals("mainHand")) return OptionGroup.SKIN;
		if (key.equals("resourcePacks")) return OptionGroup.RESOURCE_PACKS;
		if (VIDEO.contains(key)) return OptionGroup.VIDEO;
		if (AUDIO.contains(key)) return OptionGroup.AUDIO;
		if (CONTROLS.contains(key)) return OptionGroup.CONTROLS;
		if (CHAT.contains(key)) return OptionGroup.CHAT;
		if (ACCESSIBILITY.contains(key)) return OptionGroup.ACCESSIBILITY;
		if (LANGUAGE.contains(key)) return OptionGroup.LANGUAGE;
		return OptionGroup.OTHER;
	}
}
