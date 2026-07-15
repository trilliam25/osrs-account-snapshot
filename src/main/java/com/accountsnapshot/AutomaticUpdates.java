package com.accountsnapshot;

public enum AutomaticUpdates
{
	MANUAL_ONLY("Manual only"),
	ON_MEANINGFUL_UPDATES("After captures");

	private final String displayName;

	AutomaticUpdates(String displayName)
	{
		this.displayName = displayName;
	}

	@Override
	public String toString()
	{
		return displayName;
	}
}
