package com.accountsnapshot;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RefreshChecklistServiceTest
{
	@Test
	public void tasksCanCompleteInAnyOrder()
	{
		RefreshChecklistService service = new RefreshChecklistService();
		service.updated("combat-overview");
		service.updated("bank");

		assertTrue(task(service.tasks(), "combat-overview").isComplete());
		assertFalse(task(service.tasks(), "combat-tasks").isComplete());
		assertTrue(task(service.tasks(), "bank").isComplete());
		assertFalse(task(service.tasks(), "poh").isComplete());
		assertEquals("poh", service.tasks().get(service.tasks().size() - 1).getId());
	}

	@Test
	public void cachedDataStartsGrayAndDiaryRegionsAreInsertedAfterDiarySummary()
	{
		RefreshChecklistService service = new RefreshChecklistService();
		service.initialize(
			new HashSet<>(Collections.singletonList("achievement-diaries")),
			new HashSet<>(Collections.singletonList("Ardougne")),
			Collections.emptySet(),
			true);

		assertEquals(RefreshChecklistService.RefreshStatus.CACHED,
			task(service.tasks(), "achievement-diaries").getStatus());
		assertEquals(RefreshChecklistService.RefreshStatus.CACHED,
			task(service.tasks(), "diary-ardougne").getStatus());
		assertEquals("diary-ardougne", service.tasks().get(2).getId());
	}

	@Test
	public void discoveredPohFeaturesAddConditionalFollowUps()
	{
		RefreshChecklistService service = new RefreshChecklistService();
		assertTrue(service.discoverPohObject("Marble portal nexus"));
		assertTrue(service.discoverPohObject("Oak armour case"));

		assertTrue(task(service.tasks(), "poh").isComplete());
		assertFalse(task(service.tasks(), "poh-portal-nexus").isComplete());
		assertFalse(task(service.tasks(), "poh-armour-case").isComplete());

		service.completePohInteraction("<col=ffff>Oak armour case</col>");
		assertTrue(task(service.tasks(), "poh-armour-case").isComplete());
	}

	@Test
	public void uncheckedIncludedDataIsOmittedFromChecklist()
	{
		AccountSnapshotConfig config = new AccountSnapshotConfig()
		{
			@Override public boolean includeBank() { return false; }
			@Override public boolean includeDiaryTasks() { return false; }
			@Override public boolean includeCombatAchievements() { return false; }
			@Override public boolean includeBoats() { return false; }
			@Override public boolean includePohPortalNexus() { return false; }
		};
		RefreshChecklistService service = new RefreshChecklistService();
		service.initialize(Collections.emptySet(), Collections.emptySet(),
			new HashSet<>(java.util.Arrays.asList("Portal Nexus", "Armour case")), config);

		assertFalse(hasTask(service.tasks(), "bank"));
		assertTrue(hasTask(service.tasks(), "achievement-diaries"));
		assertFalse(hasTask(service.tasks(), "diary-ardougne"));
		assertFalse(hasTask(service.tasks(), "combat-overview"));
		assertFalse(hasTask(service.tasks(), "boats-selection"));
		assertFalse(hasTask(service.tasks(), "poh-portal-nexus"));
		assertTrue(hasTask(service.tasks(), "poh-armour-case"));
	}

	private static RefreshChecklistService.RefreshTask task(List<RefreshChecklistService.RefreshTask> tasks, String id)
	{
		return tasks.stream().filter(task -> id.equals(task.getId())).findFirst().orElseThrow(AssertionError::new);
	}

	private static boolean hasTask(List<RefreshChecklistService.RefreshTask> tasks, String id)
	{
		return tasks.stream().anyMatch(task -> id.equals(task.getId()));
	}
}
