package com.embro.server.files;

import com.embro.server.web.ApiError;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

/** File records in the database. */
@Repository
public class FileStore {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final JdbcClient db;

    public FileStore(JdbcClient db) {
        this.db = db;
    }

    public List<FileRecord.ListItem> list() {
        return db.sql("select * from design_file order by uploaded_at desc").query(FileStore::row).list()
                .stream().map(FileRecord::listItem).toList();
    }

    public FileRecord get(UUID id) {
        return db.sql("select * from design_file where id = ?").param(id).query(FileStore::row).optional()
                .orElseThrow(() -> new ApiError.NotFound("No saved file with that id."));
    }

    public boolean nameTaken(String name) {
        return db.sql("select count(*) from design_file where name = ?").param(name).query(Integer.class).single() > 0;
    }

    public void insert(FileRecord f) {
        db.sql("""
                insert into design_file (id, name, original_name, stored_path, size_bytes, uploaded_at, profile_id,
                    fabric, stop_colors, sequin_stops, result, stitches, width_mm, height_mm, errors, warnings)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(f.id(), f.name(), f.originalName(), f.storedPath(), f.sizeBytes(),
                        Timestamp.from(f.uploadedAt()), f.profileId(), f.fabric(),
                        json(f.stopColors()), json(f.sequinStops()), f.result(), f.stitches(),
                        f.widthMm(), f.heightMm(), f.errors(), f.warnings())
                .update();
    }

    public void update(FileRecord f) {
        db.sql("""
                update design_file set profile_id = ?, fabric = ?, stop_colors = ?, sequin_stops = ?, result = ?,
                    stitches = ?, width_mm = ?, height_mm = ?, errors = ?, warnings = ?
                where id = ?""")
                .params(f.profileId(), f.fabric(), json(f.stopColors()), json(f.sequinStops()), f.result(),
                        f.stitches(), f.widthMm(), f.heightMm(), f.errors(), f.warnings(), f.id())
                .update();
    }

    /** One logged production-sheet export. */
    public record Export(String version, String traderId, java.time.Instant createdAt) {
    }

    public void logExport(UUID fileId, String version, String traderId) {
        db.sql("insert into sheet_export (file_id, version, trader_id) values (?, ?, ?)")
                .params(fileId, version, traderId).update();
    }

    public List<Export> exports(UUID fileId) {
        return db.sql("select version, trader_id, created_at from sheet_export where file_id = ? order by created_at desc, id desc")
                .param(fileId)
                .query((rs, n) -> new Export(rs.getString(1), rs.getString(2), rs.getTimestamp(3).toInstant())).list();
    }

    private static FileRecord row(ResultSet rs, int n) throws SQLException {
        long profileValue = rs.getLong("profile_id");
        Long profile = rs.wasNull() ? null : profileValue;
        return new FileRecord(rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("original_name"),
                rs.getString("stored_path"), rs.getInt("size_bytes"), rs.getTimestamp("uploaded_at").toInstant(),
                profile, rs.getString("fabric"),
                read(rs.getString("stop_colors"), new TypeReference<List<StopColor>>() { }),
                read(rs.getString("sequin_stops"), new TypeReference<List<Integer>>() { }),
                rs.getString("result"), rs.getInt("stitches"), rs.getDouble("width_mm"), rs.getDouble("height_mm"),
                rs.getInt("errors"), rs.getInt("warnings"));
    }

    private static String json(Object o) {
        if (o == null) {
            return null;
        }
        try {
            return JSON.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static <T> T read(String s, TypeReference<T> type) {
        if (s == null) {
            return null;
        }
        try {
            return JSON.readValue(s, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
