package com.accountsnapshot;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.runelite.api.gameval.InterfaceID;

final class InterfaceParsers
{
	private static final Set<String> TIERS = new LinkedHashSet<>(Arrays.asList(
		"Easy", "Medium", "Hard", "Elite", "Master", "Grandmaster"));
	private static final Set<String> COMBAT_TYPES = new LinkedHashSet<>(Arrays.asList(
		"Kill Count", "Mechanical", "Perfection", "Restriction", "Speed", "Stamina"));
	private static final Map<String, String> OVERVIEW_LABELS = new LinkedHashMap<>();

	static
	{
		OVERVIEW_LABELS.put("total points", "totalPoints");
		OVERVIEW_LABELS.put("tasks completed", "tasksCompleted");
		OVERVIEW_LABELS.put("boss kill count", "bossKillCount");
		OVERVIEW_LABELS.put("skilling boss kill count", "skillingBossKillCount");
		OVERVIEW_LABELS.put("raid completions", "raidCompletions");
		OVERVIEW_LABELS.put("top boss", "topBoss");
		OVERVIEW_LABELS.put("top skilling boss", "topSkillingBoss");
		OVERVIEW_LABELS.put("top raid", "topRaid");
	}

	private InterfaceParsers() {}

	static JsonArray diaryTasks(JsonObject observation)
	{
		List<TextEntry> entries = textEntries(observation);
		JsonArray tasks = new JsonArray();
		Set<String> seen = new LinkedHashSet<>();
		String tier = "Unknown";
		for (TextEntry entry : entries)
		{
			String tierName = tier(entry.text);
			if (tierName != null)
			{
				tier = tierName;
				continue;
			}
			if (!looksLikeTask(entry.text) || !seen.add(entry.text)) continue;
			JsonObject task = new JsonObject();
			task.addProperty("task", entry.text);
			task.addProperty("tier", tier);
			task.addProperty("status", entry.completed || isCompletedColor(entry.color) ? "Complete" : "Incomplete");
			tasks.add(task);
		}
		return tasks;
	}

	static JsonArray combatTasks(JsonObject observation)
	{
		List<TextEntry> entries = textEntries(observation);
		JsonArray tasks = new JsonArray();
		Set<String> seen = new LinkedHashSet<>();
		for (TextEntry entry : entries)
		{
			if (entry.componentId != InterfaceID.CaTasks.TASKS_NAME || !looksLikeTask(entry.text)
				|| !seen.add(entry.text)) continue;
			JsonObject task = new JsonObject();
			task.addProperty("task", entry.text);
			task.addProperty("status", entry.completed || isCompletedColor(entry.color) ? "Complete" : "Incomplete");
			tasks.add(task);
		}
		if (tasks.size() > 0) return tasks;

		// Task rows render as name, type, monster, and description on clients where the tier is an icon.
		for (int i = 1; i < entries.size(); i++)
		{
			if (!containsIgnoreCase(COMBAT_TYPES, entries.get(i).text)) continue;
			TextEntry name = entries.get(i - 1);
			if (!looksLikeTask(name.text) || !seen.add(name.text)) continue;
			JsonObject task = new JsonObject();
			task.addProperty("task", name.text);
			task.addProperty("status", name.completed || isCompletedColor(name.color) ? "Complete" : "Incomplete");
			tasks.add(task);
		}
		if (tasks.size() > 0) return tasks;

		// Compatibility fallback for clients where cloned components do not retain the template id.
		for (int i = 4; i < entries.size(); i++)
		{
			String tier = tier(entries.get(i).text);
			if (tier == null) continue;
			TextEntry name = entries.get(i - 4);
			if (!looksLikeTask(name.text) || !seen.add(name.text)) continue;
			JsonObject task = new JsonObject();
			task.addProperty("task", name.text);
			task.addProperty("status", name.completed || isCompletedColor(name.color) ? "Complete" : "Incomplete");
			tasks.add(task);
		}
		return tasks;
	}

