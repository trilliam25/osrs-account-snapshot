package com.accountsnapshot;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;

public final class RefreshChecklistService
{
	static final List<String> DIARY_REGIONS = Collections.unmodifiableList(Arrays.asList(
		"Ardougne", "Desert", "Falador", "Fremennik", "Kandarin", "Karamja",
		"Kourend & Kebos", "Lumbridge & Draynor", "Morytania", "Varrock",
		"Western Provinces", "Wilderness"));

	private final Map<String, RefreshTask> tasks = new LinkedHashMap<>();
	private final Set<String> enabledPohTaskIds = new LinkedHashSet<>();
	private boolean includePohChecklist = true;

	@Inject
	RefreshChecklistService()
	{
		initialize(Collections.emptySet(), Collections.emptySet(), Collections.emptySet(), false);
	}

	synchronized void initialize(Set<String> cachedSections, Set<String> cachedDiaryRegions,
		Set<String> cachedPohCapabilities, boolean includeDiaryRegions)
	{
		enableAllPohTasks();
		includePohChecklist = true;
		tasks.clear();
		add("bank", "View the full bank (All tab), then close it", cachedSections.contains("bank"));
		add("achievement-diaries", "Open Achievement Diaries", cachedSections.contains("achievement-diaries"));
		if (includeDiaryRegions)
		{
			for (String region : DIARY_REGIONS)
			{
				add(diaryId(region), "View " + region + " diary tasks", cachedDiaryRegions.contains(region));
			}
		}
		add("combat-overview", "Open Combat Achievements - Overview", cachedSections.contains("combat-achievements"));
		add("combat-tasks", "Open Combat Achievements - Tasks (all filters: All)", cachedSections.contains("combat-achievements"));
		add("collection-log", "Review Collection Log pages", cachedSections.contains("collection-log"));
		add("boats-selection", "Open the ship selection screen", cachedSections.contains("boats"));
		add("boats-boarded", "Board each sailing boat to record its facilities", cachedSections.contains("boats"));
		add("poh", "Visit your POH", cachedSections.contains("poh"));
		for (String capability : cachedPohCapabilities) addPohTasks(capability.toLowerCase(Locale.ENGLISH), true);
	}

	synchronized void initialize(Set<String> cachedSections, Set<String> cachedDiaryRegions,
		Set<String> cachedPohCapabilities, AccountSnapshotConfig config)
	{
		tasks.clear();
		includePohChecklist = config.includePoh();
		configurePohTasks(config);
		if (config.includeBank())
		{
			add("bank", "View the full bank (All tab), then close it", cachedSections.contains("bank"));
		}
		if (config.includeDiaries())
		{
			add("achievement-diaries", "Open Achievement Diaries", cachedSections.contains("achievement-diaries"));
			if (config.includeDiaryTasks())
			{
				for (String region : DIARY_REGIONS)
				{
					add(diaryId(region), "View " + region + " diary tasks", cachedDiaryRegions.contains(region));
				}
			}
		}
		if (config.includeCombatAchievements())
		{
			add("combat-overview", "Open Combat Achievements - Overview", cachedSections.contains("combat-achievements"));
			add("combat-tasks", "Open Combat Achievements - Tasks (all filters: All)", cachedSections.contains("combat-achievements"));
		}
		if (config.includeCollectionLog())
		{
			add("collection-log", "Review Collection Log pages", cachedSections.contains("collection-log"));
		}
		if (config.includeBoats())
		{
			add("boats-selection", "Open the ship selection screen", cachedSections.contains("boats"));
			add("boats-boarded", "Board each sailing boat to record its facilities", cachedSections.contains("boats"));
		}
		if (includePohChecklist)
		{
			add("poh", "Visit your POH", cachedSections.contains("poh"));
			for (String capability : cachedPohCapabilities) addPohTasks(capability.toLowerCase(Locale.ENGLISH), true);
		}
	}

	synchronized void updated(String id)
	{
		RefreshTask task = tasks.get(id);
		if (task != null)
		{
			tasks.put(id, task.withStatus(RefreshStatus.UPDATED));
		}
	}

	synchronized void updatedDiaryRegion(String region)
	{
		updated("achievement-diaries");
		updated(diaryId(region));
	}

	synchronized boolean discoverPohObject(String objectName)
	{
		if (!includePohChecklist) return false;
		if (objectName == null || objectName.isEmpty() || "null".equalsIgnoreCase(objectName)) return false;
		String normalized = objectName.toLowerCase(Locale.ENGLISH);
		if (!isRecognizedPohFeature(normalized)) return false;

		updated("poh");
		addPohTasks(normalized, false);
		return true;
	}

