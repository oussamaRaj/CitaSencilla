package com.citafacil.controller;

import com.citafacil.dto.working_hoursDTO.WorkingHoursPatchDTO;
import com.citafacil.dto.working_hoursDTO.WorkingHoursResponseDTO;
import com.citafacil.entity.working_hours.WorkingHours;
import com.citafacil.service.WorkingHoursService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/working_hours")
public class WorkingHoursController {

    private final WorkingHoursService workingHoursService;

    public WorkingHoursController(WorkingHoursService workingHoursService) {
        this.workingHoursService = workingHoursService;
    }

    @GetMapping
    public List<WorkingHoursResponseDTO> getAllWorkingHours(){
        return workingHoursService.getAllWorkingHours().stream()
                .map(WorkingHoursResponseDTO::from)
                .toList();
    }

    @GetMapping("/{id}")
    public Optional<WorkingHoursResponseDTO> getWorkingHoursById(@PathVariable Long id){
        return workingHoursService.getWorkingHoursById(id)
                .map(WorkingHoursResponseDTO::from);
    }

    @GetMapping("/business/{businessId}")
    public List<WorkingHoursResponseDTO> getWorkingHoursByBusinessId(@PathVariable Long businessId){
        return workingHoursService.getWorkingHoursByBusinessId(businessId).stream()
                .map(WorkingHoursResponseDTO::from)
                .toList();
    }

    @PostMapping
    public WorkingHoursResponseDTO createWorkingHours(@RequestBody WorkingHours workingHours){
        return WorkingHoursResponseDTO.from(workingHoursService.saveWorkingHours(workingHours));
    }

    // Cambia el horario de toda la semana
    @PutMapping("/business/{businessId}")
    public List<WorkingHoursResponseDTO> replaceWorkingHours(@PathVariable Long businessId,
                                                             @RequestBody List<WorkingHoursPatchDTO> ranges){
        return workingHoursService.replaceWorkingHours(businessId, ranges).stream()
                .map(WorkingHoursResponseDTO::from)
                .toList();
    }

    @PutMapping("/{id}")
    public WorkingHoursResponseDTO updateWorkingHours(@PathVariable Long id,
                                            @RequestBody WorkingHours workingHours){
        return WorkingHoursResponseDTO.from(workingHoursService.updateWorkingHours(id, workingHours));
    }

    @PatchMapping("/{id}")
    public WorkingHoursResponseDTO patchWorkingHours(@PathVariable Long id,
                                          @RequestBody WorkingHoursPatchDTO workingHoursDTO){
        return WorkingHoursResponseDTO.from(workingHoursService.patchWorkingHours(id, workingHoursDTO));
    }

    @DeleteMapping("/{id}")
    public void deleteWorkingHours(@PathVariable Long id){
        workingHoursService.deleteWorkingHours(id);
    }
}
