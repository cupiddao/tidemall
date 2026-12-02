package com.tidemall.identity.infra;

import com.tidemall.identity.domain.AppUser;
import com.tidemall.identity.domain.FrontUserSearchRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Repository
public class EntityManagerFrontUserSearch implements FrontUserSearchRepository {

    private static final List<String> ADMIN_ROLES =
            List.of("PLATFORM_ADMIN", "PLATFORM_FINANCE", "PLATFORM_SUPPORT");

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<AppUser> search(String keyword, String status, Pageable pageable) {
        StringBuilder jpql = new StringBuilder("select u from AppUser u where not exists ("
                + "select 1 from u.roles role where role in :adminRoles)");
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("adminRoles", ADMIN_ROLES);
        if (keyword != null && !keyword.isBlank()) {
            jpql.append(" and (lower(coalesce(u.primaryWallet, '')) like :keyword")
                    .append(" or lower(coalesce(u.nickname, '')) like :keyword")
                    .append(" or u.id in (select c.userId from Credential c where c.loginName like :keyword))");
            parameters.put("keyword", "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%");
        }
        if (status != null && !status.isBlank()) {
            jpql.append(" and u.status = :status");
            parameters.put("status", status.trim().toUpperCase(Locale.ROOT));
        }
        String queryString = jpql.toString();

        TypedQuery<AppUser> contentQuery = entityManager.createQuery(
                queryString + " order by u.createdAt desc", AppUser.class);
        parameters.forEach(contentQuery::setParameter);
        contentQuery.setFirstResult((int) pageable.getOffset());
        contentQuery.setMaxResults(pageable.getPageSize());
        List<AppUser> content = contentQuery.getResultList();

        TypedQuery<Long> countQuery = entityManager.createQuery(
                queryString.replace("select u from AppUser u", "select count(u) from AppUser u"), Long.class);
        parameters.forEach(countQuery::setParameter);
        long total = countQuery.getSingleResult();
        return new PageImpl<>(content, pageable, total);
    }
}
