package com.setabite.backend.store;

interface Expiring {
    long expiresAtNanos();
}