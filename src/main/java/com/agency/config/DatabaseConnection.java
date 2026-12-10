package com.agency.config;

import com.agency.exception.DataAccessException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public final class DatabaseConnection {

    private static final Path CONFIG_PATH = Path.of("config", "db.properties");
    private static final Path LEGACY_CONFIG_PATH =
            Path.of("src", "main", "java", "com", "agency", "resources", "db.properties");
    private static Properties properties;

    private DatabaseConnection() {
    }

    public static Connection getConnection() {
        Properties props = loadProperties();
        try {
            return DriverManager.getConnection(
                    props.getProperty("db.url"),
                    props.getProperty("db.user"),
                    props.getProperty("db.password"));
        } catch (SQLException e) {
            throw new DataAccessException("Connexion à la base de données impossible.", e);
        }
    }

    private static synchronized Properties loadProperties() {
        if (properties == null) {
            Properties loaded = new Properties();
            Path configPath = Files.exists(CONFIG_PATH) ? CONFIG_PATH : LEGACY_CONFIG_PATH;
            try (InputStream in = Files.newInputStream(configPath)) {
                loaded.load(in);
            } catch (IOException e) {
                throw new DataAccessException(
                        "Fichier de configuration introuvable. Vérifiez "
                                + CONFIG_PATH.toAbsolutePath() + " ou "
                                + LEGACY_CONFIG_PATH.toAbsolutePath(), e);
            }
            properties = loaded;
        }
        return properties;
    }
}