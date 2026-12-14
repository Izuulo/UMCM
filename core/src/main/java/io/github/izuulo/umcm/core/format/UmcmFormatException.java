package io.github.izuulo.umcm.core.format;

import java.util.List;

/** The file is not a usable .umcm export. {@link #problems()} lists every issue found, for the user. */
public class UmcmFormatException extends Exception
{
	private final List<String> problems;

	public UmcmFormatException(List<String> problems)
	{
		super(String.join("; ", problems));
		this.problems = List.copyOf(problems);
	}

	public UmcmFormatException(String problem)
	{
		this(List.of(problem));
	}

	public List<String> problems()
	{
		return this.problems;
	}
}
