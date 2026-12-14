package com.hyperdata.proms.module.chat.message.constant;

public final class ChatMessageConstants {

    public static final int DEFAULT_PAGE_LIMIT = 50;
    public static final int MAX_PAGE_LIMIT = 100;

    public static final String MSG_NOT_FOUND = "Chat message not found";
    public static final String MSG_FORBIDDEN_EDIT = "Only the original sender can edit this message";
    public static final String MSG_FORBIDDEN_DELETE = "Only the original sender can delete this message";
    public static final String MSG_CHANNEL_NOT_FOUND = "Chat channel not found";
    public static final String MSG_PARENT_NOT_FOUND = "Parent message not found in this channel";

    private ChatMessageConstants() {
    }
}
