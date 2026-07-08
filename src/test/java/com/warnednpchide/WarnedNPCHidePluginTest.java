package com.warnednpchide;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class WarnedNPCHidePluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(WarnedNPCHidePlugin.class);
		RuneLite.main(args);
	}
}