package com.hotel.system.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CleanerDirectory {
    private final JdbcTemplate db;
    private static final String ELIGIBLE = """
        FROM user u JOIN user_role ur ON ur.user_id=u.id JOIN role_permission rp ON rp.role_id=ur.role_id
        JOIN permission p ON rp.perm_id=p.id
        WHERE p.perm_key='clean:task:my' AND u.status=1 AND u.is_deleted=0
        """;

    public List<Map<String,Object>> list() {
        return db.queryForList("SELECT DISTINCT u.id,CONCAT(COALESCE(u.username,'员工'),' · ',u.id) label "
                + ELIGIBLE + " ORDER BY u.id");
    }

    public boolean eligible(Long id) {
        return db.queryForObject("SELECT COUNT(*) " + ELIGIBLE + " AND u.id=?", Long.class, id) > 0;
    }
}
