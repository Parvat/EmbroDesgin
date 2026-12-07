package com.embro.server.web;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Who is signed in; also gives the browser its XSRF-TOKEN cookie. */
@RestController
public class MeController {

    @GetMapping("/api/me")
    Map<String, String> me(Authentication auth) {
        return Map.of("name", auth.getName());
    }
}
