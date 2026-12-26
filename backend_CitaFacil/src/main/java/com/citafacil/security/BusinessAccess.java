package com.citafacil.security;

import com.citafacil.entity.business.Business;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.repository.BusinessRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class BusinessAccess {

    private final BusinessRepository businessRepository;

    public BusinessAccess(BusinessRepository businessRepository) {
        this.businessRepository = businessRepository;
    }

    public Long currentUserId() {
        return Long.valueOf(auth().getName());
    }

    public boolean canManage(Long businessId) {
        return isAdmin() || businessRepository.existsByIdAndOwnerId(businessId, currentUserId());
    }

    public void check(Long businessId) {
        if (!canManage(businessId)) {
            throw new IllegalArgumentException("Negocio no encontrado");
        }
    }

    // Un negocio sin aprobar solo lo ven su dueño y el administrador
    public void checkVisible(Business business) {
        if (business.getStatus() != BusinessStatus.APPROVED && !canManage(business.getId())) {
            throw new IllegalArgumentException("Negocio no encontrado");
        }
    }

    public boolean isAdmin() {
        return auth().getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private Authentication auth() {
        return SecurityContextHolder.getContext().getAuthentication();
    }
}