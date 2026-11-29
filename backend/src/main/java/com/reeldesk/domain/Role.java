package com.reeldesk.domain;

public enum Role {
    ADMIN, EDITOR, VIEWER;

    public boolean isStaff() {
        return this == ADMIN || this == EDITOR;
    }
}
