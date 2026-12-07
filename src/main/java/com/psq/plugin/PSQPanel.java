package com.psq.plugin;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.inject.Inject;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.SpriteID;
import net.runelite.client.audio.AudioPlayer;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.hiscore.HiscoreClient;
import net.runelite.client.hiscore.HiscoreEndpoint;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.hiscore.Skill;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.FlatTextField;
import net.runelite.client.ui.components.IconTextField;
import net.runelite.client.util.LinkBrowser;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

@lombok.extern.slf4j.Slf4j
public class PSQPanel extends PluginPanel
{
	private static final String CONFIG_GROUP = "psq-osrs-plugin";
	private static final String NICKS_KEY = "rankingNicks";
	private static final Color ACCENT_YELLOW = new Color(255, 235, 80);
	private static final int MAX_USERNAME_LENGTH = 12;
	private static final List<HiscoreSkill> RAID_SKILLS = Arrays.asList(
		HiscoreSkill.CHAMBERS_OF_XERIC,
		HiscoreSkill.CHAMBERS_OF_XERIC_CHALLENGE_MODE,
		HiscoreSkill.THEATRE_OF_BLOOD,
		HiscoreSkill.THEATRE_OF_BLOOD_HARD_MODE,
		HiscoreSkill.THE_FRACTURED_ARCHIVE,
		HiscoreSkill.TOMBS_OF_AMASCUT,
		HiscoreSkill.TOMBS_OF_AMASCUT_EXPERT,
		HiscoreSkill.THE_GAUNTLET,
		HiscoreSkill.THE_CORRUPTED_GAUNTLET);

	private final PSQPlugin plugin;
	private final ConfigManager configManager;
	private final HiscoreClient hiscoreClient;
	private final ItemManager itemManager;
	private final OkHttpClient httpClient;
	private final Gson gson;
	private final Client client;
	private final SpriteManager spriteManager;

	@Inject
	private AudioPlayer audioPlayer;

	private final IconTextField searchBar = new IconTextField();
	private final JLabel deathsValueLabel = new JLabel("0", SwingConstants.RIGHT);
	private final JPanel rankingPanel = new JPanel();
	private final Map<String, Integer> levels = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	private String calcExpression = "";
	private JTextField calcDisplay;
	private final JPanel itemResultsPanel = new JPanel();
	private IconTextField itemSearchBar;
	private volatile List<ItemEntry> priceItems = List.of();
	private volatile boolean priceItemsLoading;
	private volatile long priceItemsLoadedAt;
	private IconTextField wikiSearchBar;
	private final JPanel wikiResultsPanel = new JPanel();
	private Timer swingTimer;
	private Timer wikiDebounceTimer;
	private Timer itemDebounceTimer;
	private Timer priceItemsTimer;
	private final JLabel clockLabel = new JLabel("", SwingConstants.CENTER);
	private final JLabel pingLabel = new JLabel("", SwingConstants.CENTER);
	private final Map<HiscoreSkill, JLabel> raidCountLabels = new LinkedHashMap<>();
	private final Map<HiscoreSkill, Skill> raidSkills = new HashMap<>();
	private static final long KC_CACHE_TTL_MS = 10 * 60 * 1000;

	private static final class KcCacheEntry
	{
		final Map<HiscoreSkill, Skill> skills;
		final long fetchedAt;

		KcCacheEntry(Map<HiscoreSkill, Skill> skills, long fetchedAt)
		{
			this.skills = skills;
			this.fetchedAt = fetchedAt;
		}
	}

	private final Map<String, KcCacheEntry> raidKcCache = new HashMap<>();
	private final Set<String> savedNicks = new LinkedHashSet<>();
	private String hoveredNick;
	private String kcPlayer;
	private long kcLastFetch;
	private static final java.time.format.DateTimeFormatter CLOCK_FORMAT =
		java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss");

