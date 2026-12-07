package com.psq.plugin;

import com.google.inject.Provides;
import javax.inject.Inject;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.events.AnimationChanged;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.game.WorldService;
import net.runelite.client.plugins.worldhopper.ping.Ping;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;

@Slf4j
@PluginDescriptor(
	name = "Plugin Gienka",
	description = "Personal OSRS companion: stats, lookups and utilities",
	tags = {"stats", "tools", "utility"},
	internalName = "plugin-gienka",
	configName = "plugin-gienka"
)
public class PSQPlugin extends Plugin
{
	private static final String CONFIG_GROUP = "psq-osrs-plugin";
	private static final String DEATH_COUNT_KEY = "deathCount";

	@Inject
	private Client client;

	@Inject
	private PSQConfig config;

	@Inject
	private PSQOverlay overlay;

	@Inject
	private PSQFlashOverlay flashOverlay;

	@Inject
	private PSQPathOverlay pathOverlay;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private ConfigManager configManager;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private PSQPanel panel;

	@Inject
	private WorldService worldService;

	private NavigationButton navigationButton;
	private final ScheduledExecutorService pingExecutor =
		Executors.newSingleThreadScheduledExecutor(r ->
		{
			Thread t = new Thread(r, "psq-ping");
			t.setDaemon(true);
			return t;
		});
	private volatile int ping = -1;
	private volatile long lastDeathMessageNanos;
	private static final long DEATH_MESSAGE_DURATION_NANOS = TimeUnit.SECONDS.toNanos(5);
	private static final int MAX_WALKED_TILES = 800;
	private final Set<Long> walkedTiles = new LinkedHashSet<>();
	private volatile int verzikP3Count;
	private volatile boolean maidenBloodActive;

	@Getter
	private volatile int deaths;

	public void resetDeaths()
	{
		deaths = 0;
		saveDeathCount();
	}

	private static BufferedImage createIcon()
	{
		try
		{
			java.awt.image.BufferedImage raw = javax.imageio.ImageIO.read(
				PSQPlugin.class.getResourceAsStream("/gienka-logo.png"));
			if (raw != null)
			{
				return net.runelite.client.util.ImageUtil.resizeImage(raw, 16, 16);
			}
		}
		catch (java.io.IOException ignored)
		{
		}
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		graphics.setColor(Color.YELLOW);
		graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
		graphics.drawString("P", 1, 13);
		graphics.dispose();
		return image;
	}

