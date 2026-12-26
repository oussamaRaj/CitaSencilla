package com.citafacil.support;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface SupportMessageRepository extends JpaRepository<SupportMessage, Long> {

    List<SupportMessage> findTop100ByResolvedOrderByIdDesc(boolean resolved);

    long countByResolvedFalse();

    void deleteByUserId(Long userId);

    @Modifying
    @Query("delete from SupportMessage m where m.createdAt < :limit")
    int deleteOlderThan(@Param("limit") Instant limit);
}
