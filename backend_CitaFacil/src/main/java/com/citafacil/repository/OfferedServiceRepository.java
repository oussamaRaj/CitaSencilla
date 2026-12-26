package com.citafacil.repository;

import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.entity.offered_service.OfferedService;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OfferedServiceRepository extends JpaRepository<OfferedService, Long> {

    List<OfferedService> findByBusinessIdAndActiveTrueOrderById(Long businessId);

    List<OfferedService> findByBusinessStatusAndActiveTrueOrderById(BusinessStatus status);
}
