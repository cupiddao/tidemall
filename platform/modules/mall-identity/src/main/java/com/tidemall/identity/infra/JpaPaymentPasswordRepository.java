package com.tidemall.identity.infra;

import com.tidemall.identity.domain.PaymentPassword;
import com.tidemall.identity.domain.PaymentPasswordRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaPaymentPasswordRepository extends JpaRepository<PaymentPassword, UUID>,
        PaymentPasswordRepository {

    @Override
    Optional<PaymentPassword> findById(UUID userId);

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaymentPassword p where p.userId = :userId")
    Optional<PaymentPassword> findByIdForUpdate(@Param("userId") UUID userId);

    @Override
    PaymentPassword save(PaymentPassword paymentPassword);
}
