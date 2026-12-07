package com.ticketing.event.infrastructure;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.springframework.stereotype.Repository;

/**
 * Finds the ids of one page of upcoming events matching optional filters, plus the total count.
 * The caller loads the events themselves in bulk (the Stage 2 list path).
 *
 * <p>SQL is built from the filters that are present, so each combination is a plain query the
 * planner sees as it is. Every order ends with {@code e.id}: events with the same start time keep a
 * stable order across pages.
 *
 * <p>Popularity reads the {@code booking} table directly in SQL. That table belongs to the booking
 * module; this read-only join is a deliberate read-model shortcut (one database, one query), not a
 * code dependency. It is computed on every request, the simplest correct version (S3-D3).
 */
@Repository
public class EventSearchRepository {

    public record IdPage(List<Long> ids, long total) {
    }

    private final EntityManager entityManager;

    EventSearchRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public IdPage search(String city, LocalDate from, LocalDate to, Long categoryId, boolean byPopularity,
                         Instant now, Instant popularitySince, int page, int size) {
        Map<String, Object> parameters = new LinkedHashMap<>();
        StringBuilder where = new StringBuilder(" where e.starts_at > :now");
        parameters.put("now", now);
        if (city != null) {
            where.append(" and lower(v.city) = lower(:city)");   // "leeds" finds "Leeds"
            parameters.put("city", city);
        }
        if (from != null) {
            where.append(" and e.starts_at >= :fromStart");
            parameters.put("fromStart", from.atStartOfDay().toInstant(ZoneOffset.UTC));
        }
        if (to != null) {
            where.append(" and e.starts_at < :toEnd");
            parameters.put("toEnd", to.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC));
        }
        if (categoryId != null) {
            where.append(" and e.category_id = :categoryId");
            parameters.put("categoryId", categoryId);
        }
        String tables = " from event e join venue v on v.id = e.venue_id";

        String select;
        if (byPopularity) {
            select = "select e.id" + tables
                    + " left join (select b.event_id, sum(b.quantity) as sold from booking b"
                    + " where b.created_at >= :since group by b.event_id) p on p.event_id = e.id"
                    + where + " order by coalesce(p.sold, 0) desc, e.starts_at, e.id";
        } else {
            select = "select e.id" + tables + where + " order by e.starts_at, e.id";
        }
        Query pageQuery = entityManager.createNativeQuery(select + " limit :limit offset :offset", Long.class);
        parameters.forEach(pageQuery::setParameter);
        if (byPopularity) {
            pageQuery.setParameter("since", popularitySince);
        }
        pageQuery.setParameter("limit", size);
        pageQuery.setParameter("offset", (long) page * size);
        @SuppressWarnings("unchecked")
        List<Long> ids = pageQuery.getResultList();

        Query countQuery = entityManager.createNativeQuery("select count(*)" + tables + where, Long.class);
        parameters.forEach(countQuery::setParameter);
        long total = (Long) countQuery.getSingleResult();
        return new IdPage(ids, total);
    }
}
