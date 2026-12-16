package com.hyperdata.proms.module.work.points.repository;

import com.hyperdata.proms.module.work.points.entity.PointEntry;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PointEntryRepository extends JpaRepository<PointEntry, UUID> {
}