	static JsonObject combatOverview(JsonObject observation)
	{
		List<TextEntry> entries = textEntries(observation);
		JsonObject overview = new JsonObject();
		for (int i = 0; i < entries.size(); i++)
		{
			String text = entries.get(i).text;
			String normalized = normalize(text);
			for (Map.Entry<String, String> label : OVERVIEW_LABELS.entrySet())
			{
				if (!normalized.startsWith(label.getKey())) continue;
				String value = valueAfterLabel(text, label.getKey());
				if (value.isEmpty() && i + 1 < entries.size()) value = entries.get(i + 1).text;
				if (!value.isEmpty()) overview.addProperty(label.getValue(), value);
				break;
			}
		}
		return overview;
	}

	static JsonArray collectionSlots(JsonObject observation, Map<Integer, String> itemNames)
	{
		JsonArray result = new JsonArray();
		if (!observation.has("slots")) return result;
		Set<Integer> seen = new LinkedHashSet<>();
		for (JsonElement element : observation.getAsJsonArray("slots"))
		{
			JsonObject slot = element.getAsJsonObject();
			int id = slot.get("id").getAsInt();
			if (!seen.add(id)) continue;
			JsonObject item = new JsonObject();
			item.addProperty("id", id);
			item.addProperty("name", itemNames.getOrDefault(id, "Unknown item"));
			int quantity = slot.get("quantity").getAsInt();
			if (quantity > 0) item.addProperty("quantity", quantity);
			item.addProperty("status", slot.get("opacity").getAsInt() == 0 ? "Obtained" : "Missing");
			result.add(item);
		}
		return result;
	}

	static JsonArray filledStorageItems(JsonObject observation, Map<Integer, String> itemNames)
	{
		JsonArray result = new JsonArray();
		if (!observation.has("slots")) return result;
		Set<Integer> seen = new LinkedHashSet<>();
		for (JsonElement element : observation.getAsJsonArray("slots"))
		{
			JsonObject slot = element.getAsJsonObject();
			int id = slot.get("id").getAsInt();
			if (slot.get("opacity").getAsInt() != 0 || !seen.add(id)) continue;
			JsonObject item = new JsonObject();
			item.addProperty("id", id);
			item.addProperty("name", itemNames.getOrDefault(id, "Unknown item"));
			result.add(item);
		}
		return result;
	}

	static List<String> textValues(JsonObject observation)
	{
		List<String> result = new ArrayList<>();
		for (TextEntry entry : textEntries(observation)) result.add(entry.text);
		return result;
	}

	static String componentText(JsonObject observation, int componentId)
	{
		for (TextEntry entry : textEntries(observation))
		{
			if (entry.componentId == componentId) return entry.text;
		}
		return "";
	}

	static JsonArray sailingBoats(JsonArray rowObservations, JsonObject fullObservation)
	{
		JsonArray boats = new JsonArray();
		for (JsonElement row : rowObservations)
		{
			JsonObject boat = sailingBoat(textValues(row.getAsJsonObject()));
			if (boat != null) mergeParsedBoat(boats, boat);
		}
		if (boats.size() == 0)
		{
			List<String> values = textValues(fullObservation);
			for (int i = 1; i < values.size(); i++)
			{
				String size = boatSize(values.get(i));
				if (size == null || !looksLikeBoatName(values.get(i - 1))) continue;
				JsonObject boat = new JsonObject();
				boat.addProperty("name", values.get(i - 1));
				boat.addProperty("size", size);
				mergeParsedBoat(boats, boat);
			}
		}
		return enrichKnownSailingBoats(boats, fullObservation);
	}

