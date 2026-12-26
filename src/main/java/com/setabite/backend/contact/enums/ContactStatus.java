package com.setabite.backend.contact.enums;

import java.util.Set;

public enum ContactStatus {
    NEW, IN_PROGRESS, RESOLVED, SPAM;

    /** RESOLVED dobara khul sakta hai, galti se SPAM hua wapas NEW ho sakta hai. */
    public boolean canMoveTo(ContactStatus to) {
        Set<ContactStatus> allowed = switch (this) {
            case NEW -> Set.of(IN_PROGRESS, RESOLVED, SPAM);
            case IN_PROGRESS -> Set.of(RESOLVED, SPAM);
            case RESOLVED -> Set.of(IN_PROGRESS);
            case SPAM -> Set.of(NEW);
        };
        return allowed.contains(to);
    }
}