package com.tidemall.points.infra;

import com.tidemall.points.domain.PointsAccount;
import com.tidemall.points.domain.PointsAccountRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaPointsAccountRepository extends JpaRepository<PointsAccount, UUID>, PointsAccountRepository {

    @Override
    Optional<PointsAccount> findById(UUID userId);

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from PointsAccount a where a.userId = :userId")
    Optional<PointsAccount> findByIdForUpdate(@Param("userId") UUID userId);

    @Override
    @Modifying
    @Query(value = "insert into points.account (user_id) values (:userId) on conflict (user_id) do nothing",
            nativeQuery = true)
    void ensureExists(@Param("userId") UUID userId);

    @Override
    PointsAccount save(PointsAccount account);
}
