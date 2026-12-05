package com.tidemall.points.infra;

import com.tidemall.points.domain.GrantSearchRepository;
import com.tidemall.points.domain.PointsLedger;
import com.tidemall.points.domain.PointsLedgerType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public class EntityManagerGrantSearch implements GrantSearchRepository {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<PointsLedger> search(List<UUID> userIds, Instant createdFrom, Instant createdTo,
                                     Pageable pageable) {
        StringBuilder jpql = new StringBuilder("select l from PointsLedger l where l.type = :type");
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("type", PointsLedgerType.GRANT);
        if (userIds != null && !userIds.isEmpty()) {
            jpql.append(" and l.userId in :userIds");
            parameters.put("userIds", userIds);
        }
        if (createdFrom != null) {
            jpql.append(" and l.createdAt >= :createdFrom");
            parameters.put("createdFrom", createdFrom);
        }
        if (createdTo != null) {
            jpql.append(" and l.createdAt <= :createdTo");
            parameters.put("createdTo", createdTo);
        }
        String queryString = jpql.toString();

        TypedQuery<PointsLedger> contentQuery = entityManager.createQuery(
                queryString + " order by l.createdAt desc", PointsLedger.class);
        parameters.forEach(contentQuery::setParameter);
        contentQuery.setFirstResult((int) pageable.getOffset());
        contentQuery.setMaxResults(pageable.getPageSize());
        List<PointsLedger> content = contentQuery.getResultList();

        TypedQuery<Long> countQuery = entityManager.createQuery(
                queryString.replace("select l from PointsLedger l", "select count(l) from PointsLedger l"),
                Long.class);
        parameters.forEach(countQuery::setParameter);
        long total = countQuery.getSingleResult();
        return new PageImpl<>(content, pageable, total);
    }
}
