package com.psq.plugin;

import com.google.inject.Provides;
import javax.inject.Inject;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.game.WorldService;
import net.runelite.client.plugins.worldhopper.ping.Ping;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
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
	name = "Plugin Gienka"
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

	@Getter
	private int deaths;

	public void resetDeaths()
	{
		deaths = 0;
		saveDeathCount();
	}

	private static BufferedImage createIcon()
	{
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
		log.debug("Plugin Gienka stopped!");
	}

	public int getPing()
	{
		return ping;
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
			log.debug("Death count: {}", deaths);
		}
	}

	@Provides
	PSQConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(PSQConfig.class);
	}
}
