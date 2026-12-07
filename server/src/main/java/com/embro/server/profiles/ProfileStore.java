package com.embro.server.profiles;

import com.embro.engine.analysis.MachineProfile;
import com.embro.server.web.ApiError;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Machine profiles in the database. */
@Repository
public class ProfileStore {

    /** A saved profile with its id. */
    public record Saved(long id, MachineProfile profile) {
    }

    private final JdbcClient db;

    public ProfileStore(JdbcClient db) {
        this.db = db;
    }

    public List<Saved> all() {
        return db.sql("select * from machine_profile order by name").query(ProfileStore::row).list();
    }

    public Optional<Saved> find(long id) {
        return db.sql("select * from machine_profile where id = ?").param(id).query(ProfileStore::row).optional();
    }

    public Saved get(long id) {
        return find(id).orElseThrow(() -> new ApiError.NotFound("No machine profile with id " + id + "."));
    }

    public Saved add(MachineProfile p) {
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        try {
            db.sql("""
                    insert into machine_profile (name, heads, head_interval_mm, needles, sequin_needles,
                                                 frame_x_mm, frame_y_mm, trim_jumps)
                    values (?, ?, ?, ?, ?, ?, ?, ?)""")
                    .params(p.name(), p.heads(), p.headIntervalMm(), p.needles(), p.sequinNeedles(),
                            p.frameTravelXMm(), p.frameTravelYMm(), p.trimJumps())
                    .update(key, "id");
        } catch (DuplicateKeyException e) {
            throw new IllegalArgumentException("A machine profile called \"" + p.name() + "\" already exists.");
        }
        return new Saved(key.getKey().longValue(), p);
    }

    private static Saved row(ResultSet rs, int n) throws SQLException {
        return new Saved(rs.getLong("id"), new MachineProfile(rs.getString("name"), rs.getInt("heads"),
                rs.getDouble("head_interval_mm"), rs.getInt("needles"), rs.getInt("sequin_needles"),
                rs.getDouble("frame_x_mm"), rs.getDouble("frame_y_mm"), rs.getInt("trim_jumps")));
    }
}