	static JsonArray enrichKnownSailingBoats(JsonArray knownBoats, JsonObject observation)
	{
		JsonArray boats = knownBoats.deepCopy();
		for (JsonElement boat : boats)
		{
			JsonObject value = boat.getAsJsonObject();
			if (value.has("facilities")) value.add("facilities", filterBuiltFacilities(value.getAsJsonArray("facilities")));
		}
		List<String> values = textValues(observation);
		applySelectionFacilities(boats, values);
		for (int i = 0; i < values.size(); i++)
		{
			String value = values.get(i);
			JsonObject selected = selectedBoatBefore(boats, values, i);
			if (selected == null) continue;
			String size = boatSize(value);
			if (size != null) selected.addProperty("size", size);
			if (looksLikeBuiltFacility(value)) addUnique(selected, "facilities", value);
			if (isLabeledBoatPart(value)) addUnique(selected, "boatParts", partWithValue(values, i));
		}
		return boats;
	}

	static JsonArray sailingFacilities(JsonArray rowObservations, JsonObject fullObservation)
	{
		LinkedHashSet<String> facilities = new LinkedHashSet<>();
		for (JsonElement row : rowObservations)
		{
			for (String value : textValues(row.getAsJsonObject()))
			{
				if (looksLikeBuiltFacility(value))
				{
					facilities.add(value);
					break;
				}
			}
		}
		if (facilities.isEmpty())
		{
			for (String value : textValues(fullObservation)) if (looksLikeBuiltFacility(value)) facilities.add(value);
		}
		JsonArray result = new JsonArray();
		for (String facility : facilities) result.add(facility);
		return result;
	}

	private static JsonObject sailingBoat(List<String> values)
	{
		String name = null;
		String size = null;
		JsonArray details = new JsonArray();
		JsonArray facilities = new JsonArray();
		JsonArray boatParts = new JsonArray();
		boolean inFacilities = false;
		boolean inBoatParts = false;
		for (int i = 0; i < values.size(); i++)
		{
			String value = values.get(i);
			String normalized = normalize(value);
			if (isFacilitiesHeading(normalized))
			{
				inFacilities = true;
				inBoatParts = false;
				continue;
			}
			if (isBoatPartsHeading(normalized))
			{
				inBoatParts = true;
				inFacilities = false;
				continue;
			}
			if ((inFacilities || inBoatParts) && isBoatDetailHeading(normalized))
			{
				inFacilities = false;
				inBoatParts = false;
			}
			if (inFacilities && looksLikeFacility(value))
			{
				facilities.add(value);
				continue;
			}
			if (inBoatParts && looksLikeBoatPart(value))
			{
				boatParts.add(partWithValue(values, i));
				if (isStandalonePartLabel(value) && i + 1 < values.size()) i++;
				continue;
			}
			if (isLabeledBoatPart(value))
			{
				boatParts.add(partWithValue(values, i));
				continue;
			}
			String parsedSize = boatSize(value);
			if (parsedSize != null) size = parsedSize;
			else if (normalize(value).startsWith("name ") && value.contains(":"))
				name = value.substring(value.indexOf(':') + 1).trim();
			else if (name == null && looksLikeBoatName(value)) name = value;
			else if (isBoatDetail(value)) details.add(value);
		}
		if (name == null) return null;
		JsonObject boat = new JsonObject();
		boat.addProperty("name", name);
		if (size != null) boat.addProperty("size", size);
		if (details.size() > 0) boat.add("details", details);
		if (facilities.size() > 0) boat.add("facilities", facilities);
		if (boatParts.size() > 0) boat.add("boatParts", deduplicate(boatParts));
		return boat;
	}

	private static void mergeParsedBoat(JsonArray boats, JsonObject incoming)
	{
		for (JsonElement element : boats)
		{
			JsonObject existing = element.getAsJsonObject();
			if (!existing.get("name").getAsString().equalsIgnoreCase(incoming.get("name").getAsString())) continue;
			for (Map.Entry<String, JsonElement> value : incoming.entrySet())
			{
				if (!existing.has(value.getKey()) || "facilities".equals(value.getKey())
					|| "boatParts".equals(value.getKey()))
					existing.add(value.getKey(), value.getValue().deepCopy());
			}
			return;
		}
		boats.add(incoming);
	}

