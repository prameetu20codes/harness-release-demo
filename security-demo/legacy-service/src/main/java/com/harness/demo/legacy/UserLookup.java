package com.harness.demo.legacy;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Random;

/**
 * Intentionally insecure code for the STO SAST demo (Semgrep). Not compiled or shipped.
 * Each method shows one classic mistake and the fix a developer would make.
 */
public class UserLookup {

    private final Connection connection;

    public UserLookup(Connection connection) {
        this.connection = connection;
    }

    // SQL injection: user input concatenated into the query. Fix: PreparedStatement with ? parameters.
    public ResultSet findByName(String name) throws SQLException {
        Statement stmt = connection.createStatement();
        return stmt.executeQuery("SELECT * FROM users WHERE name = '" + name + "'");
    }

    // Weak hash for passwords. Fix: bcrypt / PBKDF2 / Argon2.
    public byte[] hashPassword(String password) throws NoSuchAlgorithmException {
        MessageDigest md = MessageDigest.getInstance("MD5");
        return md.digest(password.getBytes());
    }

    // Predictable token. Fix: java.security.SecureRandom.
    public String resetToken() {
        return Long.toHexString(new Random().nextLong());
    }

    // Command injection: user input passed to a shell. Fix: never build shell commands from input.
    public Process ping(String host) throws IOException {
        return Runtime.getRuntime().exec("sh -c ping -c 1 " + host);
    }
}
