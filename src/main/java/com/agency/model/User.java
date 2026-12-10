package com.agency.model;

import com.agency.model.enums.Role;

public class User {

    public static final String ACTIVE = "ACTIVE";

    private final int id;
    private final String username;
    private final String passwordHash;
    private final Role role;
    private final String status;

    public User(int id, String username, String passwordHash, Role role, String status) {
        this.id = id;
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = role;
        this.status = status;
    }

    public boolean isActive() {
        return ACTIVE.equals(status);
    }

    public int getId() { return id; }
    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public String getStatus() { return status; }
}