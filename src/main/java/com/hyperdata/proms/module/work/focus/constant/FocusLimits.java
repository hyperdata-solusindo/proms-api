package com.hyperdata.proms.module.work.focus.constant;

import java.time.Duration;

public final class FocusLimits {

    public static final String IDEMPOTENCY_PREFIX = "focus:session:";
    public static final int IDEMPOTENCY_KEY_MIN = 1;
    public static final int IDEMPOTENCY_KEY_MAX = 255;
    public static final Duration IDEMPOTENCY_TTL = Duration.ofHours(24);

    private FocusLimits() {
    }
}
