package org.artyomlbch.beangraphvisualizer.testapp.architecture;

import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class CatalogConfig {

    public CatalogConfig(CatalogService catalogService, MailService mailService, AuditTrail auditTrail) {
    }
}
