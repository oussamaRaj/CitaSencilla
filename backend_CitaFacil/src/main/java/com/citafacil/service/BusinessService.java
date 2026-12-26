package com.citafacil.service;

import com.citafacil.dto.businessDTO.BusinessPatchDTO;
import com.citafacil.entity.business.BillingState;
import com.citafacil.entity.business.Business;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import com.citafacil.notice.DecisionNotice;
import com.citafacil.repository.BusinessRepository;
import com.citafacil.repository.UserRepository;
import com.citafacil.security.BusinessAccess;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Collator;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class BusinessService {

    public static final int TRIAL_MONTHS = 1;
    private static final int MAX_TEXT = 255;

    private final BusinessRepository businessRepository;
    private final UserRepository userRepository;
    private final BusinessAccess businessAccess;
    private final ApplicationEventPublisher events;
    private final boolean payments;

    public BusinessService(BusinessRepository businessRepository,
                           UserRepository userRepository,
                           BusinessAccess businessAccess,
                           ApplicationEventPublisher events,
                           @Value("${app.payments}") boolean payments) {
        this.businessRepository = businessRepository;
        this.userRepository = userRepository;
        this.businessAccess = businessAccess;
        this.events = events;
        this.payments = payments;
    }

    @Transactional
    public Business saveBusiness(Business business) {


        if (business == null) {
            throw new IllegalArgumentException("Los datos del negocio son obligatorios");
        }

        business.setName(cleanName(business.getName()));
        business.setDescription(cleanText(business.getDescription(), "La descripción"));
        business.setAddress(cleanLine(business.getAddress(), "La dirección"));
        business.setPhone(cleanPhone(business.getPhone()));

        if (business.getType() == null) {
            throw new IllegalArgumentException("El tipo de negocio es obligatorio");
        }

        // El propietario es el usuario del token; solo ADMIN puede indicar otro
        Long ownerId = businessAccess.currentUserId();
        if (businessAccess.isAdmin()
                && business.getOwner() != null
                && business.getOwner().getId() != null) {
            ownerId = business.getOwner().getId();
        }

        User owner = userRepository.lockById(ownerId)
                .orElseThrow(() -> new IllegalArgumentException("Propietario no encontrado"));

        business.setId(null);
        business.setOwner(owner);

        if (businessAccess.isAdmin()) {
            approve(business, owner);
        } else {
            if (businessRepository.existsByOwnerIdAndStatus(ownerId, BusinessStatus.PENDING)) {
                throw new IllegalArgumentException("Ya tienes una solicitud pendiente de revisión");
            }
            business.setStatus(BusinessStatus.PENDING);
        }

        return businessRepository.save(business);
    }

    private String cleanName(String name) {
        String clean = cleanLine(name, "El nombre");
        if (clean == null || clean.isEmpty()) {
            throw new IllegalArgumentException("El nombre del negocio es obligatorio");
        }
        UserService.checkNoLinks(clean);
        return clean;
    }

    // Se guarda como lo escribe el dueño, porque así lo leen los clientes: 912 345 678
    private String cleanPhone(String phone) {
        String clean = cleanLine(phone, "El teléfono");
        if (clean != null && !clean.isEmpty() && !clean.replaceAll("[\\s().-]", "").matches("\\+?\\d{9,15}")) {
            throw new IllegalArgumentException("El teléfono no es válido");
        }
        return clean;
    }

    private String cleanLine(String text, String field) {
        return text == null ? null : cleanText(text.replaceAll("\\s+", " "), field);
    }

    private String cleanText(String text, String field) {
        String clean = text == null ? null : text.strip();
        if (clean != null && clean.length() > MAX_TEXT) {
            throw new IllegalArgumentException(field + " no puede tener más de " + MAX_TEXT + " caracteres");
        }
        return clean;
    }

    // Aprobar un negocio convierte a su propietario en BUSINESS_OWNER
    private void approve(Business business, User owner) {
        business.setStatus(BusinessStatus.APPROVED);
        business.setStatusReason(null);

        // El mes gratis empieza con la primera aprobación y no se repite
        if (payments && business.getTrialEndsOn() == null) {
            business.setTrialEndsOn(LocalDate.now().plusMonths(TRIAL_MONTHS));
        }

        if (owner.getRole() == Role.CLIENTE) {
            owner.setRole(Role.BUSINESS_OWNER);
        }
    }

    /**
     * Listado público: solo negocios aprobados y con la suscripción al día.
     * Sale por orden alfabético. Lo dicen las condiciones: si cambia aquí, hay que cambiarlo allí.
     */
    public List<Business> getAllBusinesses() {
        LocalDate today = LocalDate.now();
        return businessRepository.findByStatus(BusinessStatus.APPROVED).stream()
                .filter(business -> business.acceptsBookings(today))
                .sorted(Comparator.comparing(Business::getName, Collator.getInstance(Locale.of("es"))))
                .toList();
    }

    // Solo la ven el dueño y el administrador
    public Business getBusinessWithSubscription(Long id) {
        businessAccess.check(id);
        return findBusiness(id);
    }

    // Negocios del usuario autenticado, en cualquier estado
    public List<Business> getMyBusinesses() {
        return businessRepository.findByOwnerId(businessAccess.currentUserId());
    }

    // Solo ADMIN (protegido en SecurityConfig: /api/admin/**)
    public List<Business> getBusinessesForAdmin(BusinessStatus status) {
        return status == null
                ? businessRepository.findAll()
                : businessRepository.findByStatus(status);
    }

    @Transactional
    public Business approveBusiness(Long id) {
        Business business = findBusiness(id);

        if (business.getStatus() == BusinessStatus.APPROVED) {
            throw new IllegalArgumentException("El negocio ya está aprobado");
        }

        DecisionNotice.Kind kind = business.getStatus() == BusinessStatus.SUSPENDED
                ? DecisionNotice.Kind.REPUBLISHED
                : DecisionNotice.Kind.PUBLISHED;
        approve(business, business.getOwner());
        notifyOwner(business, kind);
        return businessRepository.save(business);
    }

    @Transactional
    public Business rejectBusiness(Long id, String reason) {
        return close(id, reason, BusinessStatus.PENDING, BusinessStatus.REJECTED, DecisionNotice.Kind.REJECTED,
                "Solo se puede rechazar un negocio pendiente");
    }

    @Transactional
    public Business suspendBusiness(Long id, String reason) {
        return close(id, reason, BusinessStatus.APPROVED, BusinessStatus.SUSPENDED, DecisionNotice.Kind.SUSPENDED,
                "Solo se puede suspender un negocio aprobado");
    }

    private Business close(Long id, String reason, BusinessStatus from, BusinessStatus to,
                           DecisionNotice.Kind kind, String error) {
        Business business = findBusiness(id);

        if (business.getStatus() != from) {
            throw new IllegalArgumentException(error);
        }

        business.setStatus(to);
        business.setStatusReason(DecisionNotice.cleanReason(reason));
        notifyOwner(business, kind);
        return businessRepository.save(business);
    }

    private void notifyOwner(Business business, DecisionNotice.Kind kind) {
        events.publishEvent(new DecisionNotice(
                kind, business.getOwner().getEmail(), business.getName(), business.getStatusReason()));
    }

    private Business findBusiness(Long id) {
        return businessRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Negocio no encontrado"));
    }

    public Optional<Business> getBusinessById(Long id) {

        if (id == null) {
            throw new IllegalArgumentException("El ID del negocio es obligatorio");
        }

        Business business = findBusiness(id);
        businessAccess.checkVisible(business);
        return Optional.of(business);
    }

    /**
     *
     * @param id
     * @return
     */
    public List<Business> getByOwnerId(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("El ID del propietario es obligatorio.");
        }
        if (!userRepository.existsById(id)) {
            throw new IllegalArgumentException("El owner con el ID :" + id + " No existe!");
        }

        return businessRepository.findByOwnerId(id);
    }

    @Transactional
    public Business updateBusiness(Long id, Business updateBusiness) {

        if (id == null) {
            throw new IllegalArgumentException("El ID del negocio es obligatorio");
        }
        businessAccess.check(id);

        if (updateBusiness == null) {
            throw new IllegalArgumentException("Los datos del negocio son obligatorios");
        }


        Business business = businessRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Negocio con el ID: " + id + " no encontrado"));

        business.setName(cleanName(updateBusiness.getName()));
        business.setAddress(cleanLine(updateBusiness.getAddress(), "La dirección"));
        business.setDescription(cleanText(updateBusiness.getDescription(), "La descripción"));
        business.setPhone(cleanPhone(updateBusiness.getPhone()));
        if (updateBusiness.getType() != null) {
            business.setType(updateBusiness.getType());
        }


        return businessRepository.save(business);
    }

    @Transactional
    public Business patchBusiness(Long id, BusinessPatchDTO updatedBusiness) {

        if (id == null) {
            throw new IllegalArgumentException("El ID del negocio es obligatorio");
        }
        businessAccess.check(id);

        if (updatedBusiness == null) {
            throw new IllegalArgumentException("Los datos del negocio son obligatorios");
        }

        Business business = businessRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Negocio no encontrado"));

        if (updatedBusiness.getName() != null) {
            business.setName(cleanName(updatedBusiness.getName()));
        }

        if (updatedBusiness.getType() != null) {
            business.setType(updatedBusiness.getType());
        }

        if (updatedBusiness.getDescription() != null) {
            business.setDescription(cleanText(updatedBusiness.getDescription(), "La descripción"));
        }

        if (updatedBusiness.getAddress() != null) {
            business.setAddress(cleanLine(updatedBusiness.getAddress(), "La dirección"));
        }

        if (updatedBusiness.getPhone() != null) {
            business.setPhone(cleanPhone(updatedBusiness.getPhone()));
        }

        return businessRepository.save(business);
    }


    public void deleteBusiness(Long id) {

        if (id == null) {
            throw new IllegalArgumentException("El ID del negocio es obligatorio");
        }
        businessAccess.check(id);

        BillingState billing = findBusiness(id).getBillingState();
        if (billing == BillingState.RENEWING || billing == BillingState.PAST_DUE) {
            throw new IllegalArgumentException("Date de baja de la suscripción antes de eliminar el negocio");
        }
        businessRepository.deleteById(id);
    }
}
