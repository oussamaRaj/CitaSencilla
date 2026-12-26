package com.citafacil.repository;

import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    // Lo que hace una misma persona a la vez va de uno en uno: si no, se saltaría los límites (citas, solicitudes)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> lockById(@Param("id") Long id);

    // Las cuentas eliminadas no tienen datos: no se cuentan ni se buscan
    @Query("select count(u) from User u where u.role = :role and u.email not like '%@eliminada.invalid'")
    long countActive(@Param("role") Role role);

    // phone vacío: no se busca por teléfono
    @Query("""
            select u from User u
            where u.email not like '%@eliminada.invalid'
              and (lower(u.name) like :text or lower(u.email) like :text or u.phone like :phone)
            order by u.id desc
            """)
    List<User> search(@Param("text") String text, @Param("phone") String phone, Limit limit);

    // Gasta un código de verificación. Devuelve 0 si ese código, o uno posterior, ya se había usado
    @Modifying
    @Query("""
            update User u set u.totpLastStep = :step
            where u.id = :id and (u.totpLastStep is null or u.totpLastStep < :step)
            """)
    int useTotpStep(@Param("id") Long id, @Param("step") Long step);
}
