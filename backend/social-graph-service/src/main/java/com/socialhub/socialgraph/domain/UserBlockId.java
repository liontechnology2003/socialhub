package com.socialhub.socialgraph.domain;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class UserBlockId implements Serializable {

    private UUID blockerId;
    private UUID blockedId;

    protected UserBlockId() {}

    public UserBlockId(UUID blockerId, UUID blockedId) {
        this.blockerId = blockerId;
        this.blockedId = blockedId;
    }

    public UUID getBlockerId() {
        return blockerId;
    }

    public UUID getBlockedId() {
        return blockedId;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof UserBlockId that)) {
            return false;
        }
        return Objects.equals(blockerId, that.blockerId) && Objects.equals(blockedId, that.blockedId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(blockerId, blockedId);
    }
}
