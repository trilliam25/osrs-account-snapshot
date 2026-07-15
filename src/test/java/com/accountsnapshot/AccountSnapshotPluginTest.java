package com.accountsnapshot;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public final class AccountSnapshotPluginTest
{
	private AccountSnapshotPluginTest() {}

	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(AccountSnapshotPlugin.class);
		RuneLite.main(args);
	}
}