	@Inject
	PSQPanel(PSQPlugin plugin, ConfigManager configManager, HiscoreClient hiscoreClient,
		ItemManager itemManager, OkHttpClient httpClient, Gson gson, Client client,
		SpriteManager spriteManager)
	{
		this.plugin = plugin;
		this.configManager = configManager;
		this.hiscoreClient = hiscoreClient;
		this.itemManager = itemManager;
		this.httpClient = httpClient;
		this.gson = gson;
		this.client = client;
		this.spriteManager = spriteManager;

		setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
		setBackground(ColorScheme.DARK_GRAY_COLOR);
		setLayout(new GridBagLayout());

		GridBagConstraints c = new GridBagConstraints();
		c.fill = GridBagConstraints.HORIZONTAL;
		c.gridx = 0;
		c.gridy = 0;
		c.weightx = 1;
		c.weighty = 0;
		c.insets = new Insets(0, 0, 10, 0);

		// Logo image
		try
		{
			java.awt.image.BufferedImage raw = javax.imageio.ImageIO.read(
				PSQPanel.class.getResourceAsStream("/gienka-logo.png"));
			int logoSize = PluginPanel.PANEL_WIDTH - 20;
			java.awt.image.BufferedImage logo = net.runelite.client.util.ImageUtil.resizeImage(raw, logoSize, logoSize);
			JLabel logoLabel = new JLabel(new javax.swing.ImageIcon(logo));
			logoLabel.setAlignmentX(JPanel.CENTER_ALIGNMENT);
			logoLabel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			logoLabel.addMouseListener(new MouseAdapter()
			{
				@Override
				public void mouseClicked(MouseEvent e)
				{
					playJingle();
				}
			});
			add(logoLabel, c);
		}
		catch (java.io.IOException e)
		{
			log.warn("Failed to load logo", e);
		}
		c.gridy++;

		clockLabel.setFont(FontManager.getRunescapeSmallFont());
		clockLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		add(clockLabel, c);
		c.gridy++;

		pingLabel.setFont(FontManager.getRunescapeSmallFont());
		pingLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		add(pingLabel, c);
		c.gridy++;

		// Search / add player bar
		searchBar.setIcon(IconTextField.Icon.SEARCH);
		searchBar.setPreferredSize(new Dimension(PluginPanel.PANEL_WIDTH - 20, 30));
		searchBar.setMinimumSize(new Dimension(0, 30));
		searchBar.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		searchBar.setHoverBackgroundColor(ColorScheme.DARK_GRAY_HOVER_COLOR);
		JTextField searchInput = innerTextField(searchBar);
		if (searchInput != null)
		{
			searchInput.setForeground(ACCENT_YELLOW);
			searchInput.setCaretColor(ACCENT_YELLOW);
		}
		searchBar.addActionListener(e -> addPlayer());
		searchBar.addClearListener(() -> searchBar.setIcon(IconTextField.Icon.SEARCH));
		searchBar.setBorder(new EmptyBorder(4, 0, 6, 0));

		// Death counter card
		JPanel deathsCard = cardPanel();
		deathsCard.setLayout(new BorderLayout());

		JPanel deathsTop = new JPanel(new BorderLayout());
		deathsTop.setOpaque(false);
		deathsTop.add(headerLabel("Deaths"), BorderLayout.WEST);
		deathsValueLabel.setFont(FontManager.getRunescapeBoldFont());
		deathsValueLabel.setForeground(ACCENT_YELLOW);
		deathsTop.add(deathsValueLabel, BorderLayout.EAST);
		deathsCard.add(deathsTop, BorderLayout.NORTH);

		JPanel deathsBottom = new JPanel(new BorderLayout());
		deathsBottom.setOpaque(false);
		JButton counterToggle = makeToggle("Show on screen",
			!"false".equals(configManager.getConfiguration(CONFIG_GROUP, "showDeathCounter")),
			v -> configManager.setConfiguration(CONFIG_GROUP, "showDeathCounter", String.valueOf(v)));
		deathsBottom.add(counterToggle, BorderLayout.WEST);
		JButton resetButton = smallButton("Reset");
		resetButton.addActionListener(e ->
		{
			plugin.resetDeaths();
			updateDeathsLabel();
		});
		deathsBottom.add(resetButton, BorderLayout.EAST);
		deathsCard.add(deathsBottom, BorderLayout.CENTER);

		add(deathsCard, c);
		c.gridy++;

		// Raid KC card
		JPanel raidCard = cardPanel();
		raidCard.setLayout(new BorderLayout());
		raidCard.add(headerLabel("Raid KC"), BorderLayout.NORTH);

		JPanel raidList = new JPanel();
		raidList.setLayout(new BoxLayout(raidList, BoxLayout.Y_AXIS));
		raidList.setOpaque(false);
		raidList.setBorder(new EmptyBorder(4, 0, 0, 0));
		for (HiscoreSkill skill : RAID_SKILLS)
		{
			raidList.add(createRaidRow(skill));
		}
		raidCard.add(raidList, BorderLayout.CENTER);

		add(raidCard, c);
		c.gridy++;

		// ToB Helper card
		JPanel tobCard = cardPanel();
		tobCard.setLayout(new BorderLayout());
		tobCard.add(headerLabel("ToB Helper"), BorderLayout.NORTH);

		JPanel tobBody = new JPanel();
		tobBody.setLayout(new BoxLayout(tobBody, BoxLayout.Y_AXIS));
		tobBody.setOpaque(false);
		tobBody.setBorder(new EmptyBorder(4, 0, 0, 0));

		JButton maidenToggle = makeToggle("Flash screen on Maiden blood attack",
			"true".equals(configManager.getConfiguration(CONFIG_GROUP, "maidenBloodFlash")),
			v -> configManager.setConfiguration(CONFIG_GROUP, "maidenBloodFlash", String.valueOf(v)));
		maidenToggle.setAlignmentX(JPanel.LEFT_ALIGNMENT);
		tobBody.add(maidenToggle);

		JButton pathToggle = makeToggle("Mark tiles players walk on (Verzik P3)",
			"true".equals(configManager.getConfiguration(CONFIG_GROUP, "verzikPathMarkers")),
			v -> configManager.setConfiguration(CONFIG_GROUP, "verzikPathMarkers", String.valueOf(v)));
		pathToggle.setAlignmentX(JPanel.LEFT_ALIGNMENT);
		tobBody.add(pathToggle);

		JLabel tobHint = new JLabel("Theatre of Blood - Maiden & Verzik");
		tobHint.setFont(FontManager.getRunescapeSmallFont());
		tobHint.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		tobHint.setAlignmentX(JPanel.LEFT_ALIGNMENT);
		tobBody.add(tobHint);

		tobCard.add(tobBody, BorderLayout.CENTER);
		add(tobCard, c);
		c.gridy++;

		// Level ranking card
		JPanel rankingCard = cardPanel();
		rankingCard.setLayout(new BorderLayout());

		JPanel rankingHeader = new JPanel(new BorderLayout());
		rankingHeader.setOpaque(false);
		rankingHeader.add(headerLabel("Level Ranking"), BorderLayout.WEST);
		JButton refreshButton = smallButton("Refresh");
		refreshButton.addActionListener(e -> refreshRanking());
		rankingHeader.add(refreshButton, BorderLayout.EAST);
		rankingCard.add(rankingHeader, BorderLayout.NORTH);

		rankingPanel.setLayout(new BoxLayout(rankingPanel, BoxLayout.Y_AXIS));
		rankingPanel.setOpaque(false);

		JPanel rankingBody = new JPanel(new BorderLayout());
		rankingBody.setOpaque(false);
		rankingBody.add(searchBar, BorderLayout.NORTH);
		rankingBody.add(rankingPanel, BorderLayout.CENTER);
		rankingCard.add(rankingBody, BorderLayout.CENTER);

		add(rankingCard, c);
		c.gridy++;

		// OSRS Wiki search card
		JPanel wikiCard = cardPanel();
		wikiCard.setLayout(new BorderLayout());

		JPanel wikiHeader = new JPanel(new BorderLayout());
		wikiHeader.setOpaque(false);
		wikiHeader.add(headerLabel("OSRS Wiki"), BorderLayout.WEST);
		wikiCard.add(wikiHeader, BorderLayout.NORTH);

		wikiSearchBar = new IconTextField();
		wikiSearchBar.setIcon(IconTextField.Icon.SEARCH);
		wikiSearchBar.setPreferredSize(new Dimension(0, 26));
		wikiSearchBar.setMinimumSize(new Dimension(0, 26));
		wikiSearchBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
		wikiSearchBar.setBackground(ColorScheme.DARK_GRAY_COLOR);
		wikiSearchBar.setHoverBackgroundColor(ColorScheme.DARK_GRAY_HOVER_COLOR);
		JTextField wikiInput = innerTextField(wikiSearchBar);
		wikiDebounceTimer = new Timer(300, e -> fetchWikiResults());
		final Timer wikiDebounce = wikiDebounceTimer;
		if (wikiInput != null)
		{
			wikiInput.setForeground(ACCENT_YELLOW);
			wikiInput.setCaretColor(ACCENT_YELLOW);
			wikiInput.getDocument().addDocumentListener(new javax.swing.event.DocumentListener()
			{
				@Override
				public void insertUpdate(javax.swing.event.DocumentEvent e)
				{
					wikiDebounce.restart();
				}

				@Override
				public void removeUpdate(javax.swing.event.DocumentEvent e)
				{
					wikiDebounce.restart();
				}

				@Override
				public void changedUpdate(javax.swing.event.DocumentEvent e)
				{
					wikiDebounce.restart();
				}
			});
		}
		wikiSearchBar.addActionListener(e -> openWikiSearch(wikiSearchBar.getText()));

		JPanel wikiBody = new JPanel(new BorderLayout());
		wikiBody.setOpaque(false);
		wikiBody.add(wikiSearchBar, BorderLayout.NORTH);

		wikiResultsPanel.setLayout(new BoxLayout(wikiResultsPanel, BoxLayout.Y_AXIS));
		wikiResultsPanel.setOpaque(false);
		wikiBody.add(wikiResultsPanel, BorderLayout.CENTER);

		wikiCard.add(wikiBody, BorderLayout.CENTER);

		add(wikiCard, c);
		c.gridy++;

		// Calculator card
		JPanel calcCard = cardPanel();
		calcCard.setLayout(new BorderLayout());

		JPanel calcHeader = new JPanel(new BorderLayout());
		calcHeader.setOpaque(false);
		calcHeader.add(headerLabel("Calculator"), BorderLayout.WEST);
		calcCard.add(calcHeader, BorderLayout.NORTH);

		JPanel calcBody = new JPanel(new BorderLayout());
		calcBody.setOpaque(false);

		calcDisplay = new JTextField();
		calcDisplay.setEditable(false);
		calcDisplay.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		calcDisplay.setForeground(Color.WHITE);
		calcDisplay.setFont(FontManager.getRunescapeBoldFont().deriveFont(15f));
		calcDisplay.setHorizontalAlignment(SwingConstants.RIGHT);
		calcDisplay.setBorder(new EmptyBorder(5, 8, 5, 8));
		calcBody.add(calcDisplay, BorderLayout.NORTH);

		String[][] keys = {
			{ "C", "(", ")", "÷" },
			{ "7", "8", "9", "×" },
			{ "4", "5", "6", "−" },
			{ "1", "2", "3", "+" },
			{ "0", ".", "%", "=" }
		};
		JPanel keyGrid = new JPanel(new GridLayout(5, 4, 4, 4));
		keyGrid.setOpaque(false);
		keyGrid.setBorder(new EmptyBorder(6, 0, 0, 0));
		for (String[] row : keys)
		{
			for (String key : row)
			{
				JButton button = calcButton(key);
				button.addActionListener(e -> onCalcKey(key));
				keyGrid.add(button);
			}
		}
		calcBody.add(keyGrid, BorderLayout.CENTER);

		calcCard.add(calcBody, BorderLayout.CENTER);
		add(calcCard, c);
		c.gridy++;
		updateCalcDisplay();

		// Item search card
		JPanel itemCard = cardPanel();
		itemCard.setLayout(new BorderLayout());

		JPanel itemHeader = new JPanel(new BorderLayout());
		itemHeader.setOpaque(false);
		itemHeader.add(headerLabel("Item Search"), BorderLayout.WEST);
		itemCard.add(itemHeader, BorderLayout.NORTH);

		itemSearchBar = new IconTextField();
		itemSearchBar.setIcon(IconTextField.Icon.SEARCH);
		itemSearchBar.setPreferredSize(new Dimension(0, 26));
		itemSearchBar.setMinimumSize(new Dimension(0, 26));
		itemSearchBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
		itemSearchBar.setBackground(ColorScheme.DARK_GRAY_COLOR);
		itemSearchBar.setHoverBackgroundColor(ColorScheme.DARK_GRAY_HOVER_COLOR);
		JTextField itemInput = innerTextField(itemSearchBar);
		itemDebounceTimer = new Timer(300, e -> updateItemResults());
		final Timer itemDebounce = itemDebounceTimer;
		if (itemInput != null)
		{
			itemInput.setForeground(ACCENT_YELLOW);
			itemInput.setCaretColor(ACCENT_YELLOW);
			itemInput.getDocument().addDocumentListener(new javax.swing.event.DocumentListener()
			{
				@Override
				public void insertUpdate(javax.swing.event.DocumentEvent e)
				{
					itemDebounce.restart();
				}

				@Override
				public void removeUpdate(javax.swing.event.DocumentEvent e)
				{
					itemDebounce.restart();
				}

				@Override
				public void changedUpdate(javax.swing.event.DocumentEvent e)
				{
					itemDebounce.restart();
				}
			});
		}

		JPanel itemBody = new JPanel(new BorderLayout());
		itemBody.setOpaque(false);
		itemBody.add(itemSearchBar, BorderLayout.NORTH);

		itemResultsPanel.setLayout(new BoxLayout(itemResultsPanel, BoxLayout.Y_AXIS));
		itemResultsPanel.setOpaque(false);
		itemBody.add(itemResultsPanel, BorderLayout.CENTER);

		itemCard.add(itemBody, BorderLayout.CENTER);
		add(itemCard, c);
		c.gridy++;

		JLabel footer = new JLabel("By Gienek z Pobitna", SwingConstants.CENTER);
		footer.setFont(FontManager.getRunescapeSmallFont());
		footer.setForeground(ACCENT_YELLOW);
		footer.setBorder(new EmptyBorder(6, 0, 2, 0));
		add(footer, c);
		c.gridy++;

		JButton pobitnoButton = new JButton("What is Pobitno?");
		pobitnoButton.setFont(FontManager.getRunescapeSmallFont());
		pobitnoButton.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		pobitnoButton.setBackground(ColorScheme.DARK_GRAY_COLOR);
		pobitnoButton.setOpaque(true);
		pobitnoButton.setContentAreaFilled(true);
		pobitnoButton.setBorderPainted(false);
		pobitnoButton.setMargin(new Insets(2, 8, 2, 8));
		pobitnoButton.setFocusPainted(false);
		pobitnoButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		pobitnoButton.addActionListener(e ->
			LinkBrowser.browse("https://pl.wikipedia.org/wiki/Pobitno"));
		pobitnoButton.setAlignmentX(JPanel.CENTER_ALIGNMENT);
		c.fill = GridBagConstraints.NONE;
		c.anchor = GridBagConstraints.CENTER;
		add(pobitnoButton, c);
		c.fill = GridBagConstraints.HORIZONTAL;
		c.anchor = GridBagConstraints.NORTHWEST;
		c.gridy++;

		swingTimer = new Timer(1000, e ->
		{
			updateDeathsLabel();
			updateClock();
			updatePing();
			updateRaidKC();
		});
		swingTimer.start();
		updateClock();

		priceItemsTimer = new Timer(60 * 60 * 1000, e -> loadPriceItems());
		priceItemsTimer.start();

		rebuildRanking();
		loadPriceItems();
		refreshRanking();
	}

