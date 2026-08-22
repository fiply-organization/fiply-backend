package com.typer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.modulith.Modulithic;
import org.springframework.scheduling.annotation.EnableScheduling;

@Modulithic
@EnableScheduling
@SpringBootApplication
public class TyperApplication {

	public static void main(String[] args) {
		SpringApplication.run(TyperApplication.class, args);
	}

}