	private static void applySelectionFacilities(JsonArray boats, List<String> values)
	{
		for (int heading = 0; heading < values.size(); heading++)
		{
			if (!isFacilitiesHeading(normalize(values.get(heading)))) continue;
			JsonObject selected = null;
			for (int i = heading - 1; i >= 0 && selected == null; i--)
			{
				for (JsonElement boat : boats)
				{
					JsonObject candidate = boat.getAsJsonObject();
					if (candidate.get("name").getAsString().equalsIgnoreCase(values.get(i)))
					{
						selected = candidate;
						break;
					}
				}
			}
			if (selected == null && boats.size() == 1) selected = boats.get(0).getAsJsonObject();
			if (selected == null) continue;
			LinkedHashSet<String> facilities = new LinkedHashSet<>();
			for (int i = heading + 1; i < values.size(); i++)
			{
				String normalized = normalize(values.get(i));
				if (isBoatPartsHeading(normalized) || isBoatDetailHeading(normalized)) break;
				if (looksLikeFacility(values.get(i))) facilities.add(values.get(i));
			}
			if (!facilities.isEmpty()) selected.add("facilities", strings(facilities));
		}
		applySelectionBoatParts(boats, values);
	}

	private static void applySelectionBoatParts(JsonArray boats, List<String> values)
	{
		for (int heading = 0; heading < values.size(); heading++)
		{
			if (!isBoatPartsHeading(normalize(values.get(heading)))) continue;
			JsonObject selected = selectedBoatBefore(boats, values, heading);
			if (selected == null) continue;
			LinkedHashSet<String> parts = new LinkedHashSet<>();
			for (int i = heading + 1; i < values.size(); i++)
			{
				String normalized = normalize(values.get(i));
				if (isFacilitiesHeading(normalized) || isBoatDetailHeading(normalized)) break;
				if (looksLikeBoatPart(values.get(i)))
				{
					parts.add(partWithValue(values, i));
					if (isStandalonePartLabel(values.get(i)) && i + 1 < values.size()) i++;
				}
			}
			if (!parts.isEmpty()) selected.add("boatParts", strings(parts));
		}
	}

	private static JsonObject selectedBoatBefore(JsonArray boats, List<String> values, int heading)
	{
		for (int i = heading - 1; i >= 0; i--)
		{
			for (JsonElement boat : boats)
			{
				JsonObject candidate = boat.getAsJsonObject();
				if (candidate.get("name").getAsString().equalsIgnoreCase(values.get(i))) return candidate;
			}
		}
		return boats.size() == 1 ? boats.get(0).getAsJsonObject() : null;
	}

	private static boolean isBoatDetailHeading(String normalized)
	{
		return normalized.equals("stats") || normalized.equals("crew") || normalized.equals("cargo")
			|| normalized.equals("cargo hold") || normalized.equals("boat details")
			|| normalized.equals("customisation") || normalized.equals("buttons");
	}

	private static boolean isFacilitiesHeading(String normalized)
	{
		return normalized.equals("facilities") || normalized.equals("amenities");
	}

	private static boolean isBoatPartsHeading(String normalized)
	{
		return normalized.equals("boat parts") || normalized.equals("parts")
			|| normalized.equals("ship parts") || normalized.equals("components");
	}

	private static boolean looksLikeBoatPart(String value)
	{
		String normalized = normalize(value);
		if (value.length() < 2 || normalized.matches("[0-9 /%]+")) return false;
		return !normalized.equals("boat parts") && !normalized.equals("parts")
			&& !normalized.equals("ship parts") && !normalized.equals("components")
			&& !normalized.equals("empty") && !normalized.equals("none")
			&& !normalized.equals("change") && !normalized.equals("select");
	}

