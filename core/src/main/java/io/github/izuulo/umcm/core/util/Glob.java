package io.github.izuulo.umcm.core.util;

import java.util.regex.Pattern;

/**
 * Minimal, platform-independent glob for forward-slash relative paths. Case-insensitive.
 * {@code **} matches across '/', {@code *} within one segment, {@code ?} one non-'/' char.
 */
public final class Glob
{
	private final String source;
	private final Pattern pattern;

	private Glob(String source, Pattern pattern)
	{
		this.source = source;
		this.pattern = pattern;
	}

	public static Glob of(String glob)
	{
		StringBuilder sb = new StringBuilder("^");
		for (int i = 0; i < glob.length(); i++)
		{
			char c = glob.charAt(i);
			if (c == '*')
			{
				if (i + 1 < glob.length() && glob.charAt(i + 1) == '*')
				{
					i++;
					// "**/" also matches zero directories
					if (i + 1 < glob.length() && glob.charAt(i + 1) == '/')
					{
						i++;
						sb.append("(?:.*/)?");
					}
					else
					{
						sb.append(".*");
					}
				}
				else
				{
					sb.append("[^/]*");
				}
			}
			else if (c == '?')
			{
				sb.append("[^/]");
			}
			else
			{
				sb.append(Pattern.quote(String.valueOf(c)));
			}
		}
		sb.append('$');
		return new Glob(glob, Pattern.compile(sb.toString(), Pattern.CASE_INSENSITIVE));
	}

	public boolean matches(String relPath)
	{
		return this.pattern.matcher(relPath).matches();
	}

	@Override
	public String toString()
	{
		return this.source;
	}
}
