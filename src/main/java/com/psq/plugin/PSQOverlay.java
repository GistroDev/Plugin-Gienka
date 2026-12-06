package com.psq.plugin;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

public class PSQOverlay extends OverlayPanel
{
	private final PSQPlugin plugin;
	private final PSQConfig config;

	@Inject
	PSQOverlay(PSQPlugin plugin, PSQConfig config)
	{
		super(plugin);
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.TOP_LEFT);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!config.showDeathCounter())
		{
			return null;
		}

		panelComponent.getChildren().clear();
		panelComponent.getChildren().add(TitleComponent.builder()
			.text("PSQ")
			.color(Color.YELLOW)
			.build());
		panelComponent.getChildren().add(LineComponent.builder()
			.left("Deaths")
			.right(Integer.toString(plugin.getDeaths()))
			.rightColor(Color.YELLOW)
			.build());

		return super.render(graphics);
	}
}
