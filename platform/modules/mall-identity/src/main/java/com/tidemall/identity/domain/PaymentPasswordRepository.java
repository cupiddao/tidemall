package com.tidemall.identity.domain;

import java.util.Optional;
import java.util.UUID;

public interface PaymentPasswordRepository {

    Optional<PaymentPassword> findById(UUID userId);

    Optional<PaymentPassword> findByIdForUpdate(UUID userId);

    PaymentPassword save(PaymentPassword paymentPassword);
}
