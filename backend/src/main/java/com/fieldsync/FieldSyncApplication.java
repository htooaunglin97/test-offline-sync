package com.fieldsync;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class FieldSyncApplication {

	public static void main(String[] args) {
		SpringApplication.run(FieldSyncApplication.class, args);
	}

}
