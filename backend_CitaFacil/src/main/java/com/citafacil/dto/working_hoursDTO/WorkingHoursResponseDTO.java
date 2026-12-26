package com.citafacil.dto.working_hoursDTO;

import com.citafacil.entity.working_hours.WorkingHours;

import java.time.DayOfWeek;
import java.time.LocalTime;

/**
 * Datos públicos de un horario.
 */
public record WorkingHoursResponseDTO(
        Long id,
        DayOfWeek dayOfWeek,
        LocalTime openTime,
        LocalTime closeTime,
        Long businessId
) {

    public static WorkingHoursResponseDTO from(WorkingHours workingHours) {
        return new WorkingHoursResponseDTO(
                workingHours.getId(),
                workingHours.getDayOfWeek(),
                workingHours.getOpenTime(),
                workingHours.getCloseTime(),
                workingHours.getBusiness().getId()
        );
    }
}
