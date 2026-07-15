package com.accountsnapshot;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SnapshotServiceTest
{
	@Test
	public void filtersCompletedAndIncompleteStatesWithoutMutatingCanonicalData()
	{
		JsonObject canonical = new JsonObject();
		canonical.addProperty("Quest A", "completed");
		canonical.addProperty("Quest B", "in_progress");
		canonical.addProperty("Quest C", "not_started");

		JsonObject completed = SnapshotService.filterStates(canonical, ExportFilter.COMPLETED);
		JsonObject incomplete = SnapshotService.filterStates(canonical, ExportFilter.INCOMPLETE);

		assertEquals(3, canonical.size());
		assertEquals(1, completed.size());
		assertTrue(completed.has("Quest A"));
		assertEquals(2, incomplete.size());
		assertFalse(incomplete.has("Quest A"));
	}

	@Test
	public void compactsCanonicalItemsOnlyAtExportTime()
	{
		JsonArray canonical = new JsonArray();
		canonical.add(item(4151, "Abyssal whip", 1));
		canonical.add(item(99999, "Abyssal whip", 2));

		JsonObject compact = SnapshotService.compactItems(canonical);

		assertEquals(2, canonical.size());
		assertEquals(3, compact.get("Abyssal whip").getAsInt());
	}

	private static JsonObject item(int id, String name, int quantity)
	{
		JsonObject item = new JsonObject();
		item.addProperty("id", id);
		item.addProperty("name", name);
		item.addProperty("quantity", quantity);
		return item;
	}
}
