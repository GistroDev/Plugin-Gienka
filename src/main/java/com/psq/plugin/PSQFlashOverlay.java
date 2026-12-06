package com.psq.plugin;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayPriority;

public class PSQFlashOverlay extends Overlay
{
	private final Client client;
	private final PSQConfig config;

	@Inject
	PSQFlashOverlay(Client client, PSQConfig config)
	{
		this.client = client;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ALWAYS_ON_TOP);
		setPriority(OverlayPriority.HIGH);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!config.maidenBloodFlash() || client.getGameState() != GameState.LOGGED_IN)
		{
			return null;
		}

		for (NPC npc : client.getTopLevelWorldView().npcs())
		{
			if (isMaiden(npc.getId()) && npc.getAnimation() == AnimationID.MAIDEN_ATTACK_BLOOD)
			{
				int width = client.getCanvasWidth();
				int height = client.getCanvasHeight();
				graphics.setColor(new Color(255, 30, 30, 100));
				graphics.fillRect(0, 0, width, height);
				return new Dimension(width, height);
			}
		}

		return null;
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
