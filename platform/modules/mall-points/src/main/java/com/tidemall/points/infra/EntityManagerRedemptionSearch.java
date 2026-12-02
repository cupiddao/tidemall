package com.tidemall.points.infra;

import com.tidemall.points.domain.PointsRedemption;
import com.tidemall.points.domain.PointsRedemptionSearchRepository;
import com.tidemall.points.domain.RedemptionQuery;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Repository
public class EntityManagerRedemptionSearch implements PointsRedemptionSearchRepository {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<PointsRedemption> search(RedemptionQuery query, Pageable pageable) {
        StringBuilder jpql = new StringBuilder("select r from PointsRedemption r where 1 = 1");
        Map<String, Object> parameters = new LinkedHashMap<>();
        if (query.productId() != null) {
            jpql.append(" and r.productId = :productId");
            parameters.put("productId", query.productId());
        }
        if (query.status() != null) {
            jpql.append(" and r.status = :status");
            parameters.put("status", query.status());
        }
        if (query.createdFrom() != null) {
            jpql.append(" and r.createdAt >= :createdFrom");
            parameters.put("createdFrom", query.createdFrom());
        }
        if (query.createdTo() != null) {
            jpql.append(" and r.createdAt <= :createdTo");
            parameters.put("createdTo", query.createdTo());
        }
        if (query.userIds() != null && !query.userIds().isEmpty()) {
            jpql.append(" and r.userId in :userIds");
            parameters.put("userIds", query.userIds());
        }
        String fromAndWhere = jpql.toString();

        TypedQuery<PointsRedemption> contentQuery = entityManager.createQuery(
                fromAndWhere + " order by r.createdAt desc", PointsRedemption.class);
        parameters.forEach(contentQuery::setParameter);
        contentQuery.setFirstResult((int) pageable.getOffset());
        contentQuery.setMaxResults(pageable.getPageSize());
        List<PointsRedemption> content = contentQuery.getResultList();

        TypedQuery<Long> countQuery = entityManager.createQuery(
                fromAndWhere.replace("select r from PointsRedemption r",
                        "select count(r) from PointsRedemption r"), Long.class);
        parameters.forEach(countQuery::setParameter);
        long total = countQuery.getSingleResult();
        return new PageImpl<>(content, pageable, total);
    }
}
