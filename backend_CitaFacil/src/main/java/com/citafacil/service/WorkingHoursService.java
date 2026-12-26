package com.citafacil.service;

import com.citafacil.dto.working_hoursDTO.WorkingHoursPatchDTO;
import com.citafacil.entity.business.Business;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.entity.working_hours.WorkingHours;
import com.citafacil.repository.BusinessRepository;
import com.citafacil.repository.WorkingHoursRepository;
import com.citafacil.security.BusinessAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class WorkingHoursService {

    private static final String OVERLAP = "Ese horario se solapa con otro del mismo día";

    private final WorkingHoursRepository workingHoursRepository;
    private final BusinessRepository businessRepository;
    private final BusinessAccess businessAccess;

    public WorkingHoursService(WorkingHoursRepository workingHoursRepository, BusinessRepository businessRepository, BusinessAccess businessAccess) {
        this.workingHoursRepository = workingHoursRepository;
        this.businessRepository = businessRepository;
        this.businessAccess = businessAccess;
    }

    private Business getBusiness(Long businessId) {
        return businessRepository.findById(businessId)
                .orElseThrow(() -> new IllegalArgumentException("Negocio no encontrado"));
    }

    private void validateWorkingHours(WorkingHours workingHours) {

        if (workingHours == null) {
            throw new IllegalArgumentException("El horario es obligatorio");
        }

        if (workingHours.getDayOfWeek() == null ||
                workingHours.getOpenTime() == null ||
                workingHours.getCloseTime() == null ||
                workingHours.getBusiness() == null ||
                workingHours.getBusiness().getId() == null) {

            throw new IllegalArgumentException("Faltan datos obligatorios");
        }

        if (!workingHours.getOpenTime().isBefore(workingHours.getCloseTime())) {
            throw new IllegalArgumentException("La hora de apertura debe ser anterior a la de cierre");
        }
    }

    // Un día puede tener varios tramos (mañana y tarde), pero no pueden pisarse
    private void checkNoOverlap(WorkingHours workingHours, Long id) {
        boolean overlaps = workingHoursRepository.findByBusinessIdAndDayOfWeekOrderByOpenTime(
                        workingHours.getBusiness().getId(), workingHours.getDayOfWeek()).stream()
                .filter(other -> !other.getId().equals(id))
                .anyMatch(other -> overlaps(other, workingHours));

        if (overlaps) {
            throw new IllegalArgumentException(OVERLAP);
        }
    }

    private boolean overlaps(WorkingHours a, WorkingHours b) {
        return a.getDayOfWeek() == b.getDayOfWeek()
                && a.getOpenTime().isBefore(b.getCloseTime())
                && a.getCloseTime().isAfter(b.getOpenTime());
    }

    @Transactional
    public WorkingHours saveWorkingHours(WorkingHours workingHours) {
        validateWorkingHours(workingHours);
        businessAccess.check(workingHours.getBusiness().getId());
        checkNoOverlap(workingHours, null);

        workingHours.setBusiness(
                getBusiness(workingHours.getBusiness().getId())
        );

        workingHours.setId(null);
        return workingHoursRepository.save(workingHours);
    }

    /**
     * Cambia de una vez el horario de toda la semana. Los días sin tramos quedan cerrados.
     * Si algún tramo no es válido, no se cambia nada.
     */
    @Transactional
    public List<WorkingHours> replaceWorkingHours(Long businessId, List<WorkingHoursPatchDTO> ranges) {
        if (businessId == null || ranges == null) {
            throw new IllegalArgumentException("Faltan datos obligatorios");
        }
        businessAccess.check(businessId);
        Business business = getBusiness(businessId);

        List<WorkingHours> week = new ArrayList<>();
        for (WorkingHoursPatchDTO range : ranges) {
            if (range == null) {
                throw new IllegalArgumentException("Faltan datos obligatorios");
            }
            WorkingHours workingHours = new WorkingHours(
                    range.getDayOfWeek(), range.getOpenTime(), range.getCloseTime(), business);

            validateWorkingHours(workingHours);
            if (week.stream().anyMatch(other -> overlaps(other, workingHours))) {
                throw new IllegalArgumentException(OVERLAP);
            }
            week.add(workingHours);
        }

        workingHoursRepository.deleteAll(workingHoursRepository.findByBusinessId(businessId));
        return workingHoursRepository.saveAll(week);
    }

    public List<WorkingHours> getAllWorkingHours() {
        return workingHoursRepository.findByBusinessStatus(BusinessStatus.APPROVED);
    }

    public Optional<WorkingHours> getWorkingHoursById(Long id) {
        if (id == null){
            throw new IllegalArgumentException("El ID es obligatorio");
        }
        WorkingHours workingHours = workingHoursRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("El ID del horario no encotrado"));
        businessAccess.checkVisible(workingHours.getBusiness());
        return Optional.of(workingHours);
    }

    public List<WorkingHours> getWorkingHoursByBusinessId(Long businessId) {
        if (businessId == null){
            throw new IllegalArgumentException("El ID es obligatorio");
        }
        businessAccess.checkVisible(getBusiness(businessId));
        return workingHoursRepository.findByBusinessId(businessId);
    }

    @Transactional
    public WorkingHours updateWorkingHours(Long id, WorkingHours updatedWorkingHours) {

        if (id == null){
            throw new IllegalArgumentException("El ID es obligatorio");
        }

        if (updatedWorkingHours == null) {
            throw new IllegalArgumentException("El horario actualizado es obligatorio");
        }

        Optional<WorkingHours> optionalWorkingHours =
                workingHoursRepository.findById(id);

        if (optionalWorkingHours.isEmpty()) {
            throw new IllegalArgumentException("Horario no encontrado");
        }

        WorkingHours workingHours = optionalWorkingHours.get();

        businessAccess.check(workingHours.getBusiness().getId());

        workingHours.setDayOfWeek(updatedWorkingHours.getDayOfWeek());
        workingHours.setOpenTime(updatedWorkingHours.getOpenTime());
        workingHours.setCloseTime(updatedWorkingHours.getCloseTime());

        validateWorkingHours(workingHours);
        checkNoOverlap(workingHours, id);

        return workingHoursRepository.save(workingHours);
    }


    @Transactional
    public WorkingHours patchWorkingHours(Long id, WorkingHoursPatchDTO dto) {

        if (id == null) {
            throw new IllegalArgumentException("El ID es obligatorio");
        }

        if (dto == null) {
            throw new IllegalArgumentException("Los datos del horario son obligatorios");
        }

        WorkingHours workingHours = workingHoursRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Horario no encontrado"));
        businessAccess.check(workingHours.getBusiness().getId());

        // Actualizar solamente los campos recibidos
        if (dto.getDayOfWeek() != null) {
            workingHours.setDayOfWeek(dto.getDayOfWeek());
        }

        if (dto.getOpenTime() != null) {
            workingHours.setOpenTime(dto.getOpenTime());
        }

        if (dto.getCloseTime() != null) {
            workingHours.setCloseTime(dto.getCloseTime());
        }

        // Validar el horario actualizado
        validateWorkingHours(workingHours);

        checkNoOverlap(workingHours, id);

        return workingHoursRepository.save(workingHours);
    }

    public void deleteWorkingHours(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("El ID es obligatorio");
        }

        WorkingHours workingHours = workingHoursRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("horario no encontrado"));

        businessAccess.check(workingHours.getBusiness().getId());

        workingHoursRepository.delete(workingHours);
    }


}
