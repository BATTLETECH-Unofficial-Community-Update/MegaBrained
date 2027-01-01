/*
 * Copyright (C) 2026-2027 MegaBrained Contributors. All Rights Reserved.
 *
 * This file is part of MegaBrained, a BattleTech campaign exporter targeting
 * MegaMek and MekHQ (https://megamek.org). MegaMek and MekHQ are
 * Copyright (C) The MegaMek Team and licensed under GPLv3.
 *
 * MegaBrained is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License (GPL),
 * version 3 or (at your option) any later version,
 * as published by the Free Software Foundation.
 *
 * MegaBrained is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty
 * of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * A copy of the GPL should have been included with this project;
 * if not, see <https://www.gnu.org/licenses/>.
 *
 * NOTICE: MegaBrained is a community project creating free software for the
 * BattleTech community and integrating with MegaMek/MekHQ.
 *
 * MechWarrior, BattleMech, `Mech and AeroTech are registered trademarks
 * of The Topps Company, Inc. All Rights Reserved.
 *
 * Catalyst Game Labs and the Catalyst Game Labs logo are trademarks of
 * InMediaRes Productions, LLC.
 *
 * MechWarrior Copyright Microsoft Corporation. MegaBrained was created under
 * Microsoft's "Game Content Usage Rules"
 * <https://www.xbox.com/en-US/developers/rules> and it is not endorsed by or
 * affiliated with Microsoft.
 */
package io.github.megabrained.converter.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.annotation.Nullable;

/**
 * DropShip and upgrade snapshot from an HBS BattleTech export.
 *
 * @param curDropship            current ship type ({@code "Leopard"}, {@code "Argo"}, {@code "Union"}, etc.)
 * @param curDropshipDefId       UCU/mod DropShip definition ID, or {@code null}
 * @param curDropshipName        display name of the ship, or {@code null}
 * @param purchasedUpgrades      purchased ship upgrade IDs
 * @param shipLoanMonths         remaining loan months
 * @param shipLoanMonthlyPayment monthly ship loan payment
 * @param spriteFile             optional exported retail ship sprite path relative to {@code hbs-export.json}
 * @param fluffFile              optional exported retail ship fluff illustration path relative to
 *                               {@code hbs-export.json}
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ShipInfo(
      @Nullable String curDropship,
      @Nullable String curDropshipDefId,
      @Nullable String curDropshipName,
      @Nullable List<String> purchasedUpgrades,
      int shipLoanMonths,
      int shipLoanMonthlyPayment,
      @Nullable String spriteFile,
      @Nullable String fluffFile) {

    public ShipInfo {
        purchasedUpgrades = (purchasedUpgrades == null) ? List.of() : List.copyOf(purchasedUpgrades);
    }
}
