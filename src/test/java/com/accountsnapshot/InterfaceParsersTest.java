package com.accountsnapshot;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.runelite.api.gameval.InterfaceID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class InterfaceParsersTest
{
	@Test
	public void parsesDiaryTasksIntoRegionFriendlyRows()
	{
		JsonObject observation = observation(
			entry("Easy", 0xffffff),
			entry("Steal a cake from the Ardougne market stalls.", 0x00ff00),
			entry("Use the Ardougne lever to teleport to the Wilderness.", 0xffffff));

		JsonArray tasks = InterfaceParsers.diaryTasks(observation);

		assertEquals(2, tasks.size());
		assertEquals("Easy", tasks.get(0).getAsJsonObject().get("tier").getAsString());
		assertEquals("Complete", tasks.get(0).getAsJsonObject().get("status").getAsString());
		assertEquals("Incomplete", tasks.get(1).getAsJsonObject().get("status").getAsString());
	}

	@Test
	public void parsesCombatTaskRowsAndOverview()
	{
		JsonObject tasksObservation = observation(
			entry("A Near Miss!", 0x00ff00), entry("Mechanical", 0xffffff), entry("The Leviathan", 0xffffff),
			entry("Dodge a special attack.", 0xffffff), entry("Elite", 0xffffff));
		JsonArray tasks = InterfaceParsers.combatTasks(tasksObservation);
		assertEquals(1, tasks.size());
		assertEquals("Complete", tasks.get(0).getAsJsonObject().get("status").getAsString());

		JsonObject overview = InterfaceParsers.combatOverview(observation(
			entry("Total points: 432", 0xffffff), entry("Tasks completed", 0xffffff), entry("123", 0xffffff),
			entry("Top boss", 0xffffff), entry("Vorkath (900)", 0xffffff)));
		assertEquals("432", overview.get("totalPoints").getAsString());
		assertEquals("123", overview.get("tasksCompleted").getAsString());
		assertEquals("Vorkath (900)", overview.get("topBoss").getAsString());
	}

	@Test
	public void parsesCombatNamesByWidgetComponentWithoutTierText()
	{
		JsonObject name = entry("A Near Miss!", 0xffffff);
		name.addProperty("componentId", InterfaceID.CaTasks.TASKS_NAME);
		name.addProperty("completed", true);

		JsonArray tasks = InterfaceParsers.combatTasks(observation(
			entry("Tasks", 0xffffff), name, entry("Dodge a special attack.", 0xffffff)));

		assertEquals(1, tasks.size());
		assertEquals("A Near Miss!", tasks.get(0).getAsJsonObject().get("task").getAsString());
		assertEquals("Complete", tasks.get(0).getAsJsonObject().get("status").getAsString());
	}

	@Test
	public void parsesCombatNameBeforeTypeWhenTierIsAnIcon()
	{
		JsonArray tasks = InterfaceParsers.combatTasks(observation(
			entry("A Near Miss!", 0x00ff00), entry("Mechanical", 0xffffff),
			entry("The Leviathan", 0xffffff), entry("Dodge a special attack.", 0xffffff)));

		assertEquals(1, tasks.size());
		assertEquals("A Near Miss!", tasks.get(0).getAsJsonObject().get("task").getAsString());
	}

	@Test
	public void strikethroughMarksDiaryTasksComplete()
	{
		JsonObject task = entry("Steal a cake from the Ardougne market stalls.", 0xffffff);
		task.addProperty("completed", true);
		JsonArray tasks = InterfaceParsers.diaryTasks(observation(entry("Easy", 0xffffff), task));
		assertEquals("Complete", tasks.get(0).getAsJsonObject().get("status").getAsString());
	}

	@Test
	public void parsesSailingBoatCardsAndFacilities()
	{
		JsonArray rows = new JsonArray();
		rows.add(observation(entry("Sea Biscuit", 0xffffff), entry("Small", 0xffffff),
			entry("Cargo capacity: 10", 0xffffff), entry("Facilities", 0xffffff),
			entry("Cannon", 0xffffff), entry("Range", 0xffffff), entry("Inoculator", 0xffffff),
			entry("Boat parts", 0xffffff), entry("Hull", 0xffffff), entry("Oak hull", 0xffffff),
			entry("Sail: Basic sail", 0xffffff), entry("Stats", 0xffffff)));
		JsonArray boats = InterfaceParsers.sailingBoats(rows, observation());
		assertEquals("Sea Biscuit", boats.get(0).getAsJsonObject().get("name").getAsString());
		assertEquals("Small", boats.get(0).getAsJsonObject().get("size").getAsString());
		assertEquals("Cannon", boats.get(0).getAsJsonObject()
			.getAsJsonArray("facilities").get(0).getAsString());
		assertEquals(3, boats.get(0).getAsJsonObject().getAsJsonArray("facilities").size());
		assertEquals("Hull: Oak hull", boats.get(0).getAsJsonObject()
			.getAsJsonArray("boatParts").get(0).getAsString());
		assertEquals("Sail: Basic sail", boats.get(0).getAsJsonObject()
			.getAsJsonArray("boatParts").get(1).getAsString());

		JsonArray facilityRows = new JsonArray();
		facilityRows.add(observation(entry("Salvaging hook", 0xffffff), entry("Ready", 0xffffff)));
		assertEquals("Salvaging hook",
			InterfaceParsers.sailingFacilities(facilityRows, observation()).get(0).getAsString());
	}

	@Test
	public void diaryRegionComesFromTitleInsteadOfTaskMentions()
	{
		assertEquals("Kandarin", SnapshotService.diaryRegionFromTitle("KANDARIN_TASKS"));
		assertEquals("Karamja", SnapshotService.diaryRegionFromTitle("KARAMJA_AREA_TASKS"));
		assertEquals("Western Provinces", SnapshotService.diaryRegionFromTitle("WESTERN_AREA_TASKS"));
	}

	@Test
	public void boatMergeCapsFileAtThreeAndPreservesKnownDetails()
	{
		JsonArray existing = new JsonArray();
		existing.add(boat("One", "Small"));
		existing.add(boat("Two", "Large"));
		JsonObject three = boat("Three", "Small");
		JsonArray facilities = new JsonArray();
		facilities.add("Salvaging hook");
		three.add("facilities", facilities);
		existing.add(three);

		JsonArray incoming = new JsonArray();
		incoming.add(boat("Four", "Large"));
		JsonArray merged = SnapshotService.mergeBoats(existing, incoming);
		assertEquals(3, merged.size());
		assertEquals("Two", merged.get(0).getAsJsonObject().get("name").getAsString());

		JsonArray refresh = new JsonArray();
		refresh.add(boat("Three", "Large"));
		merged = SnapshotService.mergeBoats(merged, refresh);
		assertEquals("Salvaging hook", merged.get(1).getAsJsonObject()
			.getAsJsonArray("facilities").get(0).getAsString());
	}

	@Test
	public void boatFacilityFilterRejectsSidePanelStatuses()
	{
		JsonArray raw = new JsonArray();
		raw.add("Repairs:No kits");
		raw.add("Not steering");
		raw.add("Steel cannon");
		raw.add("Oak cargo hold");
		JsonArray facilities = InterfaceParsers.filterBuiltFacilities(raw);
		assertEquals(2, facilities.size());
		assertEquals("Steel cannon", facilities.get(0).getAsString());
	}

	@Test
	public void canonicalizesPohPortalsAndRejectsSpaces()
	{
		assertEquals("Portal", SnapshotService.pohCapability("Varrock portal"));
		assertEquals("Portal Nexus", SnapshotService.pohCapability("Marble portal nexus"));
		assertEquals("Armour case", SnapshotService.pohCapability("Oak armour case"));
		assertEquals(null, SnapshotService.pohCapability("Altar space"));
		assertEquals(null, SnapshotService.pohCapability("Exit portal"));
	}

	private static JsonObject observation(JsonObject... entries)
	{
		JsonObject result = new JsonObject();
		JsonArray text = new JsonArray();
		for (JsonObject entry : entries) text.add(entry);
		result.add("text", text);
		return result;
	}

	private static JsonObject entry(String text, int color)
	{
		JsonObject result = new JsonObject();
		result.addProperty("text", text);
		result.addProperty("color", color);
		return result;
	}

	private static JsonObject boat(String name, String size)
	{
		JsonObject boat = new JsonObject();
		boat.addProperty("name", name);
		boat.addProperty("size", size);
		return boat;
	}
}
