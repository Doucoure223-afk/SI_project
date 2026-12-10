package ml.eniabt.si;

import org.springframework.boot.SpringApplication;

public class TestEniabtSiApiApplication {

	public static void main(String[] args) {
		SpringApplication.from(EniabtSiApiApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
