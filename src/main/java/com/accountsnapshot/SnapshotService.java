package com.accountsnapshot;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.DBTableID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.widgets.ComponentID;
import net.runelite.client.util.Text;

@Slf4j
public final class SnapshotService
{
	private static final int[] BOAT_DATA_VARPS = {
		VarPlayerID.SAILING_BOAT_1_DATA, VarPlayerID.SAILING_BOAT_2_DATA, VarPlayerID.SAILING_BOAT_3_DATA,
		VarPlayerID.SAILING_BOAT_4_DATA, VarPlayerID.SAILING_BOAT_5_DATA};
	private static final int[][] BOAT_CUSTOMISATION_VARPS = {
		{VarPlayerID.SAILING_BOAT_1_CUSTOMISATION_1, VarPlayerID.SAILING_BOAT_1_CUSTOMISATION_2,
			VarPlayerID.SAILING_BOAT_1_CUSTOMISATION_3, VarPlayerID.SAILING_BOAT_1_CUSTOMISATION_4,
			VarPlayerID.SAILING_BOAT_1_CUSTOMISATION_5, VarPlayerID.SAILING_BOAT_1_CUSTOMISATION_EXTRA_DATA_1,
			VarPlayerID.SAILING_BOAT_1_CUSTOMISATION_EXTRA_DATA_2, VarPlayerID.SAILING_BOAT_1_CUSTOMISATION_EXTRA_DATA_3,
			VarPlayerID.SAILING_BOAT_1_CUSTOMISATION_EXTRA_DATA_4},
		{VarPlayerID.SAILING_BOAT_2_CUSTOMISATION_1, VarPlayerID.SAILING_BOAT_2_CUSTOMISATION_2,
			VarPlayerID.SAILING_BOAT_2_CUSTOMISATION_3, VarPlayerID.SAILING_BOAT_2_CUSTOMISATION_4,
			VarPlayerID.SAILING_BOAT_2_CUSTOMISATION_5, VarPlayerID.SAILING_BOAT_2_CUSTOMISATION_EXTRA_DATA_1,
			VarPlayerID.SAILING_BOAT_2_CUSTOMISATION_EXTRA_DATA_2, VarPlayerID.SAILING_BOAT_2_CUSTOMISATION_EXTRA_DATA_3,
			VarPlayerID.SAILING_BOAT_2_CUSTOMISATION_EXTRA_DATA_4},
		{VarPlayerID.SAILING_BOAT_3_CUSTOMISATION_1, VarPlayerID.SAILING_BOAT_3_CUSTOMISATION_2,
			VarPlayerID.SAILING_BOAT_3_CUSTOMISATION_3, VarPlayerID.SAILING_BOAT_3_CUSTOMISATION_4,
			VarPlayerID.SAILING_BOAT_3_CUSTOMISATION_5, VarPlayerID.SAILING_BOAT_3_CUSTOMISATION_EXTRA_DATA_1,
			VarPlayerID.SAILING_BOAT_3_CUSTOMISATION_EXTRA_DATA_2, VarPlayerID.SAILING_BOAT_3_CUSTOMISATION_EXTRA_DATA_3,
			VarPlayerID.SAILING_BOAT_3_CUSTOMISATION_EXTRA_DATA_4},
		{VarPlayerID.SAILING_BOAT_4_CUSTOMISATION_1, VarPlayerID.SAILING_BOAT_4_CUSTOMISATION_2,
			VarPlayerID.SAILING_BOAT_4_CUSTOMISATION_3, VarPlayerID.SAILING_BOAT_4_CUSTOMISATION_4,
			VarPlayerID.SAILING_BOAT_4_CUSTOMISATION_5, VarPlayerID.SAILING_BOAT_4_CUSTOMISATION_EXTRA_DATA_1,
			VarPlayerID.SAILING_BOAT_4_CUSTOMISATION_EXTRA_DATA_2, VarPlayerID.SAILING_BOAT_4_CUSTOMISATION_EXTRA_DATA_3,
			VarPlayerID.SAILING_BOAT_4_CUSTOMISATION_EXTRA_DATA_4},
		{VarPlayerID.SAILING_BOAT_5_CUSTOMISATION_1, VarPlayerID.SAILING_BOAT_5_CUSTOMISATION_2,
			VarPlayerID.SAILING_BOAT_5_CUSTOMISATION_3, VarPlayerID.SAILING_BOAT_5_CUSTOMISATION_4,
			VarPlayerID.SAILING_BOAT_5_CUSTOMISATION_5, VarPlayerID.SAILING_BOAT_5_CUSTOMISATION_EXTRA_DATA_1,
			VarPlayerID.SAILING_BOAT_5_CUSTOMISATION_EXTRA_DATA_2, VarPlayerID.SAILING_BOAT_5_CUSTOMISATION_EXTRA_DATA_3,
			VarPlayerID.SAILING_BOAT_5_CUSTOMISATION_EXTRA_DATA_4}
	};
	private static final List<String> ALL_SECTIONS = Arrays.asList(
		"skills", "quests", "achievement-diaries", "combat-achievements", "bank", "inventory", "equipment", "poh", "collection-log", "boats");

