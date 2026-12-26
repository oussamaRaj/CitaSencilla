package com.citafacil.repository;

import com.citafacil.entity.professional.Professional;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProfessionalRepository extends JpaRepository<Professional, Long> {

    List<Professional> findByBusinessIdAndActiveTrueOrderById(Long businessId);
}
