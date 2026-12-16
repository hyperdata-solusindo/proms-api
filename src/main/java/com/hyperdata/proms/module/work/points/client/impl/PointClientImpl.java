package com.hyperdata.proms.module.work.points.client.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.module.work.points.client.contract.PointClient;
import com.hyperdata.proms.module.work.points.constant.FocusPointRule;
import com.hyperdata.proms.module.work.points.constant.PointOutboxEventType;
import com.hyperdata.proms.module.work.points.dto.FocusPointAward;
import com.hyperdata.proms.module.work.points.entity.PointEntry;
import com.hyperdata.proms.module.work.points.entity.PointOutboxEvent;
import com.hyperdata.proms.module.work.points.repository.PointEntryRepository;
import com.hyperdata.proms.module.work.points.repository.PointOutboxEventRepository;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class PointClientImpl implements PointClient {

    private final PointEntryRepository pointEntryRepository;
    private final PointOutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public void awardFocusSession(FocusPointAward award) {
        PointEntry entry = new PointEntry();
        entry.setTenantId(award.tenantId());
        entry.setUserId(award.userId());
        entry.setRuleCode(FocusPointRule.RULE_CODE);
        entry.setPoints(FocusPointRule.POINTS);
        entry.setPolicyVersion(FocusPointRule.POLICY_VERSION);
        entry.setOccurredAt(award.occurredAt());
        entry.setCreatedBy(award.userId());
        pointEntryRepository.save(entry);

        PointOutboxEvent event = new PointOutboxEvent();
        event.setTenantId(award.tenantId());
        event.setEventType(PointOutboxEventType.FOCUS_SESSION_COMPLETED);
        event.setAggregateId(award.sessionId());
        event.setPayload(serializePayload(award));
        event.setActorId(award.userId());
        event.setOccurredAt(award.occurredAt());
        outboxEventRepository.save(event);
    }

    private String serializePayload(FocusPointAward award) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                "sessionId", award.sessionId().toString(),
                "ruleCode", FocusPointRule.RULE_CODE,
                "points", FocusPointRule.POINTS));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize focus point outbox payload", ex);
        }
    }
}
