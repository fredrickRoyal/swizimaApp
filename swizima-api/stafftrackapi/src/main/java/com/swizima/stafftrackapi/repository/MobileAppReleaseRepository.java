package com.swizima.stafftrackapi.repository;

import com.swizima.stafftrackapi.entity.MobileAppRelease;
import com.swizima.stafftrackapi.entity.enums.RecordStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MobileAppReleaseRepository extends JpaRepository<MobileAppRelease, UUID> {

    List<MobileAppRelease> findAllByRecordStatusNotOrderByCreatedAtDesc(RecordStatus status);

    Optional<MobileAppRelease> findByIdAndRecordStatusNot(UUID id, RecordStatus status);

    Optional<MobileAppRelease> findFirstByPublishedTrueAndRecordStatusNotOrderByPublishedAtDescCreatedAtDesc(
            RecordStatus status);

    List<MobileAppRelease> findAllByPublishedTrueAndRecordStatusNotOrderByPublishedAtDescCreatedAtDesc(
            RecordStatus status);
}