	void onPluginShutdown()
	{
		if (swingTimer != null)
		{
			swingTimer.stop();
		}
		if (wikiDebounceTimer != null)
		{
			wikiDebounceTimer.stop();
		}
		if (itemDebounceTimer != null)
		{
			itemDebounceTimer.stop();
		}
		if (priceItemsTimer != null)
		{
			priceItemsTimer.stop();
		}
	}

	private static final class ItemEntry
	{
		final int id;
		final String name;
		final String lowerName;

		ItemEntry(int id, String name)
		{
			this.id = id;
			this.name = name;
			this.lowerName = name.toLowerCase(java.util.Locale.ROOT);
		}
	}

	private JPanel cardPanel()
	{
		JPanel panel = new JPanel(new BorderLayout());
		panel.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		panel.setBorder(new EmptyBorder(6, 8, 6, 8));
		return panel;
	}

	private static JLabel headerLabel(String text)
	{
		JLabel label = new JLabel(text.toUpperCase());
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		return label;
	}

	private JButton makeToggle(String label, boolean selected, Consumer<Boolean> onChange)
	{
		JButton button = new JButton();
		button.setFont(FontManager.getRunescapeSmallFont());
		button.setOpaque(false);
		button.setBorderPainted(false);
		button.setContentAreaFilled(false);
		button.setFocusPainted(false);
		button.setHorizontalAlignment(SwingConstants.LEFT);
		button.putClientProperty("psqToggle", selected);
		refreshToggle(button, label);
		button.addActionListener(e ->
		{
			boolean now = !(Boolean) button.getClientProperty("psqToggle");
			button.putClientProperty("psqToggle", now);
			refreshToggle(button, label);
			onChange.accept(now);
		});
		return button;
	}

