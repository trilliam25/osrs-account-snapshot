package com.accountsnapshot;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;

@ConfigGroup(AccountSnapshotConfig.GROUP)
public interface AccountSnapshotConfig extends Config
{
	String GROUP = "accountSnapshot";

	@ConfigSection(name = "Export", description = "Snapshot writing behavior", position = 0)
	String exportSection = "export";

	@ConfigSection(name = "Included data", description = "Sections included in the combined snapshot", position = 1)
	String includedSection = "included";

	@ConfigSection(name = "Filters", description = "Progress entries included in the combined snapshot", position = 2)
	String filterSection = "filters";

	@ConfigItem(keyName = "automaticUpdates", name = "Snapshot writing", description = "Manual writes only when a button is pressed. Automatic additionally writes after a complete capture, such as closing the bank; it never interacts with the game", section = exportSection, position = 0)
	default AutomaticUpdates automaticUpdates() { return AutomaticUpdates.MANUAL_ONLY; }

	@ConfigItem(keyName = "formatting", name = "JSON formatting", description = "Compact saves tokens; readable adds indentation", section = exportSection, position = 1)
	default JsonFormatting formatting() { return JsonFormatting.COMPACT; }

	@ConfigItem(keyName = "includeSkills", name = "Skills", description = "Include base levels and experience", section = includedSection, position = 0)
	default boolean includeSkills() { return true; }

	@ConfigItem(keyName = "includeQuests", name = "Quests", description = "Include quests matching the quest filter", section = includedSection, position = 1)
	default boolean includeQuests() { return true; }

	@ConfigItem(keyName = "includeBank", name = "Bank", description = "Include the last bank observed", section = includedSection, position = 2)
	default boolean includeBank() { return true; }

	@ConfigItem(keyName = "includeInventory", name = "Inventory", description = "Include inventory captured with the bank or manual snapshot", section = includedSection, position = 3)
	default boolean includeInventory() { return true; }

	@ConfigItem(keyName = "includeEquipment", name = "Equipment", description = "Include equipment captured with the bank or manual snapshot", section = includedSection, position = 4)
	default boolean includeEquipment() { return true; }

	@ConfigItem(keyName = "includeDiaries", name = "Achievement diaries", description = "Include observed diary data", section = includedSection, position = 5)
	default boolean includeDiaries() { return true; }

	@ConfigItem(keyName = "includeDiaryTasks", name = "↳ Diary Tasks", description = "Include individual diary tasks in exports", section = includedSection, position = 6)
	default boolean includeDiaryTasks() { return false; }

	@ConfigItem(keyName = "includeCombatAchievements", name = "Combat achievements", description = "Include observed combat achievements", section = includedSection, position = 7)
	default boolean includeCombatAchievements() { return true; }

	@ConfigItem(keyName = "includeCollectionLog", name = "Collection log", description = "Include observed collection log slots", section = includedSection, position = 8)
	default boolean includeCollectionLog() { return true; }

	@ConfigItem(keyName = "includeBoats", name = "Sailing boats", description = "Include owned boats and their observed facilities", section = includedSection, position = 9)
	default boolean includeBoats() { return true; }

	@ConfigItem(keyName = "includePoh", name = "POH", description = "Include observed POH capabilities, destinations, and storage", section = includedSection, position = 10)
	default boolean includePoh() { return true; }

	@ConfigItem(keyName = "includePohPortals", name = "↳ Portal destinations", description = "Include ordinary POH portals and their destinations", section = includedSection, position = 11)
	default boolean includePohPortals() { return true; }

	@ConfigItem(keyName = "includePohPortalNexus", name = "↳ Portal Nexus", description = "Include the Portal Nexus and its destinations", section = includedSection, position = 12)
	default boolean includePohPortalNexus() { return true; }

	@ConfigItem(keyName = "includePohTreasureChest", name = "↳ Treasure Chest", description = "Include filled Treasure Chest storage", section = includedSection, position = 13)
	default boolean includePohTreasureChest() { return true; }

	@ConfigItem(keyName = "includePohArmourCase", name = "↳ Armour case", description = "Include filled Armour case storage", section = includedSection, position = 14)
	default boolean includePohArmourCase() { return true; }

	@ConfigItem(keyName = "includePohFancyDressBox", name = "↳ Fancy dress box", description = "Include filled Fancy dress box storage", section = includedSection, position = 15)
	default boolean includePohFancyDressBox() { return true; }

	@ConfigItem(keyName = "includePohMagicWardrobe", name = "↳ Magic wardrobe", description = "Include filled Magic wardrobe storage", section = includedSection, position = 16)
	default boolean includePohMagicWardrobe() { return true; }

	@ConfigItem(keyName = "includePohCapeRack", name = "↳ Cape rack", description = "Include filled Cape rack storage", section = includedSection, position = 17)
	default boolean includePohCapeRack() { return true; }

	@ConfigItem(keyName = "includePohToyBox", name = "↳ Toy box", description = "Include filled Toy box storage", section = includedSection, position = 18)
	default boolean includePohToyBox() { return false; }

	@ConfigItem(keyName = "questFilter", name = "Quests", description = "Quest states included in exports", section = filterSection, position = 0)
	default ExportFilter questFilter() { return ExportFilter.ALL; }

	@ConfigItem(keyName = "diaryFilter", name = "Achievement diaries", description = "Task states included in exports, if tasks are enabled", section = filterSection, position = 1)
	default ExportFilter diaryFilter() { return ExportFilter.ALL; }

	@ConfigItem(keyName = "combatAchievementFilter", name = "Combat achievements", description = "Combat task states included in exports", section = filterSection, position = 3)
	default ExportFilter combatAchievementFilter() { return ExportFilter.COMPLETED; }

	@ConfigItem(keyName = "collectionLogFilter", name = "Collection log", description = "Collection log slot states included in exports", section = filterSection, position = 4)
	default ExportFilter collectionLogFilter() { return ExportFilter.COMPLETED; }
}
