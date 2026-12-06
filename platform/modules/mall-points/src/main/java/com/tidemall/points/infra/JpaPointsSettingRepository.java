package com.tidemall.points.infra;

import com.tidemall.points.domain.PointsSetting;
import com.tidemall.points.domain.PointsSettingRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface JpaPointsSettingRepository extends JpaRepository<PointsSetting, Integer>,
        PointsSettingRepository {

    @Override
    default Optional<PointsSetting> findSingleton() {
        return findById(PointsSetting.SINGLETON_ID);
    }

    @Override
    PointsSetting save(PointsSetting setting);
}