	private static void refreshToggle(JButton button, String label)
	{
		boolean on = (Boolean) button.getClientProperty("psqToggle");
		button.setText((on ? "[x] " : "[ ] ") + label);
		button.setForeground(on ? ACCENT_YELLOW : ColorScheme.LIGHT_GRAY_COLOR);
	}

	private void playJingle()
	{
		try
		{
			audioPlayer.play(PSQPanel.class, "/logo-jingle.wav", 0);
		}
		catch (Exception ignored)
		{
		}
	}

	private static JTextField innerTextField(IconTextField field)
	{
		for (java.awt.Component component : field.getComponents())
		{
			if (component instanceof FlatTextField)
			{
				return ((FlatTextField) component).getTextField();
			}
		}
		return null;
	}

	private static JButton smallButton(String text)
	{
		JButton button = new JButton(text);
		button.setFont(FontManager.getRunescapeSmallFont());
		button.setForeground(ACCENT_YELLOW);
		button.setBackground(ColorScheme.DARK_GRAY_COLOR);
		button.setOpaque(true);
		button.setMargin(new Insets(2, 8, 2, 8));
		button.setFocusPainted(false);
		return button;
	}

	private void updateDeathsLabel()
	{
		deathsValueLabel.setText(Integer.toString(plugin.getDeaths()));
	}

