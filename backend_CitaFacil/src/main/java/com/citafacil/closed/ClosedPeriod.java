package com.citafacil.closed;

import com.citafacil.entity.business.Business;
import jakarta.persistence.*;

import java.time.LocalDate;

/** Días seguidos en los que un negocio no abre: vacaciones o un festivo. Los dos extremos están incluidos. */
@Entity
@Table(name = "closed_periods")
public class ClosedPeriod {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "business_id", nullable = false)
    private Business business;

    @Column(name = "first_day", nullable = false)
    private LocalDate firstDay;

    @Column(name = "last_day", nullable = false)
    private LocalDate lastDay;

    protected ClosedPeriod() {
    }

    public ClosedPeriod(Business business, LocalDate firstDay, LocalDate lastDay) {
        this.business = business;
        this.firstDay = firstDay;
        this.lastDay = lastDay;
    }

    public Long getId() {
        return id;
    }

    public Business getBusiness() {
        return business;
    }

    public LocalDate getFirstDay() {
        return firstDay;
    }

    public LocalDate getLastDay() {
        return lastDay;
    }
}
