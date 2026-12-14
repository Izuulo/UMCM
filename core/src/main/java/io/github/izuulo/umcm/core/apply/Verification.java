package io.github.izuulo.umcm.core.apply;

/** The result of checking whether an applied setting actually took effect. */
public record Verification(String entryId, String path, String key, Status status, String message)
{
	public enum Status
	{
		/** The running game / mod holds exactly the imported value. */
		VERIFIED,
		/** The game accepted the setting but changed the value (clamped, normalized, or rejected). */
		ADJUSTED,
		/** This instance does not know the setting (e.g. a keybind of a mod that is not installed). */
		NOT_RECOGNIZED,
		/** Written, but there is no way to confirm it took effect (yet). */
		UNVERIFIED,
		FAILED
	}
}
