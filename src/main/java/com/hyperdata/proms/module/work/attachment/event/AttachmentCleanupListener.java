package com.hyperdata.proms.module.work.attachment.event;

import com.hyperdata.proms.common.storage.StorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class AttachmentCleanupListener {

    private final StorageService storageService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAttachmentDeleted(AttachmentDeletedEvent event) {
        if (event != null && event.storageKey() != null && !event.storageKey().isBlank()) {
            log.debug("Deleting physical attachment after commit: storageKey={}", event.storageKey());
            storageService.delete(event.storageKey());
        }
    }
}
