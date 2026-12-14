package io.github.izuulo.umcm.core.apply;

import java.io.IOException;

public class TransactionException extends IOException
{
	private final boolean rolledBack;

	public TransactionException(String message, Throwable cause, boolean rolledBack)
	{
		super(message, cause);
		this.rolledBack = rolledBack;
	}

	/** True if every file was restored to its state before the transaction. */
	public boolean rolledBack()
	{
		return this.rolledBack;
	}
}
