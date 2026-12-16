package com.hyperdata.proms.module.work.search.constant;

import java.util.List;

public final class SearchType {

    public static final String TASK = "task";
    public static final String BOARD = "board";
    public static final String PERSON = "person";
    public static final List<String> ALL = List.of(TASK, BOARD, PERSON);

    private SearchType() {
    }
}