	private static boolean isLabeledBoatPart(String value)
	{
		String normalized = normalize(value);
		for (String label : Arrays.asList("hull", "sail", "rudder", "helm", "figurehead", "deck",
			"keel", "anchor", "ram", "flag", "paint", "nameplate"))
		{
			if (normalized.equals(label) || normalized.startsWith(label + " ")) return true;
		}
		return false;
	}

	private static String partWithValue(List<String> values, int index)
	{
		String part = values.get(index);
		if (part.contains(":")) return part;
		if (isStandalonePartLabel(part) && index + 1 < values.size())
		{
			String value = values.get(index + 1);
			if (looksLikeBoatPart(value) && !isLabeledBoatPart(value)) return part + ": " + value;
		}
		return part;
	}

	private static boolean isStandalonePartLabel(String value)
	{
		return isLabeledBoatPart(value) && normalize(value).split(" ").length == 1;
	}

	private static JsonArray deduplicate(JsonArray values)
	{
		LinkedHashSet<String> unique = new LinkedHashSet<>();
		for (JsonElement value : values) unique.add(value.getAsString());
		return strings(unique);
	}

	private static String boatSize(String value)
	{
		String normalized = normalize(value);
		if ((normalized.startsWith("size ") || normalized.startsWith("boat size ")) && value.contains(":"))
		{
			String size = value.substring(value.indexOf(':') + 1).trim();
			if (!size.isEmpty()) return size;
		}
		if (normalized.equals("small") || normalized.equals("small boat") || normalized.equals("size small")) return "Small";
		if (normalized.equals("large") || normalized.equals("large boat") || normalized.equals("size large")) return "Large";
		if (normalized.equals("colossal") || normalized.equals("colossal boat") || normalized.equals("size colossal")) return "Colossal";
		if (normalized.equals("medium") || normalized.equals("medium boat") || normalized.equals("size medium")) return "Medium";
		return null;
	}

	private static boolean looksLikeBoatName(String value)
	{
		String normalized = normalize(value);
		return value.length() >= 2 && !normalized.matches("[0-9 /]+")
			&& !normalized.contains("select a boat") && !normalized.equals("boats")
			&& !normalized.equals("board") && !normalized.equals("call")
			&& !normalized.equals("view details") && !normalized.equals("details")
			&& !normalized.equals("not steering") && !normalized.startsWith("repairs ")
			&& !normalized.contains("cargo hold") && boatSize(value) == null;
	}

	private static boolean isBoatDetail(String value)
	{
		String normalized = normalize(value);
		return value.contains(":") || normalized.contains("capacity") || normalized.contains("crew")
			|| normalized.contains("speed") || normalized.contains("health");
	}

	private static boolean looksLikeFacility(String value)
	{
		String normalized = normalize(value);
		if (value.length() < 2 || normalized.matches("[0-9 /%]+")) return false;
		return !(normalized.equals("facilities") || normalized.equals("facility") || normalized.equals("crew")
			|| normalized.equals("stats") || normalized.equals("health") || normalized.equals("repair")
			|| normalized.equals("empty") || normalized.equals("none") || normalized.equals("unoccupied")
			|| normalized.equals("add facility") || normalized.equals("ready") || normalized.equals("active")
			|| normalized.equals("inactive") || normalized.equals("damaged") || normalized.equals("disabled")
			|| normalized.equals("operational") || normalized.startsWith("condition ")
			|| normalized.startsWith("durability ")
			|| normalized.startsWith("assigned to") || normalized.startsWith("status "));
	}

	private static boolean looksLikeBuiltFacility(String value)
	{
		String normalized = normalize(value);
		for (String keyword : Arrays.asList("cannon", "cargo hold", "range", "inoculation", "inoculator",
			"salvaging hook", "salvaging station", "trawling net", "chum station", "chum spreader",
			"wind catcher", "gale catcher", "crystal extractor", "teleport focus", "fathom stone",
			"fathom pearl", "keg", "anchor", "ballistic attractor", "bosun s workbench"))
		{
			if (normalized.contains(keyword)) return true;
		}
		return false;
	}

