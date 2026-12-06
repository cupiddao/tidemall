package com.tidemall.common.security;

import com.tidemall.common.core.BizException;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@Aspect
public class RequireRoleAspect {

    @Before("@annotation(requireRole) || @within(requireRole)")
    public void check(JoinPoint joinPoint, RequireRole requireRole) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new BizException(SecurityErrorCode.TOKEN_INVALID, "authentication required");
        }
        Set<String> granted = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        if (requireRole.value().length == 0) {
            throw new BizException(SecurityErrorCode.ROLE_REQUIRED, "role is not configured");
        }
        boolean allowed = Arrays.stream(requireRole.value())
                .anyMatch(role -> granted.contains("ROLE_" + role));
        if (!allowed) {
            throw new BizException(SecurityErrorCode.ROLE_REQUIRED, "insufficient role");
        }
    }
}
