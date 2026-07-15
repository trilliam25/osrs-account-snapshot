package com.accountsnapshot;

import com.google.inject.Provides;
import java.awt.Color;
import java.awt.Desktop;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.DecorativeObjectSpawned;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.widgets.ComponentID;
import net.runelite.api.widgets.WidgetUtil;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;

@Slf4j
@PluginDescriptor(
	name = "Account Snapshot Export",
	description = "Passively exports account progress and observed game data as JSON",
	tags = {"json", "export", "account", "bank", "quests"}
)
public final class AccountSnapshotPlugin extends Plugin
{
	private static final int ACHIEVEMENT_DIARY_SCROLL_GROUP_ID =
		WidgetUtil.componentToInterface(ComponentID.ACHIEVEMENT_DIARY_SCROLL_TITLE);

	@Inject private Client client;
	@Inject private ClientThread clientThread;
	@Inject private ClientToolbar clientToolbar;
	@Inject private SnapshotService snapshotService;
	@Inject private RefreshChecklistService refreshChecklist;
	@Inject private AccountSnapshotConfig config;

	private AccountSnapshotPanel panel;
	private NavigationButton navigationButton;
	private String accountName;
	private String pendingPohInteraction;
	private boolean pendingOwnPohEntry;
	private boolean ownPohSession;
	private final Set<String> currentPohObjects = new LinkedHashSet<>();
	private int pohCommitTicks = -1;
	private int collectionCaptureTicks = -1;
	private int diaryCaptureTicks = -1;
	private int diaryCaptureAttempts;
	private int pendingDiaryGroupId;
	private int combatTaskCaptureTicks = -1;
	private int combatTaskCaptureAttempts;
	private int boatSelectionCaptureTicks = -1;
	private int boatSelectionCaptureAttempts;
	private int boardedBoatCaptureTicks = -1;
	private int boardedBoatCaptureAttempts;
	private boolean initializeAfterLogin;
	private boolean bankSessionOpen;
	private boolean initialBankCapturePending;
	private boolean bankCaptureScheduled;
	private boolean bankCaptureMarksFullView;
	private int lastBankTab = -1;