	static JsonArray filterBuiltFacilities(JsonArray values)
	{
		JsonArray result = new JsonArray();
		LinkedHashSet<String> seen = new LinkedHashSet<>();
		for (JsonElement value : values)
		{
			String name = value.getAsString();
			if (looksLikeBuiltFacility(name) && seen.add(name.toLowerCase(Locale.ENGLISH))) result.add(name);
		}
		return result;
	}

	private static void addUnique(JsonObject target, String property, String value)
	{
		JsonArray values = target.has(property) ? target.getAsJsonArray(property) : new JsonArray();
		for (JsonElement existing : values)
		{
			if (existing.getAsString().equalsIgnoreCase(value)) return;
		}
		values.add(value);
		target.add(property, values);
	}

	private static JsonArray strings(Iterable<String> values)
	{
		JsonArray result = new JsonArray();
		for (String value : values) result.add(value);
		return result;
	}

	private static List<TextEntry> textEntries(JsonObject observation)
	{
		List<TextEntry> result = new ArrayList<>();
		if (observation == null || !observation.has("text")) return result;
		for (JsonElement element : observation.getAsJsonArray("text"))
		{
			JsonObject entry = element.getAsJsonObject();
			result.add(new TextEntry(entry.get("text").getAsString(), entry.get("color").getAsInt(),
				entry.has("componentId") ? entry.get("componentId").getAsInt() : -1,
				entry.has("completed") && entry.get("completed").getAsBoolean()));
		}
		return result;
	}

	private static boolean looksLikeTask(String text)
	{
		String normalized = normalize(text);
		if (text.length() < 8 || normalized.matches("[0-9, /]+")) return false;
		for (String region : RefreshChecklistService.DIARY_REGIONS)
		{
			if (normalize(region).equals(normalized)) return false;
		}
		return !(normalized.contains("achievement diary") || normalized.contains("achievement diaries")
			|| normalized.endsWith("area tasks") || normalized.endsWith(" tasks")
			|| normalized.contains("combat achievements")
			|| normalized.startsWith("tier:") || normalized.startsWith("type:")
			|| normalized.startsWith("monster:") || normalized.startsWith("completed:")
			|| normalized.equals("tasks") || normalized.equals("rewards") || normalized.equals("close"));
	}

	private static String tier(String text)
	{
		String cleaned = text.replace(" Diary", "").replace(" Tasks", "").trim();
		for (String tier : TIERS)
		{
			if (tier.equalsIgnoreCase(cleaned)) return tier;
		}
		return null;
	}

	private static boolean isCompletedColor(int color)
	{
		int red = color >> 16 & 0xff;
		int green = color >> 8 & 0xff;
		int blue = color & 0xff;
		return green >= 128 && green > red * 3 / 2 && green > blue;
	}

	private static String valueAfterLabel(String original, String normalizedLabel)
	{
		int separator = original.indexOf(':');
		if (separator >= 0) return original.substring(separator + 1).trim();
		String normalized = normalize(original);
		if (normalized.length() <= normalizedLabel.length()) return "";
		return original.substring(Math.min(original.length(), normalizedLabel.length())).trim();
	}

	private static String normalize(String value)
	{
		return value.toLowerCase(Locale.ENGLISH).replaceAll("[^a-z0-9]+", " ").trim();
	}

	private static boolean containsIgnoreCase(Set<String> values, String candidate)
	{
		for (String value : values)
		{
			if (value.equalsIgnoreCase(candidate)) return true;
		}
		return false;
	}

	private static final class TextEntry
	{
		private final String text;
		private final int color;
		private final int componentId;
		private final boolean completed;

		private TextEntry(String text, int color, int componentId, boolean completed)
		{
			this.text = text;
			this.color = color;
			this.componentId = componentId;
			this.completed = completed;
		}
	}
}
