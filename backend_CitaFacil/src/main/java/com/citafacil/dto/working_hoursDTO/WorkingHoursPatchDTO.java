package com.citafacil.dto.working_hoursDTO;


import java.time.DayOfWeek;
import java.time.LocalTime;

public class WorkingHoursPatchDTO {

    private DayOfWeek dayOfWeek;
    private LocalTime openTime;
    private LocalTime closeTime;

    public WorkingHoursPatchDTO() {
    }

    public DayOfWeek getDayOfWeek() {
        return dayOfWeek;
    }

    public void setDayOfWeek(DayOfWeek dayOfWeek) {
        this.dayOfWeek = dayOfWeek;
    }

    public LocalTime getOpenTime() {
        return openTime;
    }

    public void setOpenTime(LocalTime openTime) {
        this.openTime = openTime;
    }

    public LocalTime getCloseTime() {
        return closeTime;
    }

    public void setCloseTime(LocalTime closeTime) {
        this.closeTime = closeTime;
    }
}

