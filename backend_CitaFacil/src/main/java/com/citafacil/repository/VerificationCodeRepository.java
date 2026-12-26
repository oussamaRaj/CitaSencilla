package com.citafacil.repository;

import com.citafacil.entity.verification_code.CodePurpose;
import com.citafacil.entity.verification_code.VerificationCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface VerificationCodeRepository extends JpaRepository<VerificationCode, Long> {

    Optional<VerificationCode> findByUserIdAndPurpose(Long userId, CodePurpose purpose);

    // Cuenta un intento. Devuelve 0 si ya no quedan, aunque lleguen varios a la vez
    @Modifying
    @Query("""
            update VerificationCode c set c.attempts = c.attempts + 1
            where c.id = :id and c.attempts < :max
            """)
    int useAttempt(@Param("id") Long id, @Param("max") int max);

    // Gasta el código. Devuelve 0 si otra petición lo ha gastado antes
    @Modifying
    @Query("delete from VerificationCode c where c.id = :id and c.codeHash = :codeHash")
    int consume(@Param("id") Long id, @Param("codeHash") String codeHash);

    void deleteByUserId(Long userId);
}
