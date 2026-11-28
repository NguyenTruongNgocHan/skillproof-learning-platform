package com.skillproof.backend.identity.infrastructure;
import com.skillproof.backend.identity.application.PasswordHasher; import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder; import org.springframework.stereotype.Component;
@Component public class BCryptPasswordHasher implements PasswordHasher { private final BCryptPasswordEncoder encoder=new BCryptPasswordEncoder(12); public String hash(String raw){return encoder.encode(raw);} public boolean matches(String raw,String hash){return encoder.matches(raw,hash);} }
