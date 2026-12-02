package com.seniorlabs.studylab;

import com.seniorlabs.studylab.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class StudyLabApplication {

    public static void main(String[] args) {
        SpringApplication.run(StudyLabApplication.class, args);
    }
}