	@Override
	protected void startUp() throws Exception
	{
		overlayManager.add(overlay);
		overlayManager.add(flashOverlay);
		overlayManager.add(pathOverlay);
		loadDeathCount();
		pingExecutor.scheduleAtFixedRate(this::updatePing, 0, 5, TimeUnit.SECONDS);
		navigationButton = NavigationButton.builder()
			.tooltip("Plugin Gienka")
			.icon(createIcon())
			.priority(5)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navigationButton);
		log.debug("Plugin Gienka started!");
	}

	private void loadDeathCount()
	{
		String value = configManager.getConfiguration(CONFIG_GROUP, DEATH_COUNT_KEY);
		if (value != null)
		{
			try
			{
				deaths = Integer.parseInt(value);
			}
			catch (NumberFormatException ignored)
			{
			}
		}
	}

	private void saveDeathCount()
	{
		configManager.setConfiguration(CONFIG_GROUP, DEATH_COUNT_KEY, Integer.toString(deaths));
	}

	@Override
	protected void shutDown() throws Exception
	{
		pingExecutor.shutdownNow();
		clientToolbar.removeNavigation(navigationButton);
		overlayManager.remove(overlay);
		overlayManager.remove(flashOverlay);
		overlayManager.remove(pathOverlay);
		walkedTiles.clear();
		verzikP3Count = 0;
		maidenBloodActive = false;
		panel.onPluginShutdown();
		log.debug("Plugin Gienka stopped!");
	}

	public int getPing()
	{
		return ping;
	}

	public boolean isDeathMessageVisible()
	{
		return System.nanoTime() - lastDeathMessageNanos < DEATH_MESSAGE_DURATION_NANOS;
	}

	public boolean isMaidenBloodActive()
	{
		return maidenBloodActive;
	}

	private void updatePing()
	{
		try
		{
			int worldId = client.getWorld();
			net.runelite.http.api.worlds.World world = null;
			for (net.runelite.http.api.worlds.World w : worldService.getWorlds().getWorlds())
			{
				if (w.getId() == worldId)
				{
					world = w;
					break;
				}
			}
			ping = world == null ? -1 : Ping.ping(world, true);
		}
		catch (Exception e)
		{
			ping = -1;
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged gameStateChanged)
	{
		if (gameStateChanged.getGameState() == GameState.LOGGED_IN)
		{
			loadDeathCount();
			client.addChatMessage(ChatMessageType.MESBOX, "", config.greeting(), null);
			resyncBossState();
		}
	}

	@Subscribe
	public void onChatMessage(ChatMessage chatMessage)
	{
		if (chatMessage.getType() == ChatMessageType.GAMEMESSAGE
			&& chatMessage.getMessage().contains("you are dead"))
		{
			deaths++;
			saveDeathCount();
			lastDeathMessageNanos = System.nanoTime();
			log.debug("Death count: {}", deaths);
		}
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		if (!config.verzikPathMarkers() || client.getGameState() != GameState.LOGGED_IN
			|| verzikP3Count <= 0)
		{
			walkedTiles.clear();
			return;
		}

		for (Player player : client.getTopLevelWorldView().players())
		{
			LocalPoint location = player.getLocalLocation();
			if (location == null)
			{
				continue;
			}
			long key = ((long) player.getWorldView().getPlane() << 32)
				| ((long) location.getSceneX() << 16)
				| location.getSceneY();
			if (walkedTiles.size() >= MAX_WALKED_TILES)
			{
				Iterator<Long> oldest = walkedTiles.iterator();
				oldest.next();
				oldest.remove();
			}
			walkedTiles.add(key);
		}
	}

	@Subscribe
	public void onNpcSpawned(NpcSpawned npcSpawned)
	{
		NPC npc = npcSpawned.getNpc();
		if (isVerzikP3(npc.getId()))
		{
			verzikP3Count++;
		}
		if (isMaiden(npc.getId()))
		{
			maidenBloodActive = npc.getAnimation() == AnimationID.MAIDEN_ATTACK_BLOOD;
		}
	}

	private void resyncBossState()
	{
		verzikP3Count = 0;
		maidenBloodActive = false;
		for (NPC npc : client.getTopLevelWorldView().npcs())
		{
			if (isVerzikP3(npc.getId()))
			{
				verzikP3Count++;
			}
			if (isMaiden(npc.getId())
				&& npc.getAnimation() == AnimationID.MAIDEN_ATTACK_BLOOD)
			{
				maidenBloodActive = true;
			}
		}
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned npcDespawned)
	{
		NPC npc = npcDespawned.getNpc();
		if (isVerzikP3(npc.getId()))
		{
			verzikP3Count = Math.max(0, verzikP3Count - 1);
		}
		if (isMaiden(npc.getId()))
		{
			maidenBloodActive = false;
		}
	}

	@Subscribe
	public void onAnimationChanged(AnimationChanged animationChanged)
	{
		if (!(animationChanged.getActor() instanceof NPC))
		{
			return;
		}
		NPC npc = (NPC) animationChanged.getActor();
		if (isMaiden(npc.getId()))
		{
			maidenBloodActive = npc.getAnimation() == AnimationID.MAIDEN_ATTACK_BLOOD;
		}
	}

	private static boolean isVerzikP3(int npcId)
	{
		switch (npcId)
		{
			case NpcID.VERZIK_PHASE3:
			case NpcID.VERZIK_PHASE3_STORY:
			case NpcID.VERZIK_PHASE3_HARD:
				return true;
			default:
				return false;
		}
	}

	static boolean isMaiden(int npcId)
	{
		switch (npcId)
		{
			case NpcID.TOB_MAIDEN_100:
			case NpcID.TOB_MAIDEN_70:
			case NpcID.TOB_MAIDEN_50:
			case NpcID.TOB_MAIDEN_30:
			case NpcID.TOB_MAIDEN_100_STORY:
			case NpcID.TOB_MAIDEN_70_STORY:
			case NpcID.TOB_MAIDEN_50_STORY:
			case NpcID.TOB_MAIDEN_30_STORY:
			case NpcID.TOB_MAIDEN_100_HARD:
			case NpcID.TOB_MAIDEN_70_HARD:
			case NpcID.TOB_MAIDEN_50_HARD:
			case NpcID.TOB_MAIDEN_30_HARD:
				return true;
			default:
				return false;
		}
	}

	public Set<Long> getWalkedTiles()
	{
		return walkedTiles;
	}

	@Provides
	PSQConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(PSQConfig.class);
	}
}
