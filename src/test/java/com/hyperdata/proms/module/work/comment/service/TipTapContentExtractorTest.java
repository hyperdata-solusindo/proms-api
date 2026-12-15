package com.hyperdata.proms.module.work.comment.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TipTapContentExtractorTest {

    @Test
    @DisplayName("GIVEN TipTap doc with mention, text, and #NB-12 ref WHEN extract THEN extracts bodyText, userIds, and taskKeys")
    void givenTipTapDoc_whenExtract_thenExtractsTextMentionsAndTaskKeys() {
        UUID mentionedId = UUID.randomUUID();
        Map<String, Object> doc = Map.of(
            "type", "doc",
            "content", List.of(
                Map.of(
                    "type", "paragraph",
                    "content", List.of(
                        Map.of("type", "mention", "attrs",
                            Map.of("id", mentionedId.toString(), "label", "Fariz Keren")),
                        Map.of("type", "text", "text", " tolong cek #NB-12 sore ini")))));

        TipTapContentExtractor.ExtractedContent extracted = TipTapContentExtractor.extract(doc);

        assertThat(extracted.bodyText()).isEqualTo("@Fariz Keren tolong cek #NB-12 sore ini");
        assertThat(extracted.mentionUserIds()).containsExactly(mentionedId);
        assertThat(extracted.taskReferences())
            .containsExactly(new TipTapContentExtractor.TaskReferenceToken("NB", 12));
    }

    @Test
    @DisplayName("GIVEN empty TipTap doc WHEN extract THEN returns blank bodyText and empty collections")
    void givenEmptyDoc_whenExtract_thenReturnsBlankBodyText() {
        Map<String, Object> doc = Map.of("type", "doc", "content", List.of(Map.of("type", "paragraph")));
        TipTapContentExtractor.ExtractedContent extracted = TipTapContentExtractor.extract(doc);

        assertThat(extracted.bodyText()).isBlank();
        assertThat(extracted.mentionUserIds()).isEmpty();
        assertThat(extracted.taskReferences()).isEmpty();
    }
}