	private void updateClock()
	{
		clockLabel.setText(java.time.LocalTime.now().format(CLOCK_FORMAT));
	}

	private void updatePing()
	{
		int value = plugin.getPing();
		if (value < 0)
		{
			pingLabel.setText("Ping: --");
			pingLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		}
		else
		{
			pingLabel.setText("Ping: " + value + " ms");
			pingLabel.setForeground(value < 80 ? new Color(80, 220, 100)
				: value < 150 ? ACCENT_YELLOW : new Color(230, 80, 80));
		}
	}

	private void updateRaidKC()
	{
		if (client.getGameState() != GameState.LOGGED_IN || client.getLocalPlayer() == null)
		{
			kcPlayer = null;
			return;
		}

		String name = client.getLocalPlayer().getName();
		if (name == null)
		{
			return;
		}
		name = name.replace(' ', ' ').trim();

		renderRaidKC();

		if (!name.equalsIgnoreCase(kcPlayer)
			|| System.currentTimeMillis() - kcLastFetch > 5 * 60 * 1000)
		{
			kcPlayer = name;
			kcLastFetch = System.currentTimeMillis();
			raidSkills.clear();
			fetchRaidKC(name);
		}
	}

	private void fetchRaidKC(String name)
	{
		hiscoreClient.lookupAsync(name, HiscoreEndpoint.NORMAL).whenCompleteAsync((result, ex) ->
			SwingUtilities.invokeLater(() ->
			{
				if (result == null || ex != null || !name.equalsIgnoreCase(kcPlayer))
				{
					return;
				}
				for (HiscoreSkill skill : RAID_SKILLS)
				{
					Skill s = result.getSkill(skill);
					if (s != null && s.getLevel() > 0)
					{
						raidSkills.put(skill, s);
					}
				}
				updateRaidKC();
			}));
	}

	private void renderRaidKC()
	{
		Map<HiscoreSkill, Skill> skills = raidSkills;
		if (hoveredNick != null)
		{
			Map<HiscoreSkill, Skill> cached = cachedKc(hoveredNick);
			if (cached != null)
			{
				skills = cached;
			}
		}
		for (Map.Entry<HiscoreSkill, JLabel> entry : raidCountLabels.entrySet())
		{
			Skill skill = skills.get(entry.getKey());
			entry.getValue().setText(skill == null ? "--" : formatCount(skill.getLevel()));
		}
	}

	private Map<HiscoreSkill, Skill> cachedKc(String nick)
	{
		KcCacheEntry entry = raidKcCache.get(nick.toLowerCase());
		return entry != null && System.currentTimeMillis() - entry.fetchedAt < KC_CACHE_TTL_MS
			? entry.skills : null;
	}

	private void fetchRaidKCFor(String name)
	{
		hiscoreClient.lookupAsync(name, HiscoreEndpoint.NORMAL).whenCompleteAsync((result, ex) ->
			SwingUtilities.invokeLater(() ->
			{
				if (hoveredNick == null || !name.equalsIgnoreCase(hoveredNick))
				{
					return;
				}
				Map<HiscoreSkill, Skill> skills = new HashMap<>();
				if (result != null && ex == null)
				{
					for (HiscoreSkill skill : RAID_SKILLS)
					{
						Skill s = result.getSkill(skill);
						if (s != null && s.getLevel() > 0)
						{
							skills.put(skill, s);
						}
					}
				}
				raidKcCache.put(name.toLowerCase(),
					new KcCacheEntry(skills, System.currentTimeMillis()));
				renderRaidKC();
			}));
	}

	private static String formatCount(int value)
	{
		return String.format("%,d", value);
	}

