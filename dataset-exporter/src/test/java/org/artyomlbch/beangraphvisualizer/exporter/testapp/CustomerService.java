package org.artyomlbch.beangraphvisualizer.exporter.testapp;

import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import javax.inject.Inject;

@Service
public class CustomerService {

    // javax.inject.Inject: стартер на Spring Boot 4 его не знает, выгрузчик передает его сам
    @Inject
    private CustomerRepository customerRepository;

    private AuditTrail auditTrail;

    @Resource
    public void setAuditTrail(AuditTrail auditTrail) {
        this.auditTrail = auditTrail;
    }
}
