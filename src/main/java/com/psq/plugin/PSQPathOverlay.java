package com.psq.plugin;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.util.Set;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Perspective;
import net.runelite.api.coords.LocalPoint;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayPriority;

public class PSQPathOverlay extends Overlay
{
	private static final Color TILE_COLOR = new Color(80, 220, 110, 70);

	private final PSQPlugin plugin;
	private final PSQConfig config;
	private final Client client;

	@Inject
	PSQPathOverlay(PSQPlugin plugin, PSQConfig config, Client client)
	{
		this.plugin = plugin;
		this.config = config;
		this.client = client;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
		setPriority(OverlayPriority.LOW);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!config.verzikPathMarkers() || client.getGameState() != GameState.LOGGED_IN)
		{
			return null;
		}

		Set<Long> tiles = plugin.getWalkedTiles();
		if (tiles.isEmpty())
		{
			return null;
		}

		int plane = client.getTopLevelWorldView().getPlane();
		int width = client.getCanvasWidth();
		int height = client.getCanvasHeight();
		int margin = 64;

		graphics.setColor(TILE_COLOR);
		for (long key : tiles)
		{
			if ((int) (key >>> 32) != plane)
			{
				continue;
			}
			int x = (int) ((key >> 16) & 0xFFFF);
			int y = (int) (key & 0xFFFF);
			LocalPoint point = LocalPoint.fromScene(x, y);
			net.runelite.api.Point canvasPoint = Perspective.localToCanvas(client, point, 0);
			if (canvasPoint == null
				|| canvasPoint.getX() < -margin || canvasPoint.getX() > width + margin
				|| canvasPoint.getY() < -margin || canvasPoint.getY() > height + margin)
			{
				continue;
			}
			Polygon poly = Perspective.getCanvasTilePoly(client, point);
			if (poly != null)
			{
				graphics.fill(poly);
			}
		}

		return null;
	}
}
