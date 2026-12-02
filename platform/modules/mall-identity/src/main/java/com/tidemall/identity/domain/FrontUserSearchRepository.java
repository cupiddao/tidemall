package com.tidemall.identity.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * 前端账号检索（排除平台后台角色）。infra 用动态 JPQL 实现，避免 null 参数类型推断问题。
 */
public interface FrontUserSearchRepository {

    Page<AppUser> search(String keyword, String status, Pageable pageable);
}
