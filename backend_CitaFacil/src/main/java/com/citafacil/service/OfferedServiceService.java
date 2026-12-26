package com.citafacil.service;

import com.citafacil.dto.offered_serviceDTO.OfferedServicePatchDTO;
import com.citafacil.entity.business.Business;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.entity.offered_service.OfferedService;
import com.citafacil.repository.AppointmentRepository;
import com.citafacil.repository.BusinessRepository;
import com.citafacil.repository.OfferedServiceRepository;
import com.citafacil.security.BusinessAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
public class OfferedServiceService {

    private static final int MAX_NAME = 100;
    private static final int MAX_DESCRIPTION = 255;
    private static final int MAX_MINUTES = 12 * 60;
    private static final BigDecimal MAX_PRICE = new BigDecimal("99999.99");

    private final OfferedServiceRepository offeredServiceRepository;
    private final BusinessRepository businessRepository;
    private final AppointmentRepository appointmentRepository;
    private final BusinessAccess businessAccess;

    public OfferedServiceService(OfferedServiceRepository offeredServiceRepository,
                                 BusinessRepository businessRepository,
                                 AppointmentRepository appointmentRepository,
                                 BusinessAccess businessAccess) {
        this.offeredServiceRepository = offeredServiceRepository;
        this.businessRepository = businessRepository;
        this.appointmentRepository = appointmentRepository;
        this.businessAccess = businessAccess;
    }


    private Business getBusiness(Long businessId) {
        return businessRepository.findById(businessId)
                .orElseThrow(() -> new IllegalArgumentException("Negocio no encontrado"));
    }

    private void validateOfferedService(OfferedService offeredService) {

        validateOfferedServiceWithoutBusiness(offeredService);

        if (offeredService.getBusiness() == null ||
                offeredService.getBusiness().getId() == null) {
            throw new IllegalArgumentException("El negocio es obligatorio");
        }
    }

    public void validateOfferedServiceWithoutBusiness(OfferedService offeredService) {

        if (offeredService == null) {
            throw new IllegalArgumentException("El servicio es obligatorio");
        }

        if (offeredService.getName() == null ||
                offeredService.getName().isBlank()) {
            throw new IllegalArgumentException("El nombre del servicio es obligatorio");
        }

        if (offeredService.getPrice() == null ||
                offeredService.getPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("El precio no puede ser negativo");
        }

        if (offeredService.getDurationMinutes() == null ||
                offeredService.getDurationMinutes() <= 0) {
            throw new IllegalArgumentException("La duración debe ser mayor que cero");
        }
        checkLimits(offeredService);
    }

    private void checkLimits(OfferedService service) {
        UserService.checkNoLinks(service.getName());
        if (service.getName().length() > MAX_NAME) {
            throw new IllegalArgumentException("El nombre del servicio es demasiado largo");
        }
        if (service.getDescription() != null && service.getDescription().length() > MAX_DESCRIPTION) {
            throw new IllegalArgumentException("La descripción no puede tener más de " + MAX_DESCRIPTION + " caracteres");
        }
        if (service.getDurationMinutes() != null && service.getDurationMinutes() > MAX_MINUTES) {
            throw new IllegalArgumentException("Un servicio no puede durar más de 12 horas");
        }
        if (service.getPrice().compareTo(MAX_PRICE) > 0) {
            throw new IllegalArgumentException("El precio es demasiado alto");
        }
    }

    @Transactional
    public OfferedService saveOfferedService(OfferedService offeredService) {
        validateOfferedService(offeredService);
        businessAccess.check(offeredService.getBusiness().getId());
        offeredService.setBusiness(getBusiness(offeredService.getBusiness().getId()));
        offeredService.setId(null);
        return offeredServiceRepository.save(offeredService);
    }

    public List<OfferedService> getAllOfferedServices() {
        return offeredServiceRepository.findByBusinessStatusAndActiveTrueOrderById(BusinessStatus.APPROVED);
    }

    public Optional<OfferedService> getOfferedServiceById(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("El ID es obligatorio");
        }
        OfferedService offeredService = offeredServiceRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("El ID del servicio no encontrado"));
        businessAccess.checkVisible(offeredService.getBusiness());
        return Optional.of(offeredService);
    }

    public List<OfferedService> getOfferedServicesByBusinessId(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("El ID es obligatorio");
        }
        businessAccess.checkVisible(getBusiness(id));
        return offeredServiceRepository.findByBusinessIdAndActiveTrueOrderById(id);
    }

    @Transactional
    public OfferedService updateOfferedService(Long id, OfferedService updateOfferedService) {

        if (id == null) {
            throw new IllegalArgumentException("El ID es obligatorio");
        }

        Optional<OfferedService> optionalOfferedService = offeredServiceRepository.findById(id);
        if (optionalOfferedService.isEmpty()) {
            throw new IllegalArgumentException("OfferedService con el id : " + id + " no encontrado");
        }

        validateOfferedServiceWithoutBusiness(updateOfferedService);
        OfferedService offeredService = optionalOfferedService.get();
        businessAccess.check(offeredService.getBusiness().getId());
        offeredService.setName(updateOfferedService.getName());
        offeredService.setPrice(updateOfferedService.getPrice());
        offeredService.setDescription(updateOfferedService.getDescription());
        offeredService.setDurationMinutes(updateOfferedService.getDurationMinutes());

        return offeredServiceRepository.save(offeredService);
    }

    @Transactional
    public OfferedService patchOfferedService(Long id, OfferedServicePatchDTO offeredServicePatchDTO) {
        if (id == null) {
            throw new IllegalArgumentException("El ID es obligatorio");
        }
        if (offeredServicePatchDTO == null) {
            throw new IllegalArgumentException("Los datos de Offered service son obligatorios");
        }

        OfferedService offeredService = offeredServiceRepository.findById(id).orElseThrow(() ->
                new IllegalArgumentException("Servicio no encontrado."));
        businessAccess.check(offeredService.getBusiness().getId());

        if (offeredServicePatchDTO.getName() != null) {
            if (offeredServicePatchDTO.getName().isBlank()){
                throw new IllegalArgumentException("El nombre no puede estar vacio");
            }
            offeredService.setName(offeredServicePatchDTO.getName());
        }
        if (offeredServicePatchDTO.getDescription() != null){
            offeredService.setDescription(offeredServicePatchDTO.getDescription());
        }
        if (offeredServicePatchDTO.getDurationMinutes() != null){
            if (offeredServicePatchDTO.getDurationMinutes() <= 0) {
                throw new IllegalArgumentException("La duración debe ser mayor que cero");
            }
            offeredService.setDurationMinutes(offeredServicePatchDTO.getDurationMinutes());
        }
        if (offeredServicePatchDTO.getPrice() != null){
            if (offeredServicePatchDTO.getPrice().compareTo(BigDecimal.ZERO) < 0){
                throw new IllegalArgumentException("El precio no puede ser negativo");
            }
            offeredService.setPrice(offeredServicePatchDTO.getPrice());
        }

        checkLimits(offeredService);
        return offeredServiceRepository.save(offeredService);
    }

    /** Deja de ofrecerse. Si tiene citas, la fila se queda para que ellas sepan qué servicio es. */
    @Transactional
    public void deleteOfferedService(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("El ID es obligatorio");
        }

        OfferedService offeredService = offeredServiceRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Servicio no encontrado"));

        businessAccess.check(offeredService.getBusiness().getId());

        if (appointmentRepository.existsByOfferedServiceId(id)) {
            offeredService.setActive(false);
        } else {
            offeredServiceRepository.delete(offeredService);
        }
    }
}