	private final Client client;
	private final AccountSnapshotConfig config;
	private final SnapshotCollector collector;
	private final SectionStore store;
	private final Gson compactGson;
	private final Gson prettyGson;
	private final Map<String, JsonArray> pendingContainers = new LinkedHashMap<>();

	@Inject
	SnapshotService(Client client, AccountSnapshotConfig config, SnapshotCollector collector, SectionStore store, Gson gson)
	{
		this.client = client;
		this.config = config;
		this.collector = collector;
		this.store = store;
		this.compactGson = gson.newBuilder().disableHtmlEscaping().create();
		this.prettyGson = gson.newBuilder().disableHtmlEscaping().setPrettyPrinting().create();
	}

	void stageBank(ItemContainer container)
	{
		pendingContainers.put("bank", collector.items(container));
	}

	Path commitBankCapture(String accountName) throws IOException
	{
		JsonArray bank = pendingContainers.remove("bank");
		if (bank == null)
		{
			ItemContainer currentBank = client.getItemContainer(InventoryID.BANK);
			if (currentBank != null) bank = collector.items(currentBank);
		}
		if (bank != null)
		{
			store.writeSection(accountName, "bank", collector.envelope(bank));
		}
		capturePlayerState(accountName);
		return config.automaticUpdates() == AutomaticUpdates.ON_MEANINGFUL_UPDATES
			? writeLatest(accountName) : store.accountDirectory(accountName);
	}

