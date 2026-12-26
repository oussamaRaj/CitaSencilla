package com.citafacil.service;

import com.citafacil.entity.appointment.AppointmentStatus;
import com.citafacil.entity.business.Business;
import com.citafacil.entity.professional.Professional;
import com.citafacil.repository.AppointmentRepository;
import com.citafacil.repository.BusinessRepository;
import com.citafacil.repository.ProfessionalRepository;
import com.citafacil.security.BusinessAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Equipo de un negocio. Un negocio sin profesionales atiende una cita a la vez;
 * con profesionales, una cita a la vez por cada uno.
 */
@Service
public class ProfessionalService {

    private static final int MAX_NAME_LENGTH = 100;

    private final ProfessionalRepository professionalRepository;
    private final BusinessRepository businessRepository;
    private final AppointmentRepository appointmentRepository;
    private final BusinessAccess businessAccess;

    public ProfessionalService(
            ProfessionalRepository professionalRepository,
            BusinessRepository businessRepository,
            AppointmentRepository appointmentRepository,
            BusinessAccess businessAccess) {
        this.professionalRepository = professionalRepository;
        this.businessRepository = businessRepository;
        this.appointmentRepository = appointmentRepository;
        this.businessAccess = businessAccess;
    }

    public List<Professional> getProfessionals(Long businessId) {
        businessAccess.checkVisible(findBusiness(businessId));
        return professionalRepository.findByBusinessIdAndActiveTrueOrderById(businessId);
    }

    @Transactional
    public Professional createProfessional(Long businessId, String name) {
        Business business = findBusiness(businessId);
        businessAccess.check(businessId);

        boolean isFirst = professionalRepository.findByBusinessIdAndActiveTrueOrderById(businessId).isEmpty();
        Professional professional = professionalRepository.save(new Professional(cleanName(name), business));

        // Las citas que ya había sin profesional pasan a ser del primero
        if (isFirst) {
            appointmentRepository.assignProfessional(businessId, professional);
        }
        return professional;
    }

    @Transactional
    public Professional renameProfessional(Long id, String name) {
        Professional professional = findAllowed(id);
        professional.setName(cleanName(name));
        return professionalRepository.save(professional);
    }

    @Transactional
    public void deactivateProfessional(Long id) {
        Professional professional = findAllowed(id);

        if (appointmentRepository.hasUpcoming(
                id, AppointmentStatus.CANCELLED, LocalDate.now(), LocalTime.now())) {
            throw new IllegalArgumentException(
                    "Este profesional tiene citas próximas. Cancélalas o espera a que pasen");
        }

        professional.setActive(false);
        professionalRepository.save(professional);
    }

    private String cleanName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("El nombre del profesional es obligatorio");
        }
        if (name.trim().length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("El nombre del profesional es demasiado largo");
        }
        UserService.checkNoLinks(name);
        return name.trim();
    }

    private Business findBusiness(Long businessId) {
        if (businessId == null) {
            throw new IllegalArgumentException("El negocio es obligatorio");
        }
        return businessRepository.findById(businessId)
                .orElseThrow(() -> new IllegalArgumentException("Negocio no encontrado"));
    }

    private Professional findAllowed(Long id) {
        return professionalRepository.findById(id)
                .filter(Professional::isActive)
                .filter(professional -> businessAccess.canManage(professional.getBusiness().getId()))
                .orElseThrow(() -> new IllegalArgumentException("Profesional no encontrado"));
    }
}
