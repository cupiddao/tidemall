package com.tidemall.points.domain;

import java.util.Optional;

public interface PointsSettingRepository {

    Optional<PointsSetting> findSingleton();

    PointsSetting save(PointsSetting setting);
}
