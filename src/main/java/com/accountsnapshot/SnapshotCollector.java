package com.accountsnapshot;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetUtil;
import net.runelite.client.game.ItemManager;
import net.runelite.client.util.Text;

public final class SnapshotCollector
{
	private final Client client;
	private final ItemManager itemManager;

	@Inject
	SnapshotCollector(Client client, ItemManager itemManager)
	{
		this.client = client;
		this.itemManager = itemManager;
	}

	SectionEnvelope collectSkills()
	{
		JsonObject skills = new JsonObject();
		for (Skill skill : Skill.values())
		{
			if (skill == Skill.OVERALL)
			{
				continue;
			}
			JsonObject values = new JsonObject();
			values.addProperty("level", client.getRealSkillLevel(skill));
			values.addProperty("xp", client.getSkillExperience(skill));
			skills.add(displayName(skill.name()), values);
		}
		return complete(skills);
	}

	SectionEnvelope collectQuests()
	{
		JsonObject quests = new JsonObject();
		for (Quest quest : Quest.values())
		{
			quests.addProperty(quest.getName(), normalizeState(quest.getState(client).name()));
		}
		return complete(quests);
	}

	SectionEnvelope collectItems(ItemContainer container)
	{
		return complete(items(container));
	}

	JsonArray items(ItemContainer container)
	{
		JsonArray result = new JsonArray();
		if (container == null)
		{
			return result;
		}

		Map<Integer, Integer> quantities = new LinkedHashMap<>();
		for (Item item : container.getItems())
		{
			if (item.getId() < 0 || item.getQuantity() <= 0)
			{
				continue;
			}
			quantities.merge(item.getId(), item.getQuantity(), Integer::sum);
		}
		for (Map.Entry<Integer, Integer> entry : quantities.entrySet())
		{
			JsonObject item = new JsonObject();
			item.addProperty("id", entry.getKey());
			item.addProperty("name", itemManager.getItemComposition(entry.getKey()).getName());
			item.addProperty("quantity", entry.getValue());
			result.add(item);
		}
		return result;
	}

	SectionEnvelope envelope(JsonArray data)
	{
		return complete(data);
	}

	JsonObject collectInterface(int groupId)
	{
		Set<Widget> visited = Collections.newSetFromMap(new IdentityHashMap<>());
		Set<String> textKeys = new LinkedHashSet<>();
		Set<Integer> itemIds = new LinkedHashSet<>();
		Set<String> slotKeys = new LinkedHashSet<>();
		JsonArray text = new JsonArray();
		JsonArray slots = new JsonArray();

		for (Widget root : client.getWidgetRoots())
		{
			collectWidget(root, groupId, false, visited, textKeys, itemIds, slotKeys, text, slots);
		}

		JsonArray items = new JsonArray();
		for (Integer itemId : itemIds)
		{
			JsonObject item = new JsonObject();
			item.addProperty("id", itemId);
			item.addProperty("name", itemManager.getItemComposition(itemId).getName());
			items.add(item);
		}

		JsonObject result = new JsonObject();
		result.add("text", text);
		result.add("items", items);
		result.add("slots", slots);
		return result;
	}

	JsonObject collectSubtree(int packedId)
	{
		Widget root = client.getWidget(packedId);
		return collectWidgetTree(root);
	}

	JsonObject collectSubtreeIncludingHidden(int packedId)
	{
		return collectWidgetTree(client.getWidget(packedId), true);
	}

	JsonArray collectChildSubtrees(int packedId)
	{
		return collectChildSubtrees(packedId, false);
	}

	JsonArray collectChildSubtreesIncludingHidden(int packedId)
	{
		return collectChildSubtrees(packedId, true);
	}

	private JsonArray collectChildSubtrees(int packedId, boolean includeHidden)
	{
		JsonArray result = new JsonArray();
		Widget root = client.getWidget(packedId);
		if (root == null) return result;
		Set<Widget> children = Collections.newSetFromMap(new IdentityHashMap<>());
		addChildren(children, root.getChildren());
		addChildren(children, root.getDynamicChildren());
		addChildren(children, root.getStaticChildren());
		addChildren(children, root.getNestedChildren());
		for (Widget child : children)
		{
			JsonObject observation = collectWidgetTree(child, includeHidden);
			if (observation.getAsJsonArray("text").size() > 0 || observation.getAsJsonArray("slots").size() > 0)
			{
				result.add(observation);
			}
		}
		return result;
	}

	private JsonObject collectWidgetTree(Widget root)
	{
		return collectWidgetTree(root, false);
	}

