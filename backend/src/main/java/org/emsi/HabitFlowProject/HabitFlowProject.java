package org.emsi.HabitFlowProject;

import org.emsi.HabitFlowProject.configuration.TokenEncryptionConfig;
import org.emsi.HabitFlowProject.role.Role;
import org.emsi.HabitFlowProject.role.RoleRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableJpaAuditing
@EnableAsync
@EnableScheduling
public class HabitFlowProject {
	public static void main(String[] args) {
		SpringApplication.run(HabitFlowProject.class, args);
	}

	@Bean
	public CommandLineRunner initialization(RoleRepository roleRepository, TokenEncryptionConfig tokenEncryptionConfig){
		return (args -> {
			if(roleRepository.findByName("CLIENT").isEmpty()){
				roleRepository.save(Role.builder().name("CLIENT").build());
			}
			if(roleRepository.findByName("ADMIN").isEmpty()){
				roleRepository.save(Role.builder().name("ADMIN").build());
			}


		});
		}
}


