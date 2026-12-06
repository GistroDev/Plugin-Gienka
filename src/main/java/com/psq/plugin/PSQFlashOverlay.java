package com.psq.plugin;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayPriority;

public class PSQFlashOverlay extends Overlay
{
	private static final Color MAIDEN_FLASH_COLOR = new Color(255, 30, 30, 100);
	private static final Color DEATH_TEXT_COLOR = new Color(255, 235, 80);
	private static final String DEATH_TEXT = "Ale jestes pizda.";

	private final PSQPlugin plugin;
	private final PSQConfig config;
	private final Client client;

	@Inject
	PSQFlashOverlay(PSQPlugin plugin, PSQConfig config, Client client)
	{
		this.plugin = plugin;
		this.config = config;
		this.client = client;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ALWAYS_ON_TOP);
		setPriority(OverlayPriority.HIGH);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return null;
		}

		boolean drawing = false;

		if (config.maidenBloodFlash() && isMaidenBloodAttacking())
		{
			int width = client.getCanvasWidth();
			int height = client.getCanvasHeight();
			graphics.setColor(MAIDEN_FLASH_COLOR);
			graphics.fillRect(0, 0, width, height);
			drawing = true;
		}

		if (plugin.isDeathMessageVisible())
		{
			int width = client.getCanvasWidth();
			int height = client.getCanvasHeight();
			graphics.setFont(FontManager.getRunescapeBoldFont());
			FontMetrics metrics = graphics.getFontMetrics();
			int x = (width - metrics.stringWidth(DEATH_TEXT)) / 2;
			int y = height / 2;
			graphics.setColor(Color.BLACK);
			graphics.drawString(DEATH_TEXT, x + 2, y + 2);
			graphics.setColor(DEATH_TEXT_COLOR);
			graphics.drawString(DEATH_TEXT, x, y);
			drawing = true;
		}

		if (!drawing)
		{
			return null;
		}
		return new Dimension(client.getCanvasWidth(), client.getCanvasHeight());
	}

	private boolean isMaidenBloodAttacking()
	{
		for (NPC npc : client.getTopLevelWorldView().npcs())
		{
			if (isMaiden(npc.getId()) && npc.getAnimation() == AnimationID.MAIDEN_ATTACK_BLOOD)
			{
				return true;
			}
		}
		return false;
	}

	private static boolean isMaiden(int npcId)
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
}
