package com.fieldsync;

import org.springframework.boot.SpringApplication;

public class TestFieldSyncApplication {

	public static void main(String[] args) {
		SpringApplication.from(FieldSyncApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