	String updateSnapshot(String accountName, boolean copyToClipboard) throws IOException
	{
		capturePlayerState(accountName);
		String json = buildSnapshot(accountName);
		store.writeLatest(accountName, json);
		if (copyToClipboard)
		{
			Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(json), null);
		}
		return json;
	}

	String buildSnapshot(String accountName) throws IOException
	{
		JsonObject root = new JsonObject();
		root.addProperty("schemaVersion", 1);
		root.addProperty("createdAt", Instant.now().toString());

		for (String section : ALL_SECTIONS)
		{
			if (!included(section))
			{
				continue;
			}
			Optional<JsonElement> cached = store.readSection(accountName, section);
			if (!cached.isPresent())
			{
				continue;
			}
			JsonObject envelope = cached.get().getAsJsonObject();
			JsonElement data = envelope.get("data");
			if ("quests".equals(section))
			{
				data = filterStates(data.getAsJsonObject(), config.questFilter());
			}
			else if ("achievement-diaries".equals(section))
			{
				JsonObject diaries = data.getAsJsonObject().deepCopy();
				if (!config.includeDiaryTasks()) diaries.remove("tasks");
				data = diaries;
			}
			else if ("bank".equals(section) || "inventory".equals(section) || "equipment".equals(section))
			{
				data = compactItems(data.getAsJsonArray());
			}
			else if ("poh".equals(section))
			{
				data = filterPoh(data.getAsJsonObject());
			}
			JsonObject exported = new JsonObject();
			exported.add("observedAt", envelope.get("observedAt"));
			exported.add("coverage", envelope.get("coverage"));
			exported.add("data", data);
			root.add(section, exported);
		}

		return (config.formatting() == JsonFormatting.READABLE ? prettyGson : compactGson).toJson(root);
	}

	Path snapshotDirectory(String accountName) throws IOException
	{
		return store.accountDirectory(accountName);
	}

	Set<String> cachedSections(String accountName) throws IOException
	{
		Set<String> cached = new LinkedHashSet<>();
		for (String section : ALL_SECTIONS)
		{
			Optional<JsonElement> value = store.readSection(accountName, section);
			if (value.isPresent() && value.get().isJsonObject() && value.get().getAsJsonObject().has("data"))
			{
				cached.add(section);
			}
		}
		return cached;
	}

	Set<String> cachedDiaryRegions(String accountName) throws IOException
	{
		Optional<JsonElement> value = store.readSection(accountName, "achievement-diaries");
		if (!value.isPresent()) return Collections.emptySet();
		JsonObject envelope = value.get().getAsJsonObject();
		if (!envelope.has("data") || !envelope.getAsJsonObject("data").has("tasks")) return Collections.emptySet();
		return new LinkedHashSet<>(envelope.getAsJsonObject("data").getAsJsonObject("tasks").keySet());
	}

	Set<String> cachedPohCapabilities(String accountName) throws IOException
	{
		Optional<JsonElement> value = store.readSection(accountName, "poh");
		if (!value.isPresent()) return Collections.emptySet();
		JsonObject data = value.get().getAsJsonObject().getAsJsonObject("data");
		if (data == null || !data.has("capabilities")) return Collections.emptySet();
		Set<String> capabilities = new LinkedHashSet<>();
		for (JsonElement capability : data.getAsJsonArray("capabilities")) capabilities.add(capability.getAsString());
		return capabilities;
	}

	void captureDiaryLevels(String accountName) throws IOException
	{
		JsonObject data = existingData(accountName, "achievement-diaries");
		JsonObject levels = new JsonObject();
		levels.addProperty("Ardougne", diaryLevel(VarbitID.ARDOUGNE_DIARY_EASY_COMPLETE, VarbitID.ARDOUGNE_DIARY_MEDIUM_COMPLETE,
			VarbitID.ARDOUGNE_DIARY_HARD_COMPLETE, VarbitID.ARDOUGNE_DIARY_ELITE_COMPLETE));
		levels.addProperty("Desert", diaryLevel(VarbitID.DESERT_DIARY_EASY_COMPLETE, VarbitID.DESERT_DIARY_MEDIUM_COMPLETE,
			VarbitID.DESERT_DIARY_HARD_COMPLETE, VarbitID.DESERT_DIARY_ELITE_COMPLETE));
		levels.addProperty("Falador", diaryLevel(VarbitID.FALADOR_DIARY_EASY_COMPLETE, VarbitID.FALADOR_DIARY_MEDIUM_COMPLETE,
			VarbitID.FALADOR_DIARY_HARD_COMPLETE, VarbitID.FALADOR_DIARY_ELITE_COMPLETE));
		levels.addProperty("Fremennik", diaryLevel(VarbitID.FREMENNIK_DIARY_EASY_COMPLETE, VarbitID.FREMENNIK_DIARY_MEDIUM_COMPLETE,
			VarbitID.FREMENNIK_DIARY_HARD_COMPLETE, VarbitID.FREMENNIK_DIARY_ELITE_COMPLETE));
		levels.addProperty("Kandarin", diaryLevel(VarbitID.KANDARIN_DIARY_EASY_COMPLETE, VarbitID.KANDARIN_DIARY_MEDIUM_COMPLETE,
			VarbitID.KANDARIN_DIARY_HARD_COMPLETE, VarbitID.KANDARIN_DIARY_ELITE_COMPLETE));
		levels.addProperty("Karamja", karamjaDiaryLevel());
		levels.addProperty("Kourend & Kebos", diaryLevel(VarbitID.KOUREND_DIARY_EASY_COMPLETE, VarbitID.KOUREND_DIARY_MEDIUM_COMPLETE,
			VarbitID.KOUREND_DIARY_HARD_COMPLETE, VarbitID.KOUREND_DIARY_ELITE_COMPLETE));
		levels.addProperty("Lumbridge & Draynor", diaryLevel(VarbitID.LUMBRIDGE_DIARY_EASY_COMPLETE, VarbitID.LUMBRIDGE_DIARY_MEDIUM_COMPLETE,
			VarbitID.LUMBRIDGE_DIARY_HARD_COMPLETE, VarbitID.LUMBRIDGE_DIARY_ELITE_COMPLETE));
		levels.addProperty("Morytania", diaryLevel(VarbitID.MORYTANIA_DIARY_EASY_COMPLETE, VarbitID.MORYTANIA_DIARY_MEDIUM_COMPLETE,
			VarbitID.MORYTANIA_DIARY_HARD_COMPLETE, VarbitID.MORYTANIA_DIARY_ELITE_COMPLETE));
		levels.addProperty("Varrock", diaryLevel(VarbitID.VARROCK_DIARY_EASY_COMPLETE, VarbitID.VARROCK_DIARY_MEDIUM_COMPLETE,
			VarbitID.VARROCK_DIARY_HARD_COMPLETE, VarbitID.VARROCK_DIARY_ELITE_COMPLETE));
		levels.addProperty("Western Provinces", diaryLevel(VarbitID.WESTERN_DIARY_EASY_COMPLETE, VarbitID.WESTERN_DIARY_MEDIUM_COMPLETE,
			VarbitID.WESTERN_DIARY_HARD_COMPLETE, VarbitID.WESTERN_DIARY_ELITE_COMPLETE));
		levels.addProperty("Wilderness", diaryLevel(VarbitID.WILDERNESS_DIARY_EASY_COMPLETE, VarbitID.WILDERNESS_DIARY_MEDIUM_COMPLETE,
			VarbitID.WILDERNESS_DIARY_HARD_COMPLETE, VarbitID.WILDERNESS_DIARY_ELITE_COMPLETE));
		data.add("levels", levels);
		writeDiarySection(accountName, data);
	}

	String captureDiaryTasks(String accountName, int groupId) throws IOException
	{
		JsonObject observation = collector.collectInterface(groupId);
		String region = detectDiaryRegion(observation);
		JsonArray parsed = InterfaceParsers.diaryTasks(observation);
		if (parsed.size() == 0) throw new IllegalStateException("No diary tasks were visible yet");
		JsonObject data = existingData(accountName, "achievement-diaries");
		JsonObject tasks = data.has("taskCaptureVersion") && data.get("taskCaptureVersion").getAsInt() == 2
			&& data.has("tasks") ? data.getAsJsonObject("tasks") : new JsonObject();
		tasks.add(region, parsed);
		data.add("tasks", tasks);
		data.addProperty("taskCaptureVersion", 2);
		writeDiarySection(accountName, data);
		return region;
	}

	void captureCombatOverview(String accountName) throws IOException
	{
		JsonObject parsed = InterfaceParsers.combatOverview(collector.collectInterface(InterfaceID.CA_OVERVIEW));
		if (parsed.size() == 0) throw new IllegalStateException("No Combat Achievement overview values were visible yet");
		JsonObject data = existingData(accountName, "combat-achievements");
		data.add("overview", parsed);
		writeTwoPartSection(accountName, "combat-achievements", data, "overview", "tasks");
	}

	boolean combatTaskFiltersAreAll()
	{
		return client.getVarbitValue(VarbitID.CA_TASK_FILTER_TIER) == 0
			&& client.getVarbitValue(VarbitID.CA_TASK_FILTER_TYPE) == 0
			&& client.getVarbitValue(VarbitID.CA_TASK_FILTER_MONSTER) == 0
			&& client.getVarbitValue(VarbitID.CA_TASK_FILTER_COMPLETED) == 0;
	}

	void captureCombatTasks(String accountName) throws IOException
	{
		if (!combatTaskFiltersAreAll())
		{
			throw new IllegalStateException("Set Tier, Type, Monster, and Completed filters to All");
		}
		JsonArray parsed = InterfaceParsers.combatTasks(collector.collectInterface(InterfaceID.CA_TASKS));
		if (parsed.size() == 0) throw new IllegalStateException("No Combat Achievement tasks were visible yet");
		JsonObject data = existingData(accountName, "combat-achievements");
		data.add("tasks", parsed);
		writeTwoPartSection(accountName, "combat-achievements", data, "overview", "tasks");
	}

	void captureCollectionLogPage(String accountName) throws IOException
	{
		JsonObject observation = collector.collectInterface(InterfaceID.COLLECTION);
		Map<Integer, String> names = itemNames(observation);
		JsonArray slots = InterfaceParsers.collectionSlots(observation, names);
		if (slots.size() == 0) throw new IllegalStateException("No collection log slots were visible yet");
		String category = InterfaceParsers.componentText(observation, InterfaceID.Collection.HEADER_TEXT);
		if (client.getWidget(InterfaceID.Collection.HEADER_TEXT) != null)
		{
			String header = Text.removeTags(client.getWidget(InterfaceID.Collection.HEADER_TEXT).getText()).trim();
			if (!header.isEmpty()) category = header;
		}
		if (category.isEmpty()) category = collectionPageFallback(slots);
		JsonObject data = existingData(accountName, "collection-log");
		JsonObject pages = data.has("pages") ? data.getAsJsonObject("pages") : new JsonObject();
		if (!category.startsWith("Items ")) pages.remove("Unknown page");
		pages.add(category, slots);
		data.add("pages", pages);
		store.writeSection(accountName, "collection-log", new SectionEnvelope(Instant.now(), false,
			new java.util.ArrayList<>(pages.keySet()), Collections.emptyList(), data));
	}

	void captureBoatSelection(String accountName) throws IOException
	{
		JsonObject observation = collector.collectInterface(InterfaceID.SAILING_BOAT_SELECTION);
		JsonArray rows = collector.collectChildSubtrees(InterfaceID.SailingBoatSelection.BOATS_CONTAINER);
		append(rows, collector.collectChildSubtrees(InterfaceID.SailingBoatSelection.BOATS_CONTAINER_RECENT));
		JsonArray parsed = InterfaceParsers.sailingBoats(rows, observation);
		JsonObject data = existingData(accountName, "boats");
		JsonArray boats = data.has("boats") ? data.getAsJsonArray("boats") : new JsonArray();
		append(parsed, InterfaceParsers.enrichKnownSailingBoats(boats, observation));
		if (parsed.size() == 0) throw new IllegalStateException("No boats were visible yet");
		boats = mergeBoats(boats, parsed);
		boats = orderBoatsByObservation(boats, parsed);
		applyBoatConfigurations(boats);
		data.add("boats", boats);
		writeBoats(accountName, data, boats);
	}

	private static void append(JsonArray target, JsonArray source)
	{
		for (JsonElement value : source) target.add(value);
	}

	private void applyBoatConfigurations(JsonArray boats)
	{
		for (int slot = 0; slot < Math.min(boats.size(), BOAT_CUSTOMISATION_VARPS.length); slot++)
		{
			JsonObject boat = boats.get(slot).getAsJsonObject();
			JsonArray facilities = boat.has("facilities")
				? InterfaceParsers.filterBuiltFacilities(boat.getAsJsonArray("facilities")) : new JsonArray();
			JsonArray parts = boat.has("boatParts") ? boat.getAsJsonArray("boatParts").deepCopy() : new JsonArray();
			for (Integer rowId : dbRows(client.getVarpValue(BOAT_DATA_VARPS[slot])))
			{
				if (tableId(rowId) != DBTableID.SailingBoat.ID) continue;
				String type = dbString(rowId, DBTableID.SailingBoat.COL_DISPLAYNAME);
				String size = dbString(rowId, DBTableID.SailingBoat.COL_SIZE_DESC);
				if (type != null) boat.addProperty("type", type);
				if (size != null) boat.addProperty("size", size);
			}
			for (int varp : BOAT_CUSTOMISATION_VARPS[slot])
			{
				for (Integer rowId : dbRows(client.getVarpValue(varp)))
				{
					int table = tableId(rowId);
					String name = dbString(rowId, 0);
					if (name == null || name.isEmpty()) continue;
					if (table == DBTableID.SailingBoatFacility.ID) addUnique(facilities, name);
					else
					{
						String label = boatPartLabel(table);
						if (label != null) addUnique(parts, label + ": " + name);
					}
				}
			}
			boat.add("facilities", facilities);
			boat.add("boatParts", parts);
		}
	}

	private Set<Integer> dbRows(int packedValue)
	{
		LinkedHashSet<Integer> candidates = new LinkedHashSet<>();
		if (packedValue > 0) candidates.add(packedValue);
		candidates.add(packedValue & 0xffff);
		candidates.add(packedValue >>> 16);
		for (int shift = 0; shift < 32; shift += 14) candidates.add(packedValue >>> shift & 0x3fff);
		candidates.remove(0);
		candidates.removeIf(row -> tableId(row) < 0);
		return candidates;
	}

	private int tableId(int rowId)
	{
		try
		{
			return client.getDBRowConfig(rowId) == null ? -1 : client.getDBRowConfig(rowId).getTableID();
		}
		catch (RuntimeException ex)
		{
			return -1;
		}
	}

	private String dbString(int rowId, int column)
	{
		try
		{
			Object[] values = client.getDBTableField(rowId, column, 0);
			if (values == null) return null;
			for (Object value : values) if (value instanceof String && !((String) value).isEmpty()) return (String) value;
		}
		catch (RuntimeException ignored)
		{
			// Packed customisation fields can contain non-row fragments; those are intentionally ignored.
		}
		return null;
	}

	private static String boatPartLabel(int table)
	{
		if (table == DBTableID.SailingBoatHull.ID) return "Hull";
		if (table == DBTableID.SailingBoatSail.ID) return "Sail";
		if (table == DBTableID.SailingBoatSteering.ID) return "Helm";
		if (table == DBTableID.SailingBoatKeel.ID) return "Keel";
		if (table == DBTableID.SailingBoatFlag.ID) return "Flag";
		if (table == DBTableID.SailingBoatTrim.ID) return "Trim";
		if (table == DBTableID.SailingBoatBrazier.ID) return "Brazier";
		if (table == DBTableID.SailingBoatSailPattern.ID) return "Sail pattern";
		return null;
	}

	private static void addUnique(JsonArray values, String value)
	{
		for (JsonElement existing : values)
		{
			if (existing.getAsString().equalsIgnoreCase(value)) return;
		}
		values.add(value);
	}

	void captureBoardedBoat(String accountName) throws IOException
	{
		JsonObject observation = collector.collectInterface(InterfaceID.SAILING_SIDEPANEL);
		String name = InterfaceParsers.componentText(observation, InterfaceID.SailingSidepanel.BOAT_NAME);
		if (client.getWidget(InterfaceID.SailingSidepanel.BOAT_NAME) != null)
		{
			String visibleName = Text.removeTags(client.getWidget(InterfaceID.SailingSidepanel.BOAT_NAME).getText()).trim();
			if (!visibleName.isEmpty()) name = visibleName;
		}
		JsonObject facilityObservation = collector.collectSubtreeIncludingHidden(InterfaceID.SailingSidepanel.FACILITIES_ROWS);
		JsonArray facilities = InterfaceParsers.sailingFacilities(
			collector.collectChildSubtreesIncludingHidden(InterfaceID.SailingSidepanel.FACILITIES_ROWS), facilityObservation);
		if (name.isEmpty() || facilities.size() == 0)
		{
			throw new IllegalStateException("Boarded boat details were not visible yet");
		}
		JsonObject boat = new JsonObject();
		boat.addProperty("name", name);
		boat.add("facilities", facilities);
		JsonArray observations = new JsonArray();
		observations.add(boat);
		JsonObject data = existingData(accountName, "boats");
		JsonArray boats = data.has("boats") ? data.getAsJsonArray("boats") : new JsonArray();
		boats = mergeBoats(boats, observations);
		applyBoatConfigurations(boats);
		data.add("boats", boats);
		writeBoats(accountName, data, boats);
	}

	static JsonArray mergeBoats(JsonArray existing, JsonArray observations)
	{
		JsonArray boats = existing.deepCopy();
		for (JsonElement element : observations)
		{
			JsonObject incoming = element.getAsJsonObject().deepCopy();
			if (incoming.has("facilities"))
				incoming.add("facilities", InterfaceParsers.filterBuiltFacilities(incoming.getAsJsonArray("facilities")));
			String name = incoming.get("name").getAsString();
			int existingIndex = -1;
			for (int i = 0; i < boats.size(); i++)
			{
				if (name.equalsIgnoreCase(boats.get(i).getAsJsonObject().get("name").getAsString()))
				{
					existingIndex = i;
					break;
				}
			}
			if (existingIndex >= 0)
			{
				JsonObject old = boats.get(existingIndex).getAsJsonObject();
				for (Map.Entry<String, JsonElement> value : old.entrySet())
				{
					if (!incoming.has(value.getKey()))
					{
						JsonElement preserved = "facilities".equals(value.getKey())
							? InterfaceParsers.filterBuiltFacilities(value.getValue().getAsJsonArray())
							: value.getValue().deepCopy();
						incoming.add(value.getKey(), preserved);
					}
				}
				boats.set(existingIndex, incoming);
			}
			else
			{
				if (boats.size() >= 3) boats.remove(0);
				boats.add(incoming);
			}
			incoming.addProperty("observedAt", Instant.now().toString());
		}
		return boats;
	}

	private static JsonArray orderBoatsByObservation(JsonArray boats, JsonArray observations)
	{
		JsonArray ordered = new JsonArray();
		LinkedHashSet<String> added = new LinkedHashSet<>();
		for (JsonElement observation : observations)
		{
			String name = observation.getAsJsonObject().get("name").getAsString();
			for (JsonElement boat : boats)
			{
				String candidate = boat.getAsJsonObject().get("name").getAsString();
				if (name.equalsIgnoreCase(candidate) && added.add(candidate.toLowerCase(java.util.Locale.ENGLISH)))
				{
					ordered.add(boat.deepCopy());
					break;
				}
			}
		}
		for (JsonElement boat : boats)
		{
			String name = boat.getAsJsonObject().get("name").getAsString();
			if (ordered.size() < 3 && added.add(name.toLowerCase(java.util.Locale.ENGLISH))) ordered.add(boat.deepCopy());
		}
		return ordered;
	}

	private void writeBoats(String accountName, JsonObject data, JsonArray boats) throws IOException
	{
		List<String> observed = new java.util.ArrayList<>();
		for (JsonElement boat : boats) observed.add(boat.getAsJsonObject().get("name").getAsString());
		store.writeSection(accountName, "boats", new SectionEnvelope(Instant.now(), boats.size() > 0,
			observed, Collections.emptyList(), data));
	}

	private static String collectionPageFallback(JsonArray slots)
	{
		StringBuilder key = new StringBuilder("Items");
		for (int i = 0; i < Math.min(3, slots.size()); i++)
		{
			key.append(i == 0 ? " " : "-").append(slots.get(i).getAsJsonObject().get("id").getAsInt());
		}
		return key.toString();
	}

	void capturePohScene(String accountName, Set<String> objectNames) throws IOException
	{
		JsonObject oldData = existingData(accountName, "poh");
		LinkedHashSet<String> capabilities = new LinkedHashSet<>();
		LinkedHashSet<String> portalDestinations = new LinkedHashSet<>();
		for (String objectName : objectNames)
		{
			String capability = pohCapability(objectName);
			if (capability != null) capabilities.add(capability);
			String destination = portalDestination(objectName);
			if (destination != null) portalDestinations.add(destination);
		}

		JsonObject data = new JsonObject();
		data.add("capabilities", strings(capabilities));
		if (capabilities.contains("Portal")) data.add("Portal Destinations", strings(portalDestinations));
		copyPohSectionIfPresent(capabilities, "Portal Nexus", oldData, data);
		copyPohSectionIfPresent(capabilities, "Treasure Chest", oldData, data);
		copyPohSectionIfPresent(capabilities, "Armour case", oldData, data);
		copyPohSectionIfPresent(capabilities, "Fancy dress box", oldData, data);
		copyPohSectionIfPresent(capabilities, "Magic wardrobe", oldData, data);
		copyPohSectionIfPresent(capabilities, "Cape rack", oldData, data);
		copyPohSectionIfPresent(capabilities, "Toy box", oldData, data);
		store.writeSection(accountName, "poh", new SectionEnvelope(Instant.now(), true,
			new java.util.ArrayList<>(capabilities), Collections.emptyList(), data));
	}

	void capturePohFacility(String accountName, String facility) throws IOException
	{
		JsonObject data = existingData(accountName, "poh");
		if (!hasCapability(data, facility)) return;
		JsonObject observation;
		JsonArray values;
		if ("Portal Nexus".equals(facility))
		{
			observation = collector.collectSubtree(InterfaceID.Telenexus.SLOTTED_LIST);
			LinkedHashSet<String> destinations = new LinkedHashSet<>();
			for (String value : InterfaceParsers.textValues(observation))
			{
				if (value.length() > 2 && !value.matches("[0-9 /]+")) destinations.add(value);
			}
			values = strings(destinations);
		}
		else
		{
			observation = collector.collectInterface(InterfaceID.POH_COSTUMES);
			values = InterfaceParsers.filledStorageItems(observation, itemNames(observation));
		}
		data.add(facility, values);
		JsonArray capabilities = data.getAsJsonArray("capabilities");
		List<String> observed = new java.util.ArrayList<>();
		for (JsonElement capability : capabilities) observed.add(capability.getAsString());
		store.writeSection(accountName, "poh", new SectionEnvelope(Instant.now(), true,
			observed, Collections.emptyList(), data));
	}

	private Path writeLatest(String accountName) throws IOException
	{
		return store.writeLatest(accountName, buildSnapshot(accountName));
	}

	private void capturePlayerState(String accountName) throws IOException
	{
		store.writeSection(accountName, "inventory", collector.collectItems(client.getItemContainer(InventoryID.INV)));
		store.writeSection(accountName, "equipment", collector.collectItems(client.getItemContainer(InventoryID.WORN)));
		store.writeSection(accountName, "skills", collector.collectSkills());
		store.writeSection(accountName, "quests", collector.collectQuests());
	}

	private static String detectDiaryRegion(JsonObject observation)
	{
		String title = InterfaceParsers.componentText(observation,
			ComponentID.ACHIEVEMENT_DIARY_SCROLL_TITLE);
		String fromTitle = diaryRegionFromTitle(title);
		if (fromTitle != null) return fromTitle;
		JsonArray text = observation.getAsJsonArray("text");
		for (String region : RefreshChecklistService.DIARY_REGIONS)
		{
			String needle = region.toLowerCase();
			for (JsonElement entry : text)
			{
				String value = entry.getAsJsonObject().get("text").getAsString();
				if (value.toLowerCase().contains(needle)
					&& value.toLowerCase().replace('_', ' ').trim().endsWith("tasks")) return region;
			}
		}
		return "Unknown region";
	}

	static String diaryRegionFromTitle(String title)
	{
		if (title == null || title.isEmpty()) return null;
		String normalized = title.toLowerCase().replace('_', ' ').replace("area", " ").replaceAll("\\s+", " ");
		if (normalized.contains("western")) return "Western Provinces";
		for (String region : RefreshChecklistService.DIARY_REGIONS)
		{
			if (normalized.contains(region.toLowerCase())) return region;
		}
		return null;
	}

	private JsonObject existingData(String accountName, String section) throws IOException
	{
		Optional<JsonElement> existing = store.readSection(accountName, section);
		if (!existing.isPresent() || !existing.get().isJsonObject()) return new JsonObject();
		JsonObject data = existing.get().getAsJsonObject().getAsJsonObject("data");
		return data == null ? new JsonObject() : data.deepCopy();
	}

	private void writeDiarySection(String accountName, JsonObject data) throws IOException
	{
		List<String> observed = new java.util.ArrayList<>();
		List<String> pending = new java.util.ArrayList<>();
		if (data.has("levels")) observed.add("levels");
		else pending.add("levels");
		Set<String> regions = data.has("tasks") ? data.getAsJsonObject("tasks").keySet() : Collections.emptySet();
		for (String region : RefreshChecklistService.DIARY_REGIONS)
		{
			if (regions.contains(region)) observed.add("tasks:" + region);
			else pending.add("tasks:" + region);
		}
		store.writeSection(accountName, "achievement-diaries", new SectionEnvelope(Instant.now(),
			pending.isEmpty(), observed, pending, data));
	}

	private void writeTwoPartSection(String accountName, String section, JsonObject data,
		String first, String second) throws IOException
	{
		List<String> observed = new java.util.ArrayList<>();
		List<String> pending = new java.util.ArrayList<>();
		if (data.has(first)) observed.add(first); else pending.add(first);
		if (data.has(second)) observed.add(second); else pending.add(second);
		store.writeSection(accountName, section, new SectionEnvelope(Instant.now(), pending.isEmpty(), observed, pending, data));
	}

	private String diaryLevel(int easy, int medium, int hard, int elite)
	{
		if (client.getVarbitValue(elite) > 0) return "Elite";
		if (client.getVarbitValue(hard) > 0) return "Hard";
		if (client.getVarbitValue(medium) > 0) return "Medium";
		if (client.getVarbitValue(easy) > 0) return "Easy";
		return "None";
	}

	private String karamjaDiaryLevel()
	{
		if (client.getVarbitValue(VarbitID.KARAMJA_DIARY_ELITE_COMPLETE) > 0
			|| client.getVarbitValue(VarbitID.KARAMJA_ELITE_COUNT) >= 5) return "Elite";
		if (client.getVarbitValue(VarbitID.KARAMJA_HARD_COUNT) >= 10) return "Hard";
		if (client.getVarbitValue(VarbitID.KARAMJA_MED_COUNT) >= 19) return "Medium";
		if (client.getVarbitValue(VarbitID.KARAMJA_EASY_COUNT) >= 10) return "Easy";
		return "None";
	}

	private static Map<Integer, String> itemNames(JsonObject observation)
	{
		Map<Integer, String> result = new LinkedHashMap<>();
		if (!observation.has("items")) return result;
		for (JsonElement element : observation.getAsJsonArray("items"))
		{
			JsonObject item = element.getAsJsonObject();
			result.put(item.get("id").getAsInt(), item.get("name").getAsString());
		}
		return result;
	}

	static String pohCapability(String objectName)
	{
		if (objectName == null) return null;
		String trimmed = objectName.trim();
		String normalized = trimmed.toLowerCase(java.util.Locale.ENGLISH);
		if (normalized.isEmpty() || "null".equals(normalized) || normalized.endsWith(" space")
			|| normalized.contains("exit portal")) return null;
		if (normalized.contains("portal nexus")) return "Portal Nexus";
		if (normalized.equals("portal") || normalized.endsWith(" portal")) return "Portal";
		if (normalized.contains("treasure chest")) return "Treasure Chest";
		if (normalized.contains("armour case")) return "Armour case";
		if (normalized.contains("fancy dress box")) return "Fancy dress box";
		if (normalized.contains("magic wardrobe")) return "Magic wardrobe";
		if (normalized.contains("cape rack")) return "Cape rack";
		if (normalized.contains("toy box")) return "Toy box";
		return trimmed;
	}

	private static String portalDestination(String objectName)
	{
		if (objectName == null) return null;
		String trimmed = objectName.trim();
		String normalized = trimmed.toLowerCase(java.util.Locale.ENGLISH);
		if (!normalized.endsWith(" portal") || normalized.contains("exit portal")
			|| normalized.contains("portal nexus") || normalized.endsWith("space portal")) return null;
		return trimmed.substring(0, trimmed.length() - " portal".length()).trim();
	}

	private static void copyPohSectionIfPresent(Set<String> capabilities, String capability,
		JsonObject oldData, JsonObject newData)
	{
		if (!capabilities.contains(capability)) return;
		newData.add(capability, oldData.has(capability) ? oldData.get(capability).deepCopy() : new JsonArray());
	}

	private static boolean hasCapability(JsonObject data, String expected)
	{
		if (!data.has("capabilities")) return false;
		for (JsonElement capability : data.getAsJsonArray("capabilities"))
		{
			if (expected.equals(capability.getAsString())) return true;
		}
		return false;
	}

	private static JsonArray strings(Iterable<String> values)
	{
		JsonArray result = new JsonArray();
		for (String value : values) result.add(value);
		return result;
	}

	private boolean included(String section)
	{
		switch (section)
		{
			case "skills": return config.includeSkills();
			case "quests": return config.includeQuests();
			case "achievement-diaries": return config.includeDiaries();
			case "combat-achievements": return config.includeCombatAchievements();
			case "bank": return config.includeBank();
			case "inventory": return config.includeInventory();
			case "equipment": return config.includeEquipment();
			case "poh": return config.includePoh();
			case "collection-log": return config.includeCollectionLog();
			case "boats": return config.includeBoats();
			default: return false;
		}
	}

	static JsonObject filterStates(JsonObject source, ExportFilter filter)
	{
		if (filter == ExportFilter.ALL)
		{
			return source.deepCopy();
		}
		JsonObject filtered = new JsonObject();
		for (Map.Entry<String, JsonElement> entry : source.entrySet())
		{
			boolean completed = "completed".equals(entry.getValue().getAsString());
			if ((filter == ExportFilter.COMPLETED && completed) || (filter == ExportFilter.INCOMPLETE && !completed))
			{
				filtered.add(entry.getKey(), entry.getValue());
			}
		}
		return filtered;
	}

	static JsonObject compactItems(JsonArray items)
	{
		JsonObject compact = new JsonObject();
		for (JsonElement element : items)
		{
			JsonObject item = element.getAsJsonObject();
			String name = item.get("name").getAsString();
			int quantity = item.get("quantity").getAsInt();
			int existing = compact.has(name) ? compact.get(name).getAsInt() : 0;
			compact.addProperty(name, existing + quantity);
		}
		return compact;
	}

	private JsonObject filterPoh(JsonObject source)
	{
		JsonObject filtered = source.deepCopy();
		filterPohFacility(filtered, "Portal", "Portal Destinations", config.includePohPortals());
		filterPohFacility(filtered, "Portal Nexus", "Portal Nexus", config.includePohPortalNexus());
		filterPohFacility(filtered, "Treasure Chest", "Treasure Chest", config.includePohTreasureChest());
		filterPohFacility(filtered, "Armour case", "Armour case", config.includePohArmourCase());
		filterPohFacility(filtered, "Fancy dress box", "Fancy dress box", config.includePohFancyDressBox());
		filterPohFacility(filtered, "Magic wardrobe", "Magic wardrobe", config.includePohMagicWardrobe());
		filterPohFacility(filtered, "Cape rack", "Cape rack", config.includePohCapeRack());
		filterPohFacility(filtered, "Toy box", "Toy box", config.includePohToyBox());
		return filtered;
	}

	private static void filterPohFacility(JsonObject data, String capability, String section, boolean included)
	{
		if (included) return;
		data.remove(section);
		if (!data.has("capabilities")) return;
		JsonArray kept = new JsonArray();
		for (JsonElement value : data.getAsJsonArray("capabilities"))
		{
			if (!capability.equals(value.getAsString())) kept.add(value.deepCopy());
		}
		data.add("capabilities", kept);
	}
}
