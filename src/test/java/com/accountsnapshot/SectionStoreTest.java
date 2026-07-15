package com.accountsnapshot;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class SectionStoreTest
{
	@Test
	public void sanitizesAccountNamesForDirectories()
	{
		assertEquals("My Account_", SectionStore.sanitize("My Account?"));
		assertEquals("unknown", SectionStore.sanitize(""));
	}
}
