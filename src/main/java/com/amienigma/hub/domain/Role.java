package com.amienigma.hub.domain;

/** USER < MOD < ADMIN. MODs moderate forums and the wall; ADMINs also manage roles. */
public enum Role {
    USER, MOD, ADMIN;

    public boolean atLeast(Role other) {
        return this.ordinal() >= other.ordinal();
    }
}
