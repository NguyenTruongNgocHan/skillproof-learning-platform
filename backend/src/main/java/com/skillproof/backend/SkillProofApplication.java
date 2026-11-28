package com.skillproof.backend;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
@SpringBootApplication
@EnableScheduling
public class SkillProofApplication { public static void main(String[] args) { SpringApplication.run(SkillProofApplication.class, args); } }
