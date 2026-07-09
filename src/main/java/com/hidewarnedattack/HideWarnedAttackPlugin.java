package com.hidewarnedattack;

import com.google.inject.Provides;
import java.lang.reflect.Field;
import java.util.Arrays;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.PostMenuSort;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDependency;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.attackstyles.AttackStylesPlugin;
import net.runelite.client.ui.overlay.OverlayManager;

@Slf4j
@PluginDescriptor(
		name = "Hide Warned Attacks"
)
@PluginDependency(AttackStylesPlugin.class)
public class HideWarnedAttackPlugin extends Plugin
{
	@Inject
	private Client client;

	@Inject
	private HideWarnedAttackConfig config;

	@Inject
	private AttackStylesPlugin attackStylesPlugin;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private HideWarnedAttackOverlay overlay;

	@Provides
	HideWarnedAttackConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(HideWarnedAttackConfig.class);
	}

	@Override
	protected void startUp()
	{
		overlayManager.add(overlay);
	}

	@Override
	protected void shutDown()
	{
		overlayManager.remove(overlay);
	}

	/**
	 * Called by the overlay every frame.
	 */
	public boolean isShowingOverlay()
	{
		return config.hideNpcAttackOptionsDisplay() && warnedStyleSelected();
	}

	boolean warnedStyleSelected()
	{
		try
		{
			Field field = AttackStylesPlugin.class.getDeclaredField("warnedSkillSelected");
			field.setAccessible(true);
			return field.getBoolean(attackStylesPlugin);
		}
		catch (ReflectiveOperationException e)
		{
			log.warn("Unable to check warned skill state", e);
			return false;
		}
	}

	@Subscribe
	public void onPostMenuSort(PostMenuSort event)
	{
		if (!warnedStyleSelected())
		{
			return;
		}

		MenuEntry[] filtered = Arrays.stream(client.getMenuEntries())
				.filter(entry ->
				{
					if (!"Attack".equalsIgnoreCase(entry.getOption()))
					{
						return true;
					}

					MenuAction action = entry.getType();

					return action != MenuAction.NPC_FIRST_OPTION
							&& action != MenuAction.NPC_SECOND_OPTION
							&& action != MenuAction.NPC_THIRD_OPTION
							&& action != MenuAction.NPC_FOURTH_OPTION
							&& action != MenuAction.NPC_FIFTH_OPTION;
				})
				.toArray(MenuEntry[]::new);

		client.setMenuEntries(filtered);
	}
}