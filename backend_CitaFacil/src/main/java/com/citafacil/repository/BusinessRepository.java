package com.citafacil.repository;

import com.citafacil.entity.business.Business;
import com.citafacil.entity.business.BusinessStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BusinessRepository extends JpaRepository<Business, Long> {

    // Con su dueño en la misma consulta
    @Override
    @EntityGraph(attributePaths = "owner")
    List<Business> findAll();

    List<Business> findByOwnerId(Long ownerId);
    boolean existsByIdAndOwnerId(Long id, Long ownerId);

    @EntityGraph(attributePaths = "owner")
    List<Business> findByStatus(BusinessStatus status);

    List<Business> findByStripeCustomerIdIsNotNull();

    boolean existsByOwnerIdAndStatus(Long ownerId, BusinessStatus status);
}
