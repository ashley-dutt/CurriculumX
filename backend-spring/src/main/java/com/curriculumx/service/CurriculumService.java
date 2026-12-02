package com.curriculumx.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.*;

@Service
public class CurriculumService {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public CurriculumService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    public void initDatabase() {
        try {
            // Ensure data directory exists
            File dataDir = new File("../data");
            if (!dataDir.exists()) {
                dataDir.mkdirs();
            }

            jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS records (
                    course_key TEXT NOT NULL,
                    mode TEXT NOT NULL,
                    scheme TEXT,
                    term TEXT,
                    role TEXT,
                    step INTEGER,
                    gen INTEGER,
                    decisions TEXT,
                    frozen_units TEXT,
                    magic INTEGER,
                    status TEXT,
                    remarks TEXT,
                    alignment_scores TEXT,
                    unit_gaps TEXT,
                    submitted_by TEXT,
                    submitted_reg_no TEXT,
                    submitted_email TEXT,
                    submitted_at TEXT,
                    hod_approved_by TEXT,
                    hod_reg_no TEXT,
                    hod_approved_at TEXT,
                    updated_at TEXT,
                    PRIMARY KEY(course_key, mode)
                );
            """);

            ensureRecordColumns(List.of(
                "submitted_by", "submitted_reg_no", "submitted_email", "submitted_at",
                "hod_approved_by", "hod_reg_no", "hod_approved_at"
            ));

            jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS audit_log (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    course_key TEXT,
                    mode TEXT,
                    role TEXT,
                    action TEXT,
                    details TEXT,
                    created_at TEXT
                );
            """);
            System.out.println("✅ SQLite curriculum_records.db initialized successfully!");
        } catch (Exception e) {
            System.err.println("Database init warning: " + e.getMessage());
        }
    }

    public Map<String, Object> getStatus() {
        Map<String, Object> resp = new HashMap<>();
        try {
            Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM records", Integer.class);
            resp.put("status", "ok");
            resp.put("total_records", count != null ? count : 0);
            resp.put("db", "SQLite (curriculum_records.db via Spring Boot JDBC)");
        } catch (Exception e) {
            resp.put("status", "ok");
            resp.put("total_records", 0);
            resp.put("db", "SQLite (curriculum_records.db via Spring Boot JDBC)");
        }
        return resp;
    }

    public Map<String, Object> getRecord(String courseKey, String mode) {
        Map<String, Object> resp = new HashMap<>();
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM records WHERE course_key = ? AND mode = ?", courseKey, mode
            );
            if (!rows.isEmpty()) {
                resp.put("record", rows.get(0));
            } else {
                resp.put("record", null);
            }
        } catch (Exception e) {
            resp.put("record", null);
        }
        return resp;
    }

    public Map<String, Object> getAllRecords() {
        Map<String, Object> resp = new HashMap<>();
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM records ORDER BY updated_at DESC"
            );
            resp.put("records", rows);
        } catch (Exception e) {
            resp.put("records", Collections.emptyList());
        }
        return resp;
    }

    public void saveRecord(Map<String, Object> data) {
        String courseKey = String.valueOf(data.getOrDefault("course_key", "")).trim();
        if (courseKey.isEmpty()) {
            throw new IllegalArgumentException("course_key is required");
        }
        String mode = String.valueOf(data.getOrDefault("mode", "syl"));
        String scheme = String.valueOf(data.getOrDefault("scheme", ""));
        String term = String.valueOf(data.getOrDefault("term", ""));
        String role = String.valueOf(data.getOrDefault("role", "Faculty"));
        int step = data.get("step") instanceof Number ? ((Number) data.get("step")).intValue() : 0;
        int gen = Boolean.TRUE.equals(data.get("gen")) || Integer.valueOf(1).equals(data.get("gen")) ? 1 : 0;
        int magic = Boolean.TRUE.equals(data.get("magic")) || Integer.valueOf(1).equals(data.get("magic")) ? 1 : 0;
        String status = String.valueOf(data.getOrDefault("status", "Draft"));
        String remarks = String.valueOf(data.getOrDefault("remarks", ""));
        String submittedBy = stringVal(data.get("submitted_by"));
        String submittedRegNo = stringVal(data.get("submitted_reg_no"));
        String submittedEmail = stringVal(data.get("submitted_email"));
        String submittedAt = stringVal(data.get("submitted_at"));
        String hodApprovedBy = stringVal(data.get("hod_approved_by"));
        String hodRegNo = stringVal(data.get("hod_reg_no"));
        String hodApprovedAt = stringVal(data.get("hod_approved_at"));

        String decisions = serializeJson(data.get("decisions"), "{}");
        String frozenUnits = serializeJson(data.get("frozen_units"), "[]");
        String alignmentScores = serializeJson(data.get("alignment_scores"), "{}");
        String unitGaps = serializeJson(data.get("unit_gaps"), "[]");

        String sql = """
            INSERT INTO records (
                course_key, mode, scheme, term, role, step, gen,
                decisions, frozen_units, magic, status, remarks,
                alignment_scores, unit_gaps,
                submitted_by, submitted_reg_no, submitted_email, submitted_at,
                hod_approved_by, hod_reg_no, hod_approved_at,
                updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, datetime('now'))
            ON CONFLICT(course_key, mode) DO UPDATE SET
                scheme = excluded.scheme,
                term = excluded.term,
                role = excluded.role,
                step = excluded.step,
                gen = excluded.gen,
                decisions = excluded.decisions,
                frozen_units = excluded.frozen_units,
                magic = excluded.magic,
                status = excluded.status,
                remarks = excluded.remarks,
                alignment_scores = excluded.alignment_scores,
                unit_gaps = excluded.unit_gaps,
                submitted_by = excluded.submitted_by,
                submitted_reg_no = excluded.submitted_reg_no,
                submitted_email = excluded.submitted_email,
                submitted_at = excluded.submitted_at,
                hod_approved_by = excluded.hod_approved_by,
                hod_reg_no = excluded.hod_reg_no,
                hod_approved_at = excluded.hod_approved_at,
                updated_at = datetime('now')
        """;

        jdbcTemplate.update(sql,
            courseKey, mode, scheme, term, role, step, gen,
            decisions, frozenUnits, magic, status, remarks,
            alignmentScores, unitGaps,
            submittedBy, submittedRegNo, submittedEmail, submittedAt,
            hodApprovedBy, hodRegNo, hodApprovedAt
        );

        // Audit log entry
        StringBuilder details = new StringBuilder("Status: ").append(status).append(", Step: ").append(step);
        if (!submittedBy.isEmpty() || !submittedRegNo.isEmpty()) {
            details.append(", SubmittedBy: ").append(submittedBy).append(" (").append(submittedRegNo).append(")");
        }
        String auditSql = """
            INSERT INTO audit_log (course_key, mode, role, action, details, created_at)
            VALUES (?, ?, ?, ?, ?, datetime('now'))
        """;
        jdbcTemplate.update(auditSql,
            courseKey, mode, role,
            String.valueOf(data.getOrDefault("action", "sync_state")),
            details.toString()
        );
    }

    private void ensureRecordColumns(List<String> columns) {
        Set<String> existing = new HashSet<>();
        List<Map<String, Object>> info = jdbcTemplate.queryForList("PRAGMA table_info(records)");
        for (Map<String, Object> col : info) {
            Object name = col.get("name");
            if (name != null) existing.add(name.toString());
        }
        for (String col : columns) {
            if (!existing.contains(col)) {
                jdbcTemplate.execute("ALTER TABLE records ADD COLUMN " + col + " TEXT DEFAULT ''");
            }
        }
    }

    private String stringVal(Object obj) {
        return obj == null ? "" : String.valueOf(obj).trim();
    }

    public void resetRecords(String courseKey) {
        if (courseKey != null && !courseKey.trim().isEmpty()) {
            jdbcTemplate.update("DELETE FROM records WHERE course_key = ?", courseKey.trim());
        } else {
            jdbcTemplate.update("DELETE FROM records");
        }
    }

    private String serializeJson(Object obj, String defaultVal) {
        if (obj == null) return defaultVal;
        if (obj instanceof String) return (String) obj;
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return defaultVal;
        }
    }
}
