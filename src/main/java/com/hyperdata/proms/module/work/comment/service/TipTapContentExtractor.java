package com.hyperdata.proms.module.work.comment.service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class TipTapContentExtractor {

    private static final String NODE_TYPE = "type";
    private static final String NODE_CONTENT = "content";
    private static final String NODE_ATTRS = "attrs";
    private static final String NODE_TEXT = "text";
    private static final String TYPE_MENTION = "mention";
    private static final String TYPE_TEXT = "text";
    private static final String TYPE_HARD_BREAK = "hardBreak";
    private static final Set<String> BLOCK_TYPES = Set.of(
        "paragraph", "heading", "blockquote", "codeBlock", "listItem");
    private static final Pattern TASK_REF_PATTERN = Pattern.compile("#([A-Z]{2,5})-(\\d+)");

    private TipTapContentExtractor() {
    }

    record TaskReferenceToken(String boardKey, int number) {
    }

    record ExtractedContent(
        String bodyText,
        Set<UUID> mentionUserIds,
        Set<TaskReferenceToken> taskReferences) {
    }

    static ExtractedContent extract(Map<String, Object> document) {
        StringBuilder text = new StringBuilder();
        Set<UUID> userIds = new LinkedHashSet<>();
        Set<TaskReferenceToken> taskRefs = new LinkedHashSet<>();

        if (document != null) {
            visitNode(document, text, userIds, taskRefs);
        }

        return new ExtractedContent(
            text.toString().trim(),
            Set.copyOf(userIds),
            Set.copyOf(taskRefs));
    }

    private static void visitNode(
        Map<?, ?> node,
        StringBuilder text,
        Set<UUID> userIds,
        Set<TaskReferenceToken> taskRefs) {
        Object typeObj = node.get(NODE_TYPE);
        String type = typeObj != null ? typeObj.toString() : "";

        if (TYPE_TEXT.equals(type)) {
            Object rawText = node.get(NODE_TEXT);
            if (rawText != null) {
                String value = rawText.toString();
                text.append(value);
                Matcher matcher = TASK_REF_PATTERN.matcher(value);
                while (matcher.find()) {
                    taskRefs.add(new TaskReferenceToken(matcher.group(1), Integer.parseInt(matcher.group(2))));
                }
            }
            return;
        }

        if (TYPE_MENTION.equals(type)) {
            Object attrsObj = node.get(NODE_ATTRS);
            if (attrsObj instanceof Map<?, ?> attrs) {
                Object idObj = attrs.get("id");
                if (idObj != null) {
                    try {
                        userIds.add(UUID.fromString(idObj.toString().trim()));
                    } catch (IllegalArgumentException ignored) {
                        // abaikan id mention tidak valid
                    }
                }
                Object labelObj = attrs.get("label");
                if (labelObj != null && !labelObj.toString().isBlank()) {
                    text.append('@').append(labelObj.toString().trim());
                }
            }
            return;
        }

        if (TYPE_HARD_BREAK.equals(type)) {
            text.append('\n');
            return;
        }

        Object contentObj = node.get(NODE_CONTENT);
        if (contentObj instanceof List<?> children) {
            for (Object child : children) {
                if (child instanceof Map<?, ?> childMap) {
                    visitNode(childMap, text, userIds, taskRefs);
                }
            }
        }

        if (BLOCK_TYPES.contains(type) && !text.isEmpty() && text.charAt(text.length() - 1) != '\n') {
            text.append('\n');
        }
    }
}
