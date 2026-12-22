
/*
 * Copyright (c) 2017, honeyhoney <https://github.com/honeyhoney>
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDER AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.hidewarnedattack;

import com.google.common.annotations.VisibleForTesting;
import com.google.inject.Provides;
import net.runelite.api.*;
import net.runelite.api.events.PostMenuSort;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.attackstyles.AttackStylesConfig;
import net.runelite.client.plugins.attackstyles.AttackStylesPlugin;
import net.runelite.client.ui.overlay.OverlayManager;

import javax.annotation.Nullable;
import javax.inject.Inject;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

import static com.hidewarnedattack.AttackStyle.*;

@PluginDescriptor(
        name = "Hide Warned Attacks",
        description = "Hide attack option for warned styles in Attack Styles plugin",
        tags = {"combat", "defence", "magic", "overlay", "ranged", "strength", "warn", "pure"}
)
public class HideWarnedAttackPlugin extends Plugin
{
    private int equippedWeaponTypeVarbit = -1;
    private AttackStyle attackStyle;
    private final Set<Skill> warnedSkills = EnumSet.noneOf(Skill.class);
    private boolean warnedSkillSelected;

    @Inject
    private Client client;

    @Inject
    private ClientThread clientThread;

    @Inject
    private ConfigManager configManager;

    @Inject
    private HideWarnedAttackConfig hideConfig;

    @Inject
    private OverlayManager overlayManager;

    @Inject
    private HideWarnedAttackOverlay overlay;

    @Inject
    private PluginManager pluginManager;

    @Provides
    HideWarnedAttackConfig provideConfig(ConfigManager configManager)
    {
        return configManager.getConfig(HideWarnedAttackConfig.class);
    }

    @Override
    protected void startUp() throws Exception
    {
        overlayManager.add(overlay);
        clientThread.invoke(() ->
        {
            resetWarnings();

            if (client.getGameState() == GameState.LOGGED_IN)
            {
                int attackStyleVarbit = client.getVarpValue(VarPlayerID.COM_MODE);
                equippedWeaponTypeVarbit = client.getVarbitValue(VarbitID.COMBAT_WEAPON_CATEGORY);
                int castingModeVarbit = client.getVarbitValue(VarbitID.AUTOCAST_DEFMODE);

                updateAttackStyle(
                        equippedWeaponTypeVarbit,
                        attackStyleVarbit,
                        castingModeVarbit);

                updateWarning();
            }
        });
    }

    @Override
    protected void shutDown()
    {
        overlayManager.remove(overlay);
        warnedSkills.clear();
    }

    @Nullable
    AttackStyle getAttackStyle()
    {
        return attackStyle;
    }

    boolean isWarnedSkillSelected()
    {
        return warnedSkillSelected;
    }

    @Subscribe
    public void onVarbitChanged(VarbitChanged event)
    {
        if (event.getVarpId() == VarPlayerID.COM_MODE
                || event.getVarbitId() == VarbitID.COMBAT_WEAPON_CATEGORY
                || event.getVarbitId() == VarbitID.AUTOCAST_DEFMODE)
        {
            final int currentAttackStyleVarbit =
                    client.getVarpValue(VarPlayerID.COM_MODE);

            final int currentEquippedWeaponTypeVarbit =
                    client.getVarbitValue(VarbitID.COMBAT_WEAPON_CATEGORY);

            final int currentCastingModeVarbit =
                    client.getVarbitValue(VarbitID.AUTOCAST_DEFMODE);

            equippedWeaponTypeVarbit = currentEquippedWeaponTypeVarbit;

            updateAttackStyle(
                    equippedWeaponTypeVarbit,
                    currentAttackStyleVarbit,
                    currentCastingModeVarbit);

            updateWarning();
        }
    }

    @Subscribe
    public void onConfigChanged(ConfigChanged event)
    {
        if (event.getGroup().equals("attackIndicator"))
        {
            boolean enabled = Boolean.TRUE.toString().equals(event.getNewValue());

            clientThread.invokeLater(() ->
            {
                switch (event.getKey())
                {
                    case "warnForDefensive":
                        updateWarnedSkills(enabled, Skill.DEFENCE);
                        break;

                    case "warnForAttack":
                        updateWarnedSkills(enabled, Skill.ATTACK);
                        break;

                    case "warnForStrength":
                        updateWarnedSkills(enabled, Skill.STRENGTH);
                        break;

                    case "warnForRanged":
                        updateWarnedSkills(enabled, Skill.RANGED);
                        break;

                    case "warnForMagic":
                        updateWarnedSkills(enabled, Skill.MAGIC);
                        break;
                }

                updateWarning();
            });
        }
    }

    private boolean isAttackStylesEnabled()
    {
        return pluginManager.getPlugins().stream()
                .filter(plugin -> plugin instanceof AttackStylesPlugin)
                .findFirst()
                .map(pluginManager::isPluginEnabled)
                .orElse(false);
    }

    public boolean isShowingOverlay()
    {
        return isAttackStylesEnabled()
                && hideConfig.hideNpcAttackOptionsDisplay()
                && warnedSkillSelected;
    }

    private void resetWarnings()
    {
        AttackStylesConfig config =
                configManager.getConfig(AttackStylesConfig.class);

        updateWarnedSkills(config.warnForAttack(), Skill.ATTACK);
        updateWarnedSkills(config.warnForStrength(), Skill.STRENGTH);
        updateWarnedSkills(config.warnForDefence(), Skill.DEFENCE);
        updateWarnedSkills(config.warnForRanged(), Skill.RANGED);
        updateWarnedSkills(config.warnForMagic(), Skill.MAGIC);
    }

    private void updateAttackStyle(
            int equippedWeaponType,
            int attackStyleIndex,
            int castingMode)
    {
        AttackStyle[] attackStyles = getWeaponTypeStyles(equippedWeaponType);

        if (attackStyleIndex < attackStyles.length)
        {
            // from script4525
            // Even though the client has 5 attack styles for Staffs,
            // only attack styles 0-4 are used, with an additional
            // casting mode set for defensive casting.
            if (attackStyleIndex == 4)
            {
                attackStyleIndex += castingMode;
            }

            attackStyle = attackStyles[attackStyleIndex];

            if (attackStyle == null)
            {
                attackStyle = OTHER;
            }
        }
    }

    private AttackStyle[] getWeaponTypeStyles(int weaponType)
    {
        // from script4525
        int weaponStyleEnum =
                client.getEnum(EnumID.WEAPON_STYLES).getIntValue(weaponType);

        if (weaponStyleEnum == -1)
        {
            // Blue moon spear
            if (weaponType == 22)
            {
                return new AttackStyle[]{
                        AttackStyle.ACCURATE,
                        AttackStyle.AGGRESSIVE,
                        null,
                        DEFENSIVE,
                        CASTING,
                        DEFENSIVE_CASTING
                };
            }

            // Partisan
            if (weaponType == 30)
            {
                return new AttackStyle[]{
                        AttackStyle.ACCURATE,
                        AttackStyle.AGGRESSIVE,
                        AttackStyle.AGGRESSIVE,
                        DEFENSIVE
                };
            }

            return new AttackStyle[0];
        }

        int[] weaponStyleStructs =
                client.getEnum(weaponStyleEnum).getIntVals();

        AttackStyle[] styles = new AttackStyle[weaponStyleStructs.length];

        int i = 0;

        for (int style : weaponStyleStructs)
        {
            StructComposition attackStyleStruct =
                    client.getStructComposition(style);

            String attackStyleName =
                    attackStyleStruct.getStringValue(ParamID.ATTACK_STYLE_NAME);

            AttackStyle attackStyle =
                    AttackStyle.valueOf(attackStyleName.toUpperCase());

            if (attackStyle == OTHER)
            {
                // "Other" is used for no style
                ++i;
                continue;
            }

            // "Defensive" is used for Defensive and also Defensive casting
            if (i == 5 && attackStyle == DEFENSIVE)
            {
                attackStyle = DEFENSIVE_CASTING;
            }

            styles[i++] = attackStyle;
        }

        return styles;
    }

    private void updateWarnedSkills(boolean enabled, Skill skill)
    {
        if (enabled)
        {
            warnedSkills.add(skill);
        }
        else
        {
            warnedSkills.remove(skill);
        }
    }

    // Update the 'warned skill selected' flag.
    private void updateWarning()
    {
        warnedSkillSelected = false;

        if (attackStyle != null)
        {
            for (Skill skill : attackStyle.getSkills())
            {
                if (warnedSkills.contains(skill))
                {
                    warnedSkillSelected = true;
                    break;
                }
            }
        }
    }

    @VisibleForTesting
    Set<Skill> getWarnedSkills()
    {
        return warnedSkills;
    }

    @Subscribe
    public void onPostMenuSort(PostMenuSort event)
    {
        if (!isAttackStylesEnabled())
        {
            return;
        }

        if (!warnedSkillSelected)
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
