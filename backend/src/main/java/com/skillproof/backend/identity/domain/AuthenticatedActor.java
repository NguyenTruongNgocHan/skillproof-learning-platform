package com.skillproof.backend.identity.domain;
import java.util.UUID;
public record AuthenticatedActor(UUID userId,UUID sessionId,String email,UserRole role,AccountStatus status) { }
