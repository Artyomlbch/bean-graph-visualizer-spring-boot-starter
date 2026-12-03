package org.artyomlbch.beangraphvisualizer.testapp.architecture;

import org.springframework.stereotype.Service;

@Service
public class MailService {

    public MailService(StatusController statusController, AuditTrail auditTrail) {
    }
}
