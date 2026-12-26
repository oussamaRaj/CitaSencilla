package com.citafacil.closed;

import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Vacaciones y festivos. Los ve quien va a reservar; los cambia el dueño del negocio. */
@RestController
@RequestMapping("/api/closed-periods")
public class ClosedPeriodController {

    public record ClosedPeriodDTO(Long id, LocalDate firstDay, LocalDate lastDay) {

        static ClosedPeriodDTO from(ClosedPeriod period) {
            return new ClosedPeriodDTO(period.getId(), period.getFirstDay(), period.getLastDay());
        }
    }

    public record ClosedPeriodRequest(LocalDate firstDay, LocalDate lastDay) {
    }

    private final ClosedPeriodService service;

    public ClosedPeriodController(ClosedPeriodService service) {
        this.service = service;
    }

    @GetMapping("/business/{businessId}")
    public List<ClosedPeriodDTO> upcoming(@PathVariable Long businessId) {
        return service.upcoming(businessId).stream().map(ClosedPeriodDTO::from).toList();
    }

    @PostMapping("/business/{businessId}")
    public ClosedPeriodDTO add(@PathVariable Long businessId, @RequestBody ClosedPeriodRequest request) {
        return ClosedPeriodDTO.from(service.add(businessId, request.firstDay(), request.lastDay()));
    }

    @DeleteMapping("/{id}")
    public void remove(@PathVariable Long id) {
        service.remove(id);
    }
}