	synchronized void completePohInteraction(String target)
	{
		if (target == null) return;
		String normalized = target.toLowerCase(Locale.ENGLISH);
		updateMatching(normalized, "armour case", "poh-armour-case");
		updateMatching(normalized, "magic wardrobe", "poh-magic-wardrobe");
		updateMatching(normalized, "cape rack", "poh-cape-rack");
		updateMatching(normalized, "treasure chest", "poh-treasure-chest");
		updateMatching(normalized, "toy box", "poh-toy-box");
		updateMatching(normalized, "fancy dress box", "poh-fancy-dress-box");
		updateMatching(normalized, "portal nexus", "poh-portal-nexus");
	}

	public synchronized List<RefreshTask> tasks()
	{
		return Collections.unmodifiableList(new ArrayList<>(tasks.values()));
	}

	private void add(String id, String label, boolean cached)
	{
		tasks.putIfAbsent(id, new RefreshTask(id, label, cached ? RefreshStatus.CACHED : RefreshStatus.MISSING));
	}

	private void addPohTasks(String normalized, boolean cached)
	{
		addPohTask(normalized, "armour case", "poh-armour-case", "Open the armour case", cached);
		addPohTask(normalized, "magic wardrobe", "poh-magic-wardrobe", "Open the magic wardrobe", cached);
		addPohTask(normalized, "cape rack", "poh-cape-rack", "Open the cape rack", cached);
		addPohTask(normalized, "treasure chest", "poh-treasure-chest", "Open the treasure chest", cached);
		addPohTask(normalized, "toy box", "poh-toy-box", "Open the toy box", cached);
		addPohTask(normalized, "fancy dress box", "poh-fancy-dress-box", "Open the fancy dress box", cached);
		addPohTask(normalized, "portal nexus", "poh-portal-nexus", "View Portal Nexus teleports", cached);
	}

	private void addPohTask(String normalized, String match, String id, String label, boolean cached)
	{
		if (enabledPohTaskIds.contains(id) && normalized.contains(match)) add(id, label, cached);
	}

	private void configurePohTasks(AccountSnapshotConfig config)
	{
		enabledPohTaskIds.clear();
		if (config.includePohPortalNexus()) enabledPohTaskIds.add("poh-portal-nexus");
		if (config.includePohTreasureChest()) enabledPohTaskIds.add("poh-treasure-chest");
		if (config.includePohArmourCase()) enabledPohTaskIds.add("poh-armour-case");
		if (config.includePohFancyDressBox()) enabledPohTaskIds.add("poh-fancy-dress-box");
		if (config.includePohMagicWardrobe()) enabledPohTaskIds.add("poh-magic-wardrobe");
		if (config.includePohCapeRack()) enabledPohTaskIds.add("poh-cape-rack");
		if (config.includePohToyBox()) enabledPohTaskIds.add("poh-toy-box");
	}

	private void enableAllPohTasks()
	{
		enabledPohTaskIds.clear();
		enabledPohTaskIds.addAll(Arrays.asList("poh-portal-nexus", "poh-treasure-chest", "poh-armour-case",
			"poh-fancy-dress-box", "poh-magic-wardrobe", "poh-cape-rack", "poh-toy-box"));
	}

	private void updateMatching(String target, String match, String id)
	{
		if (target.contains(match)) updated(id);
	}

	private static String diaryId(String region)
	{
		return "diary-" + region.toLowerCase(Locale.ENGLISH).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
	}

	private static boolean isRecognizedPohFeature(String name)
	{
		if (name.endsWith(" space") || name.contains("exit portal")) return false;
		return name.contains("pool") || name.contains("altar") || name.contains("portal")
			|| name.contains("jewellery box") || name.contains("spirit tree") || name.contains("fairy ring")
			|| name.contains("armour case") || name.contains("magic wardrobe") || name.contains("cape rack")
			|| name.contains("treasure chest") || name.contains("toy box") || name.contains("fancy dress box");
	}

	public enum RefreshStatus
	{
		MISSING,
		CACHED,
		UPDATED
	}

	public static final class RefreshTask
	{
		private final String id;
		private final String label;
		private final RefreshStatus status;

		private RefreshTask(String id, String label, RefreshStatus status)
		{
			this.id = id;
			this.label = label;
			this.status = status;
		}

		public String getId() { return id; }
		public String getLabel() { return label; }
		public RefreshStatus getStatus() { return status; }
		public boolean isComplete() { return status == RefreshStatus.UPDATED; }
		private RefreshTask withStatus(RefreshStatus newStatus) { return new RefreshTask(id, label, newStatus); }
	}
}