	@Override
	protected void startUp()
	{
		panel = new AccountSnapshotPanel(
			() -> requestSnapshot(false),
			() -> requestSnapshot(true),
			this::openSnapshotFolder);

		navigationButton = NavigationButton.builder()
			.tooltip("Account Snapshot")
			.icon(createIcon())
			.priority(7)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navigationButton);
		refreshChecklist.initialize(java.util.Collections.emptySet(), java.util.Collections.emptySet(),
			java.util.Collections.emptySet(), config);
		refreshChecklistUi();
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(navigationButton);
		accountName = null;
		pendingPohInteraction = null;
		pendingOwnPohEntry = false;
		ownPohSession = false;
		currentPohObjects.clear();
		pohCommitTicks = -1;
		collectionCaptureTicks = -1;
		diaryCaptureTicks = -1;
		combatTaskCaptureTicks = -1;
		boatSelectionCaptureTicks = -1;
		boardedBoatCaptureTicks = -1;
		initializeAfterLogin = false;
		bankSessionOpen = false;
		initialBankCapturePending = false;
		bankCaptureScheduled = false;
		bankCaptureMarksFullView = false;
		lastBankTab = -1;
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGGED_IN && accountName == null)
		{
			initializeAfterLogin = true;
		}
		else if (event.getGameState() == GameState.LOGIN_SCREEN)
		{
			accountName = null;
			SwingUtilities.invokeLater(() -> panel.setAccount(null));
		}
		else if (event.getGameState() == GameState.LOADING)
		{
			ownPohSession = pendingOwnPohEntry;
			pendingOwnPohEntry = false;
			currentPohObjects.clear();
			pohCommitTicks = ownPohSession ? 3 : -1;
			pendingPohInteraction = null;
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (collectionCaptureTicks >= 0 && --collectionCaptureTicks < 0)
		{
			captureCollectionNow();
		}
		if (diaryCaptureTicks >= 0 && --diaryCaptureTicks < 0)
		{
			captureDiaryTasksNow();
		}
		if (combatTaskCaptureTicks >= 0 && --combatTaskCaptureTicks < 0)
		{
			captureCombatTasksNow();
		}
		if (boatSelectionCaptureTicks >= 0 && --boatSelectionCaptureTicks < 0)
		{
			captureBoatSelectionNow();
		}
		if (boardedBoatCaptureTicks >= 0 && --boardedBoatCaptureTicks < 0)
		{
			captureBoardedBoatNow();
		}

		if (ownPohSession && pohCommitTicks >= 0 && --pohCommitTicks < 0 && accountName != null)
		{
			try
			{
				snapshotService.capturePohScene(accountName, currentPohObjects);
				refreshChecklist.updated("poh");
				refreshChecklistUi();
			}
			catch (IOException ex)
			{
				reportError("Could not save POH", ex);
			}
		}

		if (bankSessionOpen)
		{
			int currentBankTab = client.getVarbitValue(VarbitID.BANK_CURRENTTAB);
			if (!initialBankCapturePending && currentBankTab == 0 && lastBankTab != 0)
			{
				scheduleBankCapture(true);
			}
			lastBankTab = currentBankTab;
		}

		if (!initializeAfterLogin || client.getLocalPlayer() == null || client.getLocalPlayer().getName() == null)
		{
			return;
		}
		initializeAfterLogin = false;
		accountName = client.getLocalPlayer().getName();
		try
		{
			refreshChecklist.initialize(
				snapshotService.cachedSections(accountName),
				snapshotService.cachedDiaryRegions(accountName),
				snapshotService.cachedPohCapabilities(accountName),
				config);
			SwingUtilities.invokeLater(() ->
			{
				panel.setAccount(SectionStore.sanitize(accountName));
				panel.setStatus("Cached snapshot data loaded", false);
				panel.setChecklist(refreshChecklist.tasks());
			});
		}
		catch (IOException ex)
		{
			reportError("Could not initialize snapshot", ex);
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!AccountSnapshotConfig.GROUP.equals(event.getGroup())) return;
		try
		{
			if (accountName == null)
			{
				refreshChecklist.initialize(java.util.Collections.emptySet(), java.util.Collections.emptySet(),
					java.util.Collections.emptySet(), config);
			}
			else
			{
				refreshChecklist.initialize(
					snapshotService.cachedSections(accountName),
					snapshotService.cachedDiaryRegions(accountName),
					snapshotService.cachedPohCapabilities(accountName),
					config);
			}
			refreshChecklistUi();
		}
		catch (IOException ex)
		{
			reportError("Could not refresh checklist configuration", ex);
		}
	}

	@Subscribe
	public void onWidgetLoaded(WidgetLoaded event)
	{
		if (event.getGroupId() == InterfaceID.BANKMAIN)
		{
			bankSessionOpen = true;
			initialBankCapturePending = true;
			lastBankTab = client.getVarbitValue(VarbitID.BANK_CURRENTTAB);
			if (client.getItemContainer(InventoryID.BANK) != null)
			{
				snapshotService.stageBank(client.getItemContainer(InventoryID.BANK));
				initialBankCapturePending = false;
				scheduleBankCapture(lastBankTab == 0);
			}
		}
		else if (event.getGroupId() == ACHIEVEMENT_DIARY_SCROLL_GROUP_ID)
		{
			scheduleDiaryTaskCapture(event.getGroupId());
		}
		else if (event.getGroupId() == InterfaceID.SIDE_JOURNAL
			&& client.getVarbitValue(VarbitID.SIDE_JOURNAL_TAB) == 1)
		{
			scheduleDiaryLevelCapture();
		}
		else if (event.getGroupId() == InterfaceID.CA_OVERVIEW)
		{
			scheduleCombatCapture(true);
		}
		else if (event.getGroupId() == InterfaceID.CA_TASKS)
		{
			scheduleCombatCapture(false);
		}
		else if (event.getGroupId() == InterfaceID.COLLECTION)
		{
			scheduleCollectionCapture();
		}
		else if (event.getGroupId() == InterfaceID.SAILING_BOAT_SELECTION)
		{
			scheduleBoatSelectionCapture();
		}
		else if (event.getGroupId() == InterfaceID.SAILING_SIDEPANEL)
		{
			scheduleBoardedBoatCapture();
		}
		else if (ownPohSession && pendingPohInteraction != null
			&& (event.getGroupId() == InterfaceID.POH_COSTUMES || event.getGroupId() == InterfaceID.TELENEXUS))
		{
			schedulePohFacilityCapture(pendingPohInteraction);
		}
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		if (event.getVarbitId() == VarbitID.SIDE_JOURNAL_TAB && event.getValue() == 1)
		{
			scheduleDiaryLevelCapture();
		}
		else if ((event.getVarbitId() == VarbitID.CA_TASK_FILTER_TIER
			|| event.getVarbitId() == VarbitID.CA_TASK_FILTER_TYPE
			|| event.getVarbitId() == VarbitID.CA_TASK_FILTER_MONSTER
			|| event.getVarbitId() == VarbitID.CA_TASK_FILTER_COMPLETED)
			&& snapshotService.combatTaskFiltersAreAll())
		{
			scheduleCombatCapture(false);
		}
		else if (event.getVarpId() == VarPlayerID.SAILING_BOARDED_BOAT_NAME)
		{
			scheduleBoardedBoatCapture();
		}
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (event.getContainerId() == InventoryID.BANK)
		{
			snapshotService.stageBank(event.getItemContainer());
			if (bankSessionOpen && initialBankCapturePending)
			{
				initialBankCapturePending = false;
				scheduleBankCapture(client.getVarbitValue(VarbitID.BANK_CURRENTTAB) == 0);
			}
		}
	}

	@Subscribe
	public void onWidgetClosed(WidgetClosed event)
	{
		if (accountName == null)
		{
			return;
		}

		if (event.getGroupId() == InterfaceID.BANKMAIN)
		{
			bankSessionOpen = false;
			initialBankCapturePending = false;
			lastBankTab = -1;
		}
		else if ((event.getGroupId() == InterfaceID.POH_COSTUMES || event.getGroupId() == InterfaceID.TELENEXUS)
			&& pendingPohInteraction != null)
		{
			refreshChecklist.completePohInteraction(pendingPohInteraction);
			pendingPohInteraction = null;
		}
		refreshChecklistUi();
	}

	private void scheduleDiaryLevelCapture()
	{
		clientThread.invokeLater(() ->
		{
			if (accountName == null) return;
			try
			{
				snapshotService.captureDiaryLevels(accountName);
				refreshChecklist.updated("achievement-diaries");
				refreshChecklistUi();
			}
			catch (IOException | RuntimeException ex)
			{
				reportError("Could not save diary levels", ex);
			}
		});
	}

	private void scheduleDiaryTaskCapture(int groupId)
	{
		pendingDiaryGroupId = groupId;
		diaryCaptureAttempts = 10;
		diaryCaptureTicks = 2;
	}

	private void captureDiaryTasksNow()
	{
		if (accountName == null) return;
		try
		{
			String region = snapshotService.captureDiaryTasks(accountName, pendingDiaryGroupId);
			refreshChecklist.updatedDiaryRegion(region);
			refreshChecklistUi();
		}
		catch (IllegalStateException ex)
		{
			if (--diaryCaptureAttempts > 0)
			{
				diaryCaptureTicks = 1;
				return;
			}
			reportError("Could not save diary tasks", ex);
		}
		catch (IOException ex)
		{
			reportError("Could not save diary tasks", ex);
		}
	}

	private void scheduleCombatCapture(boolean overview)
	{
		if (!overview)
		{
			if (!snapshotService.combatTaskFiltersAreAll())
			{
				SwingUtilities.invokeLater(() -> panel.setStatus(
					"Set Tier, Type, Monster, and Completed to All", true));
				return;
			}
			combatTaskCaptureAttempts = 10;
			combatTaskCaptureTicks = 2;
			return;
		}
		clientThread.invokeLater(() ->
		{
			if (accountName == null) return;
			try
			{
				snapshotService.captureCombatOverview(accountName);
				refreshChecklist.updated("combat-overview");
				refreshChecklistUi();
			}
			catch (IOException | RuntimeException ex)
			{
				reportError("Could not save Combat Achievements " + (overview ? "overview" : "tasks"), ex);
			}
		});
	}

	private void captureCombatTasksNow()
	{
		if (accountName == null) return;
		try
		{
			snapshotService.captureCombatTasks(accountName);
			refreshChecklist.updated("combat-tasks");
			refreshChecklistUi();
		}
		catch (IllegalStateException ex)
		{
			if (--combatTaskCaptureAttempts > 0)
			{
				combatTaskCaptureTicks = 1;
				return;
			}
			reportError("Could not save Combat Achievements tasks", ex);
		}
		catch (IOException ex)
		{
			reportError("Could not save Combat Achievements tasks", ex);
		}
	}

	private void scheduleBoatSelectionCapture()
	{
		boatSelectionCaptureAttempts = 10;
		boatSelectionCaptureTicks = 2;
	}

	private void captureBoatSelectionNow()
	{
		if (accountName == null) return;
		try
		{
			snapshotService.captureBoatSelection(accountName);
			refreshChecklist.updated("boats-selection");
			refreshChecklistUi();
		}
		catch (IllegalStateException ex)
		{
			if (--boatSelectionCaptureAttempts > 0)
			{
				boatSelectionCaptureTicks = 1;
				return;
			}
			reportError("Could not save sailing boats", ex);
		}
		catch (IOException ex)
		{
			reportError("Could not save sailing boats", ex);
		}
	}

	private void scheduleBoardedBoatCapture()
	{
		boardedBoatCaptureAttempts = 10;
		boardedBoatCaptureTicks = 2;
	}

	private void captureBoardedBoatNow()
	{
		if (accountName == null) return;
		try
		{
			snapshotService.captureBoardedBoat(accountName);
			refreshChecklist.updated("boats-boarded");
			refreshChecklistUi();
		}
		catch (IllegalStateException ex)
		{
			if (--boardedBoatCaptureAttempts > 0)
			{
				boardedBoatCaptureTicks = 1;
				return;
			}
			reportError("Could not save boarded boat facilities", ex);
		}
		catch (IOException ex)
		{
			reportError("Could not save boarded boat facilities", ex);
		}
	}

	private void scheduleCollectionCapture()
	{
		collectionCaptureTicks = 2;
	}

	private void captureCollectionNow()
	{
		if (accountName == null || client.getWidget(InterfaceID.Collection.FRAME) == null
			|| client.getWidget(InterfaceID.Collection.FRAME).isHidden()) return;
		try
		{
			snapshotService.captureCollectionLogPage(accountName);
			refreshChecklist.updated("collection-log");
			refreshChecklistUi();
		}
		catch (IOException | RuntimeException ex)
		{
			reportError("Could not save collection log page", ex);
		}
	}

	private void schedulePohFacilityCapture(String facility)
	{
		clientThread.invokeLater(() ->
		{
			if (accountName == null || !ownPohSession) return;
			try
			{
				snapshotService.capturePohFacility(accountName, facility);
				refreshChecklist.completePohInteraction(facility);
				refreshChecklistUi();
			}
			catch (IOException | RuntimeException ex)
			{
				reportError("Could not save " + facility, ex);
			}
		});
	}

	private void scheduleBankCapture(boolean marksFullView)
	{
		bankCaptureMarksFullView |= marksFullView;
		if (bankCaptureScheduled) return;
		bankCaptureScheduled = true;
		clientThread.invokeLater(() ->
		{
			boolean capturedFullView = bankCaptureMarksFullView;
			bankCaptureMarksFullView = false;
			bankCaptureScheduled = false;
			if (accountName == null) return;
			try
			{
				snapshotService.commitBankCapture(accountName);
				if (capturedFullView) refreshChecklist.updated("bank");
				refreshChecklistUi();
				SwingUtilities.invokeLater(() -> panel.setStatus(
					capturedFullView ? "Full bank and player state saved" : "Bank and player state saved",
					false));
			}
			catch (IOException | AssertionError ex)
			{
				reportError("Could not save bank capture", ex);
			}
		});
	}

	@Subscribe
	public void onGameObjectSpawned(GameObjectSpawned event)
	{
		discoverPohObject(client.getObjectDefinition(event.getGameObject().getId()).getName());
	}

	@Subscribe
	public void onDecorativeObjectSpawned(DecorativeObjectSpawned event)
	{
		discoverPohObject(client.getObjectDefinition(event.getDecorativeObject().getId()).getName());
	}

	private void discoverPohObject(String name)
	{
		if (!ownPohSession || SnapshotService.pohCapability(name) == null) return;
		if (refreshChecklist.discoverPohObject(name))
		{
			currentPohObjects.add(name);
			pohCommitTicks = 2;
			refreshChecklistUi();
		}
	}

	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		String target = net.runelite.client.util.Text.removeTags(event.getMenuTarget() == null ? "" : event.getMenuTarget());
		String option = net.runelite.client.util.Text.removeTags(event.getMenuOption() == null ? "" : event.getMenuOption());
		String action = (option + " " + target).toLowerCase(Locale.ENGLISH);
		if (action.contains("friend's house") || action.contains("friends house"))
		{
			pendingOwnPohEntry = false;
		}
		else if (action.contains("teleport to house") || action.contains("enter your house")
			|| action.contains("build mode"))
		{
			pendingOwnPohEntry = true;
		}
		if (action.contains("achievement diaries")) scheduleDiaryLevelCapture();
		for (String region : RefreshChecklistService.DIARY_REGIONS)
		{
			if (action.contains(region.toLowerCase(Locale.ENGLISH)))
			{
				scheduleDiaryTaskCapture(ACHIEVEMENT_DIARY_SCROLL_GROUP_ID);
				break;
			}
		}
		if (!"close".equalsIgnoreCase(option) && client.getWidget(InterfaceID.Collection.FRAME) != null
			&& !client.getWidget(InterfaceID.Collection.FRAME).isHidden())
		{
			scheduleCollectionCapture();
		}
		if (!"close".equalsIgnoreCase(option) && client.getWidget(InterfaceID.SailingBoatSelection.FRAME) != null
			&& !client.getWidget(InterfaceID.SailingBoatSelection.FRAME).isHidden())
		{
			scheduleBoatSelectionCapture();
		}
		if (target != null)
		{
			String normalized = target.toLowerCase(Locale.ENGLISH);
			pendingPohInteraction = pohFacility(normalized);
		}
	}

	private static String pohFacility(String normalized)
	{
		if (normalized.contains("armour case")) return "Armour case";
		if (normalized.contains("magic wardrobe")) return "Magic wardrobe";
		if (normalized.contains("cape rack")) return "Cape rack";
		if (normalized.contains("treasure chest")) return "Treasure Chest";
		if (normalized.contains("toy box")) return "Toy box";
		if (normalized.contains("fancy dress box")) return "Fancy dress box";
		if (normalized.contains("portal nexus")) return "Portal Nexus";
		return null;
	}

	private void requestSnapshot(boolean copy)
	{
		clientThread.invoke(() ->
		{
			if (accountName == null)
			{
				SwingUtilities.invokeLater(() -> panel.setStatus("Restart RuneLite to initialize the account snapshot", true));
				return;
			}
			try
			{
				snapshotService.updateSnapshot(accountName, copy);
				SwingUtilities.invokeLater(() -> panel.setStatus(copy ? "Snapshot written and copied" : "Snapshot written", false));
			}
			catch (Exception | AssertionError ex)
			{
				reportError("Could not create snapshot", ex);
			}
		});
	}

	private void openSnapshotFolder()
	{
		if (accountName == null)
		{
			panel.setStatus("Restart RuneLite to initialize the snapshot folder", true);
			return;
		}
		try
		{
			Desktop.getDesktop().open(snapshotService.snapshotDirectory(accountName).toFile());
		}
		catch (Exception ex)
		{
			reportError("Could not open snapshot folder", ex);
		}
	}

	private void refreshChecklistUi()
	{
		SwingUtilities.invokeLater(() -> panel.setChecklist(refreshChecklist.tasks()));
	}

	private void reportError(String message, Throwable ex)
	{
		log.warn(message, ex);
		SwingUtilities.invokeLater(() -> panel.setStatus(message + ": " + ex.getMessage(), true));
	}

	@Provides
	AccountSnapshotConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(AccountSnapshotConfig.class);
	}

	private static BufferedImage createIcon()
	{
		BufferedImage image = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		graphics.setColor(new Color(84, 170, 255));
		graphics.fillRoundRect(4, 3, 24, 27, 5, 5);
		graphics.setColor(new Color(24, 31, 38));
		graphics.fillRoundRect(8, 8, 16, 3, 2, 2);
		graphics.fillRoundRect(8, 15, 16, 3, 2, 2);
		graphics.fillRoundRect(8, 22, 11, 3, 2, 2);
		graphics.dispose();
		return image;
	}
}
