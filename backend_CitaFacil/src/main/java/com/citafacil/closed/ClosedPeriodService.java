package com.citafacil.closed;

import com.citafacil.entity.business.Business;
import com.citafacil.repository.BusinessRepository;
import com.citafacil.repository.ClosedPeriodRepository;
import com.citafacil.security.BusinessAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Vacaciones y festivos de un negocio. Esos días no se puede reservar.
 * Las citas que ya había no se cancelan solas: el panel se las enseña al dueño para que decida.
 */
@Service
public class ClosedPeriodService {

    private static final int MAX_YEARS_AHEAD = 2;
    private static final int MAX_PERIODS = 60;

    private final ClosedPeriodRepository periods;
    private final BusinessRepository businesses;
    private final BusinessAccess access;

    public ClosedPeriodService(ClosedPeriodRepository periods, BusinessRepository businesses, BusinessAccess access) {
        this.periods = periods;
        this.businesses = businesses;
        this.access = access;
    }

    public List<ClosedPeriod> upcoming(Long businessId) {
        access.checkVisible(findBusiness(businessId));
        return periods.findByBusinessIdAndLastDayGreaterThanEqualOrderByFirstDay(businessId, LocalDate.now());
    }

    // Sin último día, se cierra solo el primero
    @Transactional
    public ClosedPeriod add(Long businessId, LocalDate firstDay, LocalDate lastDay) {
        access.check(businessId);
        Business business = findBusiness(businessId);
        LocalDate today = LocalDate.now();

        if (firstDay == null) {
            throw new IllegalArgumentException("Elige el día que cierras");
        }
        LocalDate last = lastDay == null ? firstDay : lastDay;
        if (last.isBefore(firstDay)) {
            throw new IllegalArgumentException("El último día no puede ser anterior al primero");
        }
        if (firstDay.isBefore(today)) {
            throw new IllegalArgumentException("Elige un día a partir de hoy");
        }
        if (last.isAfter(today.plusYears(MAX_YEARS_AHEAD))) {
            throw new IllegalArgumentException("Esa fecha está demasiado lejos. Revisa el año");
        }

        List<ClosedPeriod> existing = periods
                .findByBusinessIdAndLastDayGreaterThanEqualOrderByFirstDay(businessId, today);
        if (existing.stream().anyMatch(p -> !p.getFirstDay().isAfter(last) && !p.getLastDay().isBefore(firstDay))) {
            throw new IllegalArgumentException("Alguno de esos días ya está cerrado");
        }
        if (existing.size() >= MAX_PERIODS) {
            throw new IllegalArgumentException("Tienes demasiados cierres apuntados. Quita alguno que ya no haga falta");
        }
        return periods.save(new ClosedPeriod(business, firstDay, last));
    }

    @Transactional
    public void remove(Long id) {
        ClosedPeriod period = periods.findById(id)
                .filter(found -> access.canManage(found.getBusiness().getId()))
                .orElseThrow(() -> new IllegalArgumentException("Ese cierre ya no existe"));
        periods.delete(period);
    }

    private Business findBusiness(Long businessId) {
        return businesses.findById(businessId)
                .orElseThrow(() -> new IllegalArgumentException("Negocio no encontrado"));
    }
}
