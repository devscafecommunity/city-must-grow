package com.devscafe.citymustgrow.core.weapon;

/** Why a combination is not a weapon. */
public record Refusal(Reason reason, String detail) {

    public enum Reason {
        UNKNOWN_FAMILY, UNKNOWN_MATERIAL, UNKNOWN_QUALITY, UNKNOWN_PART, MISSING_PART, SLOT_NOT_IN_FAMILY, WRONG_SLOT,
        PART_NOT_FOR_FAMILY, MISSING_TAG, TOO_LIGHT, TOO_HEAVY, NO_DAMAGE_KIND
    }

    @Override
    public String toString() {
        return reason + ": " + detail;
    }
}
