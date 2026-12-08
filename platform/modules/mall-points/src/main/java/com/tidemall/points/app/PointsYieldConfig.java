package com.tidemall.points.app;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(PointsYieldProperties.class)
class PointsYieldConfig {
}
