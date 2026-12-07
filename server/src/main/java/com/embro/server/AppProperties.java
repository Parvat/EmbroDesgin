package com.embro.server;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings under {@code app.*}.
 *
 * @param storageDir folder where uploaded DST files are kept
 * @param user       the single login (spec: one account)
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(String storageDir, User user) {

    /**
     * @param name         login name
     * @param passwordHash bcrypt hash of the password; never the password itself
     */
    public record User(String name, String passwordHash) {
    }
}