	private JPanel createRaidRow(HiscoreSkill skill)
	{
		JPanel row = new JPanel(new BorderLayout());
		row.setOpaque(false);
		row.setBorder(new EmptyBorder(1, 4, 1, 4));

		JPanel left = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 0));
		left.setOpaque(false);

		JLabel icon = new JLabel();
		icon.setPreferredSize(new Dimension(20, 20));
		if (skill.getSpriteId() != -1)
		{
			spriteManager.getSpriteAsync(skill.getSpriteId(), 0, sprite ->
			SwingUtilities.invokeLater(() ->
			{
				java.awt.image.BufferedImage scaled = net.runelite.client.util.ImageUtil.resizeImage(
					net.runelite.client.util.ImageUtil.resizeCanvas(sprite, 25, 25), 20, 20);
				icon.setIcon(new javax.swing.ImageIcon(scaled));
			}));
		}
		left.add(icon);
		row.add(left, BorderLayout.WEST);

		JLabel nameLabel = new JLabel(skill.getName());
		nameLabel.setFont(FontManager.getRunescapeSmallFont());
		nameLabel.setForeground(Color.WHITE);
		row.add(nameLabel, BorderLayout.CENTER);

		JLabel count = new JLabel("--", SwingConstants.RIGHT);
		count.setFont(FontManager.getRunescapeSmallFont());
		count.setForeground(ACCENT_YELLOW);
		raidCountLabels.put(skill, count);
		row.add(count, BorderLayout.EAST);
		return row;
	}

	private Set<String> loadSavedNicks()
	{
		String saved = configManager.getConfiguration(CONFIG_GROUP, NICKS_KEY);
		if (saved == null || saved.isEmpty())
		{
			return new LinkedHashSet<>();
		}
		return Arrays.stream(saved.split(","))
			.map(String::trim)
			.filter(s -> !s.isEmpty())
			.collect(Collectors.toCollection(LinkedHashSet::new));
	}

	private void saveNicks(Set<String> nicks)
	{
		configManager.setConfiguration(CONFIG_GROUP, NICKS_KEY,
			String.join(",", nicks));
	}

	private void addPlayer()
	{
		String nick = searchBar.getText().trim();
		if (nick.isEmpty())
		{
			return;
		}

		if (nick.length() > MAX_USERNAME_LENGTH || !nick.matches("[A-Za-z0-9_ \\-']+"))
		{
			searchBar.setIcon(IconTextField.Icon.ERROR);
			return;
		}

		Set<String> nicks = loadSavedNicks();
		if (nicks.stream().noneMatch(n -> n.equalsIgnoreCase(nick)))
		{
			nicks.add(nick);
			saveNicks(nicks);
		}
		searchBar.setText("");
		searchBar.setIcon(IconTextField.Icon.SEARCH);
		refreshRanking();
	}

	private void removeNick(String nick)
	{
		Set<String> nicks = loadSavedNicks();
		nicks.removeIf(n -> n.equalsIgnoreCase(nick));
		saveNicks(nicks);
		savedNicks.removeIf(n -> n.equalsIgnoreCase(nick));
		raidKcCache.remove(nick.toLowerCase());
		levels.keySet().removeIf(n -> n.equalsIgnoreCase(nick));
		rebuildRanking();
	}

	private static JButton calcButton(String key)
	{
		JButton button = new JButton(key);
		button.setFont(FontManager.getRunescapeBoldFont().deriveFont(14f));
		button.setBackground(ColorScheme.DARK_GRAY_COLOR);
		button.setOpaque(true);
		button.setMargin(new Insets(4, 0, 4, 0));
		button.setFocusPainted(false);
		boolean isDigit = key.length() == 1 && Character.isDigit(key.charAt(0));
		button.setForeground(isDigit ? Color.WHITE : ACCENT_YELLOW);
		return button;
	}

	private void updateCalcDisplay()
	{
		calcDisplay.setText(calcExpression.isEmpty() ? "0" : calcExpression);
		calcDisplay.setCaretPosition(calcDisplay.getText().length());
	}

	private void onCalcKey(String key)
	{
		switch (key)
		{
			case "C":
				calcExpression = "";
				break;
			case "=":
				Double result = Calculator.evaluate(calcExpression);
				if (result != null && !Double.isNaN(result) && !Double.isInfinite(result))
				{
					calcExpression = formatCalc(result);
					updateCalcDisplay();
				}
				else
				{
					calcExpression = "";
					calcDisplay.setText("Error");
				}
				return;
			default:
				break;
		}

		String token;
		switch (key)
		{
			case "÷": token = "/"; break;
			case "×": token = "*"; break;
			case "−": token = "-"; break;
			default: token = key; break;
		}

		if ("Error".equals(calcDisplay.getText()))
		{
			calcExpression = "";
		}

		if (calcExpression.length() >= 64)
		{
			updateCalcDisplay();
			return;
		}

		if (isOperator(token))
		{
			char last = calcExpression.isEmpty() ? '\0' : calcExpression.charAt(calcExpression.length() - 1);
			if (calcExpression.isEmpty() || isOperator(String.valueOf(last)) || last == '(')
			{
				if (token.equals("-"))
				{
					calcExpression += token;
				}
				updateCalcDisplay();
				return;
			}
		}
		else if (token.equals(")") && !calcExpression.contains("("))
		{
			updateCalcDisplay();
			return;
		}

		calcExpression += token;
		updateCalcDisplay();
	}

	private void loadPriceItems()
	{
		if (priceItemsLoading || System.currentTimeMillis() - priceItemsLoadedAt < 24 * 60 * 60 * 1000)
		{
			return;
		}
		priceItemsLoading = true;

		Request request = new Request.Builder()
			.url("https://prices.runescape.wiki/api/v1/osrs/mapping")
			.header("User-Agent", "Plugin Gienka - RuneLite plugin")
			.build();
		httpClient.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, java.io.IOException e)
			{
				priceItemsLoading = false;
				log.debug("Failed to load price item mapping", e);
			}

			@Override
			public void onResponse(Call call, Response response) throws java.io.IOException
			{
				try (response)
				{
					priceItemsLoading = false;
					if (!response.isSuccessful() || response.body() == null)
					{
						return;
					}
					JsonArray data;
					try (java.io.Reader reader = response.body().charStream())
					{
						data = gson.fromJson(reader, JsonArray.class);
					}
					catch (RuntimeException e)
					{
						log.debug("Failed to parse item mapping", e);
						return;
					}
					if (data == null)
					{
						return;
					}
					List<ItemEntry> loaded = new ArrayList<>(data.size());
					for (JsonElement element : data)
					{
						JsonObject item = element.getAsJsonObject();
						if (item.has("name") && item.has("id"))
						{
							loaded.add(new ItemEntry(item.get("id").getAsInt(),
								item.get("name").getAsString()));
						}
					}
					priceItems = List.copyOf(loaded);
					priceItemsLoadedAt = System.currentTimeMillis();
					SwingUtilities.invokeLater(PSQPanel.this::updateItemResults);
				}
			}
		});
	}

	private void updateItemResults()
	{
		itemResultsPanel.removeAll();

		String query = itemSearchBar.getText().trim().toLowerCase(java.util.Locale.ROOT);
		if (query.isEmpty())
		{
			itemResultsPanel.revalidate();
			itemResultsPanel.repaint();
			return;
		}

		if (priceItemsLoadedAt == 0)
		{
			JLabel loading = new JLabel(priceItemsLoading ? "Loading items..." : "Item list unavailable",
				SwingConstants.CENTER);
			loading.setFont(FontManager.getRunescapeSmallFont());
			loading.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			loading.setBorder(new EmptyBorder(4, 0, 4, 0));
			itemResultsPanel.add(loading);
			itemResultsPanel.add(Box.createVerticalGlue());
			itemResultsPanel.revalidate();
			itemResultsPanel.repaint();
			return;
		}

		int shown = 0;
		for (ItemEntry item : priceItems)
		{
			if (!item.lowerName.contains(query))
			{
				continue;
			}
			if (shown++ >= 8)
			{
				break;
			}
			itemResultsPanel.add(createItemRow(item));
		}

		if (shown == 0)
		{
			JLabel none = new JLabel("No items found", SwingConstants.CENTER);
			none.setFont(FontManager.getRunescapeSmallFont());
			none.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			none.setBorder(new EmptyBorder(4, 0, 4, 0));
			itemResultsPanel.add(none);
		}
		itemResultsPanel.add(Box.createVerticalGlue());
		itemResultsPanel.revalidate();
		itemResultsPanel.repaint();
	}

	private JPanel createItemRow(ItemEntry item)
	{
		int id = item.id;
		String name = item.name;

		JPanel row = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 2));
		row.setOpaque(false);
		row.setBorder(new EmptyBorder(1, 4, 1, 4));

		JLabel icon = new JLabel();
		itemManager.getImage(id).addTo(icon);
		JLabel nameLabel = new JLabel(name);
		nameLabel.setFont(FontManager.getRunescapeSmallFont());
		nameLabel.setForeground(Color.WHITE);
		row.add(icon);
		row.add(nameLabel);

		java.awt.event.MouseAdapter clickListener = new java.awt.event.MouseAdapter()
		{
			@Override
			public void mouseClicked(java.awt.event.MouseEvent e)
			{
				if (e.getClickCount() == 1)
				{
					openItemPage(id);
				}
			}
		};
		row.addMouseListener(clickListener);
		nameLabel.addMouseListener(clickListener);
		icon.addMouseListener(clickListener);
		return row;
	}

	private void openItemPage(int itemId)
	{
		LinkBrowser.browse("https://prices.runescape.wiki/osrs/item/" + itemId);
	}

	private static boolean isOperator(String s)
	{
		return s.equals("+") || s.equals("-") || s.equals("*") || s.equals("/") || s.equals("%");
	}

	private static String formatCalc(double value)
	{
		return (value == Math.floor(value) && Math.abs(value) < 1e15)
			? Long.toString((long) value)
			: String.format(java.util.Locale.US, "%.6f", value);
	}

	private void fetchWikiResults()
	{
		String query = wikiSearchBar.getText().trim();
		wikiResultsPanel.removeAll();
		if (query.isEmpty())
		{
			wikiResultsPanel.revalidate();
			wikiResultsPanel.repaint();
			return;
		}

		String url = "https://oldschool.runescape.wiki/api.php?action=opensearch&search="
			+ URLEncoder.encode(query, StandardCharsets.UTF_8)
			+ "&limit=8&namespace=0&format=json";

		httpClient.newCall(new Request.Builder().url(url).build()).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, java.io.IOException e)
			{
				log.debug("Wiki search failed", e);
			}

			@Override
			public void onResponse(Call call, Response response) throws java.io.IOException
			{
				try (response)
				{
					if (!response.isSuccessful() || response.body() == null)
					{
						return;
					}
					JsonArray data;
					try (java.io.Reader reader = response.body().charStream())
					{
						data = gson.fromJson(reader, JsonArray.class);
					}
					catch (RuntimeException e)
					{
						log.debug("Failed to parse wiki results", e);
						return;
					}
					if (data == null || data.size() < 4)
					{
						return;
					}
					JsonArray titles = data.get(1).getAsJsonArray();
					JsonArray urls = data.get(3).getAsJsonArray();
					SwingUtilities.invokeLater(() ->
					{
						if (query.equals(wikiSearchBar.getText().trim()))
						{
							showWikiResults(titles, urls);
						}
					});
				}
			}
		});
	}

	private void showWikiResults(JsonArray titles, JsonArray urls)
	{
		wikiResultsPanel.removeAll();

		if (titles.size() == 0)
		{
			JLabel none = new JLabel("No results found", SwingConstants.CENTER);
			none.setFont(FontManager.getRunescapeSmallFont());
			none.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			none.setBorder(new EmptyBorder(4, 0, 4, 0));
			wikiResultsPanel.add(none);
		}
		else
		{
			for (int i = 0; i < titles.size(); i++)
			{
				String title = titles.get(i).getAsString();
				String url = urls.get(i).getAsString();
				if (url.startsWith("https://"))
				{
					wikiResultsPanel.add(createWikiRow(title, url));
				}
			}
		}
		wikiResultsPanel.add(Box.createVerticalGlue());
		wikiResultsPanel.revalidate();
		wikiResultsPanel.repaint();
	}

	private JPanel createWikiRow(String title, String url)
	{
		JPanel row = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 6, 2));
		row.setOpaque(false);
		row.setBorder(new EmptyBorder(1, 4, 1, 4));

		JLabel label = new JLabel(title);
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(Color.WHITE);
		row.add(label);

		java.awt.event.MouseAdapter clickListener = new java.awt.event.MouseAdapter()
		{
			@Override
			public void mouseClicked(java.awt.event.MouseEvent e)
			{
				if (e.getClickCount() == 1)
				{
					LinkBrowser.browse(url);
				}
			}
		};
		row.addMouseListener(clickListener);
		label.addMouseListener(clickListener);
		return row;
	}

	private void openWikiSearch(String query)
	{
		String text = query.trim();
		if (text.isEmpty())
		{
			return;
		}

		String url = "https://oldschool.runescape.wiki/w/Special:Search?search="
			+ URLEncoder.encode(text, StandardCharsets.UTF_8);
		LinkBrowser.browse(url);
	}

	private void openHiscores(String nick)
	{
		String url = "https://secure.runescape.com/m=hiscore_oldschool/hiscorepersonal.ws?user1="
			+ URLEncoder.encode(nick, StandardCharsets.UTF_8);
		LinkBrowser.browse(url);
	}

	private void refreshRanking()
	{
		savedNicks.clear();
		savedNicks.addAll(loadSavedNicks());

		levels.clear();
		for (String name : savedNicks)
		{
			levels.put(name, -1);
		}
		rebuildRanking();

		for (String name : savedNicks)
		{
			hiscoreClient.lookupAsync(name, HiscoreEndpoint.NORMAL).whenComplete((result, error) ->
				SwingUtilities.invokeLater(() ->
				{
					boolean stillSaved = savedNicks.stream()
						.anyMatch(n -> n.equalsIgnoreCase(name));
					if (stillSaved)
					{
						if (error == null && result != null)
						{
							var skill = result.getSkill(HiscoreSkill.OVERALL);
							levels.put(name, skill != null ? skill.getLevel() : -1);
						}
						rebuildRanking();
					}
				}));
		}
	}

	private void rebuildRanking()
	{
		rankingPanel.removeAll();

		if (levels.isEmpty())
		{
			JLabel empty = new JLabel("No players added", SwingConstants.CENTER);
			empty.setFont(FontManager.getRunescapeSmallFont());
			empty.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			empty.setBorder(new EmptyBorder(6, 0, 6, 0));
			rankingPanel.add(empty);
			rankingPanel.add(Box.createVerticalGlue());
			rankingPanel.revalidate();
			rankingPanel.repaint();
			return;
		}

		List<Map.Entry<String, Integer>> sorted = new ArrayList<>(levels.entrySet());
		sorted.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));

		int rank = 1;
		for (Map.Entry<String, Integer> entry : sorted)
		{
			String levelText = entry.getValue() >= 0 ? "Lv " + entry.getValue() : "—";
			rankingPanel.add(createRankingRow(entry.getKey(), rank++,
				entry.getKey() + " — " + levelText));
		}
		rankingPanel.add(Box.createVerticalGlue());
		rankingPanel.revalidate();
		rankingPanel.repaint();
	}

	private JPanel createRankingRow(String nick, int rank, String text)
	{
		JPanel row = new JPanel(new BorderLayout());
		row.setOpaque(true);
		row.setBackground(ColorScheme.DARK_GRAY_COLOR);
		row.setBorder(new EmptyBorder(8, 4, 8, 4));

		String[] parts = text.split(" — ", 2);
		String levelStr = parts.length > 1 ? parts[1] : "";
		JLabel nameLabel = new JLabel(rank + ". " + parts[0]);
		nameLabel.setFont(FontManager.getRunescapeSmallFont());
		nameLabel.setForeground(Color.WHITE);

		JLabel levelLabel = new JLabel(levelStr);
		levelLabel.setFont(FontManager.getRunescapeSmallFont());
		levelLabel.setForeground(levelStr.startsWith("Lv") ? ACCENT_YELLOW : ColorScheme.LIGHT_GRAY_COLOR);

		MouseAdapter menuListener = new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				showRankingMenu(e, nick);
			}

			@Override
			public void mouseReleased(MouseEvent e)
			{
				showRankingMenu(e, nick);
			}
		};
		MouseAdapter hoverListener = new MouseAdapter()
		{
			@Override
			public void mouseEntered(MouseEvent e)
			{
				row.setBackground(ColorScheme.DARK_GRAY_HOVER_COLOR);
				hoveredNick = nick;
				if (cachedKc(nick) != null)
				{
					renderRaidKC();
				}
				else
				{
					fetchRaidKCFor(nick);
				}
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				row.setBackground(ColorScheme.DARK_GRAY_COLOR);
				if (nick.equalsIgnoreCase(hoveredNick))
				{
					hoveredNick = null;
					renderRaidKC();
				}
			}
		};
		row.addMouseListener(hoverListener);
		row.addMouseListener(menuListener);
		nameLabel.addMouseListener(menuListener);
		levelLabel.addMouseListener(menuListener);

		row.add(nameLabel, BorderLayout.WEST);
		row.add(levelLabel, BorderLayout.EAST);
		return row;
	}

	private void showRankingMenu(MouseEvent e, String nick)
	{
		if (!e.isPopupTrigger())
		{
			return;
		}

		JPopupMenu menu = new JPopupMenu();
		menu.setBackground(ColorScheme.DARKER_GRAY_COLOR);

		JMenuItem removeItem = new JMenuItem("Usuń z rankingu");
		removeItem.addActionListener(ev -> removeNick(nick));

		JMenuItem hiscoresItem = new JMenuItem("Zobacz hiscore");
		hiscoresItem.addActionListener(ev -> openHiscores(nick));

		menu.add(removeItem);
		menu.add(hiscoresItem);
		menu.show(e.getComponent(), e.getX(), e.getY());
	}
}