	private JsonObject collectWidgetTree(Widget root, boolean includeHidden)
	{
		JsonObject result = new JsonObject();
		JsonArray text = new JsonArray();
		JsonArray slots = new JsonArray();
		result.add("text", text);
		result.add("items", new JsonArray());
		result.add("slots", slots);
		if (root == null) return result;

		Set<Widget> visited = Collections.newSetFromMap(new IdentityHashMap<>());
		Set<String> textKeys = new LinkedHashSet<>();
		Set<Integer> itemIds = new LinkedHashSet<>();
		Set<String> slotKeys = new LinkedHashSet<>();
		collectWidget(root, WidgetUtil.componentToInterface(root.getId()), includeHidden, visited, textKeys,
			itemIds, slotKeys, text, slots);
		JsonArray items = new JsonArray();
		for (Integer itemId : itemIds)
		{
			JsonObject item = new JsonObject();
			item.addProperty("id", itemId);
			item.addProperty("name", itemManager.getItemComposition(itemId).getName());
			items.add(item);
		}
		result.add("items", items);
		return result;
	}

	private static void addChildren(Set<Widget> target, Widget[] children)
	{
		if (children == null) return;
		Collections.addAll(target, children);
	}

	private static void collectWidget(Widget widget, int groupId, boolean includeHidden, Set<Widget> visited,
		Set<String> textKeys, Set<Integer> itemIds, Set<String> slotKeys, JsonArray text, JsonArray slots)
	{
		if (widget == null || !visited.add(widget)) return;
		boolean inGroup = WidgetUtil.componentToInterface(widget.getId()) == groupId;
		if (inGroup && (includeHidden || !widget.isHidden()))
		{
			String rawText = widget.getText();
			String value = clean(rawText);
			if (value.isEmpty()) value = clean(widget.getName());
			String key = widget.getId() + ":" + widget.getIndex() + "\u0000" + value + '\u0000' + widget.getTextColor();
			if (!value.isEmpty() && textKeys.add(key))
			{
				JsonObject entry = new JsonObject();
				entry.addProperty("text", value);
				entry.addProperty("color", widget.getTextColor());
				entry.addProperty("componentId", widget.getId());
				entry.addProperty("parentId", widget.getParentId());
				entry.addProperty("index", widget.getIndex());
				entry.addProperty("completed", rawText != null && rawText.toLowerCase().contains("<str>"));
				text.add(entry);
			}
			if (widget.getItemId() > 0)
			{
				itemIds.add(widget.getItemId());
				String slotKey = widget.getId() + ":" + widget.getIndex() + ":" + widget.getItemId();
				if (slotKeys.add(slotKey))
				{
					JsonObject slot = new JsonObject();
					slot.addProperty("id", widget.getItemId());
					slot.addProperty("quantity", widget.getItemQuantity());
					slot.addProperty("opacity", widget.getOpacity());
					slots.add(slot);
				}
			}
		}

		collectChildren(widget.getChildren(), groupId, includeHidden, visited, textKeys, itemIds, slotKeys, text, slots);
		collectChildren(widget.getDynamicChildren(), groupId, includeHidden, visited, textKeys, itemIds, slotKeys, text, slots);
		collectChildren(widget.getStaticChildren(), groupId, includeHidden, visited, textKeys, itemIds, slotKeys, text, slots);
		collectChildren(widget.getNestedChildren(), groupId, includeHidden, visited, textKeys, itemIds, slotKeys, text, slots);
	}

	private static void collectChildren(Widget[] children, int groupId, boolean includeHidden, Set<Widget> visited,
		Set<String> textKeys, Set<Integer> itemIds, Set<String> slotKeys, JsonArray text, JsonArray slots)
	{
		if (children == null) return;
		for (Widget child : children)
		{
			collectWidget(child, groupId, includeHidden, visited, textKeys, itemIds, slotKeys, text, slots);
		}
	}

	private static String clean(String value)
	{
		return value == null ? "" : Text.removeTags(value).replace('\u00A0', ' ').trim().replaceAll("\\s+", " ");
	}

	private static SectionEnvelope complete(JsonObject data)
	{
		return new SectionEnvelope(Instant.now(), true, Collections.singletonList("all"), Collections.emptyList(), data);
	}

	private static SectionEnvelope complete(JsonArray data)
	{
		return new SectionEnvelope(Instant.now(), true, Collections.singletonList("all"), Collections.emptyList(), data);
	}

	private static String normalizeState(String state)
	{
		switch (state)
		{
			case "FINISHED": return "completed";
			case "IN_PROGRESS": return "in_progress";
			default: return "not_started";
		}
	}

	private static String displayName(String enumName)
	{
		StringBuilder result = new StringBuilder();
		Arrays.stream(enumName.toLowerCase().split("_")).forEach(part ->
		{
			if (result.length() > 0) result.append(' ');
			result.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
		});
		return result.toString();
	}
}
