package com.fieldsync.spike;

import org.springframework.boot.SpringApplication;

public class TestSpikeApplication {

	public static void main(String[] args) {
		SpringApplication.from(SpikeApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
