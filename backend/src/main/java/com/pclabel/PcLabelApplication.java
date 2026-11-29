package com.pclabel;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.nio.file.Files;
import java.nio.file.Path;

@SpringBootApplication
public class PcLabelApplication {
    static {
        String db = System.getenv().getOrDefault("PCLABEL_DB", "./data/pclabel.db");
        try {
            Path parent = Path.of(db).toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
        } catch (Exception ignored) {
        }
    }

    public static void main(String[] args) {
        SpringApplication.run(PcLabelApplication.class, args);
    }
}
