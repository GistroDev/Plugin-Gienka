package com.psq.plugin;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup("psq-osrs-plugin")
public interface PSQConfig extends Config
{
	@ConfigItem(
		keyName = "greeting",
		name = "Welcome Greeting",
		description = "The message to show to the user when they login"
	)
	default String greeting()
	{
		return "Witaj Wojowniku z Pobitna.";
	}

	@ConfigItem(
		keyName = "showDeathCounter",
		name = "Show Death Counter",
		description = "Display the death counter overlay on screen"
	)
	default boolean showDeathCounter()
	{
		return true;
	}

	@ConfigItem(
		keyName = "maidenBloodFlash",
		name = "Maiden Blood Warning",
		description = "Flash the screen red when Maiden of Sugadinti (ToB) performs her blood attack"
	)
	default boolean maidenBloodFlash()
	{
		return false;
	}

	@ConfigItem(
		keyName = "verzikPathMarkers",
		name = "Verzik Path Markers",
		description = "Highlight floor tiles that players have walked on during Verzik phase 3 (ToB)"
	)
	default boolean verzikPathMarkers()
	{
		return false;
	}
}
