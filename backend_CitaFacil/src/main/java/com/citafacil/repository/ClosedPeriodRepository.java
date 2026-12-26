package com.citafacil.repository;

import com.citafacil.closed.ClosedPeriod;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface ClosedPeriodRepository extends JpaRepository<ClosedPeriod, Long> {

    // Los que no han terminado, por orden
    List<ClosedPeriod> findByBusinessIdAndLastDayGreaterThanEqualOrderByFirstDay(Long businessId, LocalDate today);

    @Query("""
            select count(p) > 0 from ClosedPeriod p
            where p.business.id = :businessId and :date between p.firstDay and p.lastDay
            """)
    boolean isClosed(@Param("businessId") Long businessId, @Param("date") LocalDate date);
}
