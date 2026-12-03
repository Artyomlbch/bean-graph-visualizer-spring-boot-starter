package org.artyomlbch.beangraphvisualizer.testapp.architecture;

import org.springframework.stereotype.Repository;

@Repository
public class CatalogRepository {

    public CatalogRepository(MailService mailService) {
    }
}
