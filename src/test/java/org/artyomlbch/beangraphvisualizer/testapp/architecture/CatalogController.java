package org.artyomlbch.beangraphvisualizer.testapp.architecture;

import org.springframework.stereotype.Controller;

@Controller
public class CatalogController {

    public CatalogController(CatalogService catalogService, CatalogRepository catalogRepository,
                             AuditTrail auditTrail) {
    }
}
