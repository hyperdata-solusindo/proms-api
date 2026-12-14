package com.hyperdata.proms.module.chat.media.repository;

import com.hyperdata.proms.module.chat.media.entity.Attachment;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttachmentRepository extends JpaRepository<Attachment, UUID> {
}
