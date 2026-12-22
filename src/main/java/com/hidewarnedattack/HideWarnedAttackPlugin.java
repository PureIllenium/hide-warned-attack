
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

import net.runelite.api.*;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.attackstyles.AttackStylesConfig;
import net.runelite.client.plugins.attackstyles.AttackStylesPlugin;
import net.runelite.client.ui.overlay.OverlayManager;

import javax.inject.Inject;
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

    @Override
    protected void startUp() {
        overlayManager.add(overlay);

        clientThread.invoke(() ->
        {
            resetWarnings();

            if (client.getGameState() == GameState.LOGGED_IN)
            {
                int attackStyleVarbit = client.getVarpValue(VarPlayerID.COM_MODE);
                equippedWeaponTypeVarbit =
                        client.getVarbitValue(VarbitID.COMBAT_WEAPON_CATEGORY);
                int castingModeVarbit =
                        client.getVarbitValue(VarbitID.AUTOCAST_DEFMODE);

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

        if (attackStyleIndex == 4)
        {
            attackStyleIndex += castingMode;
        }

        if (attackStyleIndex >= 0 && attackStyleIndex < attackStyles.length)
        {
            attackStyle = attackStyles[attackStyleIndex];

            if (attackStyle == null)
            {
                attackStyle = OTHER;
            }
        }
        else
        {
            attackStyle = OTHER;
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

}