package com.hyperdata.proms.module.collaboration.realtime.constant;

import java.util.regex.Pattern;

public final class BroadcastChannelPattern {

    public static final Pattern PRIVATE_CHANNEL = Pattern.compile(
        "^private-tenant\\.([0-9a-fA-F-]{36})\\.(user|chat)\\.([0-9a-fA-F-]{36})$");

    private BroadcastChannelPattern() {
    }
}
