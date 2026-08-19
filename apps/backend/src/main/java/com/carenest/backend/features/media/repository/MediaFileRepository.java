package com.carenest.backend.features.media.repository;

import com.carenest.backend.features.media.entity.MediaFile;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface MediaFileRepository extends JpaRepository<MediaFile, Long> {

    Optional<MediaFile> findByRelativePath(String relativePath);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM MediaFile m WHERE m.relativePath = :relativePath")
    Optional<MediaFile> findByRelativePathForUpdate(@Param("relativePath") String relativePath);
}
