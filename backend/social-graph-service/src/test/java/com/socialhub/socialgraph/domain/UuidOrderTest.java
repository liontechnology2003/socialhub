package com.socialhub.socialgraph.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UuidOrderTest {

    @Test
    void ordersLikePostgreSqlUsingUnsignedComparison() {
        UUID topBitSet = UUID.fromString("80000000-0000-0000-0000-000000000000");
        UUID topBitClear = UUID.fromString("7fffffff-ffff-ffff-ffff-ffffffffffff");

        // Java's UUID.compareTo uses signed longs and gets this pair backwards.
        assertThat(topBitSet.compareTo(topBitClear)).isNegative();
        assertThat(UuidOrder.compare(topBitSet, topBitClear)).isPositive();
        assertThat(UuidOrder.low(topBitSet, topBitClear)).isEqualTo(topBitClear);
        assertThat(UuidOrder.high(topBitSet, topBitClear)).isEqualTo(topBitSet);
    }

    @Test
    void friendshipOrdersLowAndHighByUnsignedUuid() {
        UUID first = UUID.fromString("ffffffff-0000-0000-0000-000000000000");
        UUID second = UUID.fromString("00000000-ffff-ffff-ffff-ffffffffffff");

        Friendship friendship = Friendship.between(UUID.randomUUID(), first, second, Instant.now());

        assertThat(friendship.getUserLowId()).isEqualTo(second);
        assertThat(friendship.getUserHighId()).isEqualTo(first);
        assertThat(friendship.otherUser(second)).isEqualTo(first);
    }
}
