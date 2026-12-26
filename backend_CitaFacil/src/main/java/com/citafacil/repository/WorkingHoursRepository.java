    package com.citafacil.repository;


    import com.citafacil.entity.business.BusinessStatus;
    import com.citafacil.entity.working_hours.WorkingHours;
    import org.springframework.data.jpa.repository.JpaRepository;

    import java.time.DayOfWeek;
    import java.util.List;

    public interface WorkingHoursRepository extends JpaRepository<WorkingHours, Long> {

        List<WorkingHours> findByBusinessId (Long businessId);

        List<WorkingHours> findByBusinessStatus(BusinessStatus status);

        // Puede haber varios tramos en un día: mañana y tarde
        List<WorkingHours> findByBusinessIdAndDayOfWeekOrderByOpenTime(
                Long businessId,
                DayOfWeek dayOfWeek
        );
    }
