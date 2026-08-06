package br.com.pactosolucoes.recrutamento_api;

import org.springframework.boot.SpringApplication;

public class TestRecrutamentoApiApplication {

	public static void main(String[] args) {
		SpringApplication.from(RecrutamentoApiApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
