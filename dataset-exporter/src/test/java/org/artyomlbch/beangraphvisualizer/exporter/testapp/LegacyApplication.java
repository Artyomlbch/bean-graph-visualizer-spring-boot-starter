package org.artyomlbch.beangraphvisualizer.exporter.testapp;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.map.repository.config.EnableMapRepositories;

// Приложение на Spring Boot 2.7, как многие проекты на GitHub:
// javax-аннотации внедрения и репозиторий Spring Data без @Repository
@SpringBootApplication
@EnableMapRepositories
public class LegacyApplication {
}
