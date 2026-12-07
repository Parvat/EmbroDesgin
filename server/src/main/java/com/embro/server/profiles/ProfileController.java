package com.embro.server.profiles;

import com.embro.engine.analysis.MachineProfile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** {@code /api/profiles}: list and add machine profiles. */
@RestController
public class ProfileController {

    private final ProfileStore store;

    public ProfileController(ProfileStore store) {
        this.store = store;
    }

    @GetMapping("/api/profiles")
    List<ProfileStore.Saved> list() {
        return store.all();
    }

    @PostMapping("/api/profiles")
    @ResponseStatus(HttpStatus.CREATED)
    ProfileStore.Saved add(@RequestBody MachineProfile profile) {
        if (profile.name() == null || profile.name().isBlank()) {
            throw new IllegalArgumentException("Give the machine profile a name.");
        }
        return store.add(profile);
    }
}
