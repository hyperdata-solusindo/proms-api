package com.hyperdata.proms.module.work.points.repository;

import com.hyperdata.proms.module.work.points.entity.PointOutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PointOutboxEventRepository extends JpaRepository<PointOutboxEvent, Long> {
}
