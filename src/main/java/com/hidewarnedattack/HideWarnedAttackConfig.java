package com.hidewarnedattack;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup("hidewarnedattack")
public interface HideWarnedAttackConfig extends Config
{
	@ConfigItem(
			keyName = "hideNpcAttackOptionsDisplay",
			name = "Hidden Attack Display",
			description = "Displays a message when NPC Attack Options are being hidden."
	)

	default boolean hideNpcAttackOptionsDisplay()
	{
		return true;
	}
}