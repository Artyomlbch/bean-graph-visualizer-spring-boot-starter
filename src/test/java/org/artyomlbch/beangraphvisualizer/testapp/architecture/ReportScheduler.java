package org.artyomlbch.beangraphvisualizer.testapp.architecture;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
public class ReportScheduler {

    private final ObjectProvider<ReportBuilder> builders;

    public ReportScheduler(ObjectProvider<ReportBuilder> builders) {
        this.builders = builders;
    }

    @PostConstruct
    void prepare() {
        builders.getObject();
    }
}
