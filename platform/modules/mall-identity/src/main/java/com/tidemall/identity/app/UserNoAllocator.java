package com.tidemall.identity.app;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 从数据库序列分配对外用户 ID（起始 20000）。 */
@Component
public class UserNoAllocator {

    private final JdbcTemplate jdbc;

    public UserNoAllocator(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public long next() {
        Long value = jdbc.queryForObject("select nextval('identity.app_user_no_seq')", Long.class);
        if (value == null) {
            throw new IllegalStateException("identity.app_user_no_seq returned null");
        }
        return value;
    }
}
