package org.artyomlbch.beangraphvisualizer.exporter.testapp;

import org.springframework.data.annotation.Id;

public class Customer {

    @Id
    private String id;

    public String getId() {
        return id;
    }
}
