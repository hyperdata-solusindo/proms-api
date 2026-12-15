package com.hyperdata.proms.module.work.attachment.event;

import static org.mockito.Mockito.verify;

import com.hyperdata.proms.common.storage.StorageService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AttachmentCleanupListenerTest {

    @Mock
    private StorageService storageService;

    @InjectMocks
    private AttachmentCleanupListener listener;

    @Test
    @DisplayName("GIVEN AttachmentDeletedEvent WHEN onAttachmentDeleted THEN delegates delete to StorageService")
    void givenEvent_whenOnAttachmentDeleted_thenDeletesFromStorage() {
        listener.onAttachmentDeleted(new AttachmentDeletedEvent("tenant/tasks/2026/12/file.pdf"));
        verify(storageService).delete("tenant/tasks/2026/12/file.pdf");
    }
}
