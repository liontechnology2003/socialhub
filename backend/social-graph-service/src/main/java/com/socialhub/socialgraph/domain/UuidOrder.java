package com.socialhub.socialgraph.domain;

import java.util.UUID;

/**
 * Orders UUIDs the same way PostgreSQL does: as 16 unsigned bytes, most
 * significant bits first. {@link UUID#compareTo(UUID)} compares the two halves
 * as signed longs, which disagrees with PostgreSQL once a UUID has its top bit
 * set and would break the {@code user_low_id < user_high_id} check constraint.
 */
public final class UuidOrder {

    private UuidOrder() {}

    public static int compare(UUID first, UUID second) {
        int mostSignificant = Long.compareUnsigned(first.getMostSignificantBits(), second.getMostSignificantBits());
        if (mostSignificant != 0) {
            return mostSignificant;
        }
        return Long.compareUnsigned(first.getLeastSignificantBits(), second.getLeastSignificantBits());
    }

    public static UUID low(UUID first, UUID second) {
        return compare(first, second) <= 0 ? first : second;
    }

    public static UUID high(UUID first, UUID second) {
        return compare(first, second) <= 0 ? second : first;
    }
}
