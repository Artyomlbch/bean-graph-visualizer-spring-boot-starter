package org.artyomlbch.beangraphvisualizer.testapp.architecture;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class CatalogService {

    @Autowired
    private AuditTrail auditTrail;

    public CatalogService(CatalogRepository catalogRepository, ReportBuilder reportBuilder) {
    }
}
