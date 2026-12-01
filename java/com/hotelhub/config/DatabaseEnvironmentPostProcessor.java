package com.hotelhub.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Loads optional {@code .env} values and maps {@code DB_URL}, {@code DB_USERNAME},
 * and {@code DB_PASSWORD} onto Spring datasource properties before the context starts.
 */
public class DatabaseEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Map<String, Object> dotenv = loadDotEnv();
        if (!dotenv.isEmpty()
                && environment.getPropertySources().get("hotelhubDotEnv") == null) {
            if (environment.getPropertySources().contains(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME)) {
                environment.getPropertySources().addAfter(
                        StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                        new MapPropertySource("hotelhubDotEnv", dotenv));
            } else {
                environment.getPropertySources().addLast(new MapPropertySource("hotelhubDotEnv", dotenv));
            }
        }

        String username = environment.getProperty("DB_USERNAME");
        String password = environment.getProperty("DB_PASSWORD");
        String url = environment.getProperty("DB_URL");
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new IllegalStateException(
                    "Set DB_USERNAME and DB_PASSWORD as environment variables (or in a local .env file) before starting HotelHUB.");
        }

        Map<String, Object> datasource = new LinkedHashMap<>();
        datasource.put("spring.datasource.username", username);
        datasource.put("spring.datasource.password", password);
        if (url != null && !url.isBlank()) {
            datasource.put("spring.datasource.url", url);
        }
        environment.getPropertySources().addFirst(new MapPropertySource("hotelhubDbEnv", datasource));
    }

    private static Map<String, Object> loadDotEnv() {
        Path file = Path.of(System.getProperty("user.dir", ".")).resolve(".env");
        if (!Files.isRegularFile(file)) {
            return Map.of();
        }
        Map<String, Object> values = new LinkedHashMap<>();
        try {
            for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String key = line.substring(0, eq).trim();
                String value = unquote(line.substring(eq + 1).trim());
                if (!key.isEmpty()) {
                    values.put(key, value);
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Could not read .env", ex);
        }
        return values;
    }

    private static String unquote(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }
}
