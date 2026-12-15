package com.hyperdata.proms.module.work.comment.constant;

import java.util.Set;

public final class CommentVisibility {

    public static final String INTERNAL = "internal";
    public static final String CLIENT = "client";
    public static final Set<String> ALL = Set.of(INTERNAL, CLIENT);

    private CommentVisibility() {
    }
}
