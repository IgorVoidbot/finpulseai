package com.finpulse;

import org.springframework.boot.SpringApplication;

public class TestFinpulseBackendApplication {

	public static void main(String[] args) {
		SpringApplication.from(FinpulseBackendApplication::main).with(TestcontainersConfiguration.class)
				.withAdditionalProfiles("test")
				.run(args);
	}

}
