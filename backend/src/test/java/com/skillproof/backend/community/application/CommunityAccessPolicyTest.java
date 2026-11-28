package com.skillproof.backend.community.application;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.community.infrastructure.CommunityJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.AccountStatus;
import com.skillproof.backend.identity.domain.UserRole;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CommunityAccessPolicyTest {
  private final CommunityJdbcRepository repository=mock(CommunityJdbcRepository.class);

  @Test
  void allowsAnonymousReadOfPublishedPublicContent() {
    UUID contentId = UUID.randomUUID();
    when(repository.context(contentId)).thenReturn(Map.of("status", "PUBLISHED", "visibility", "PUBLIC",
        "author_user_id", UUID.randomUUID()));
    assertDoesNotThrow(() -> new CommunityAccessPolicy(repository).requireCanInteract(null, contentId));
  }

  @Test
  void deniesAnonymousReadOfPrivateContentWithoutLeakingItsExistence() {
    UUID contentId = UUID.randomUUID();
    when(repository.context(contentId)).thenReturn(Map.of("status", "PUBLISHED", "visibility", "PRIVATE",
        "author_user_id", UUID.randomUUID()));
    BusinessException error = assertThrows(BusinessException.class,
        () -> new CommunityAccessPolicy(repository).requireCanInteract(null, contentId));
    assertEquals("AUTHENTICATION_REQUIRED", error.code());
  }

  @Test
  void hidesUnpublishedContentFromAllReaders() {
    UUID contentId = UUID.randomUUID();
    when(repository.context(contentId)).thenReturn(Map.of("status", "DRAFT", "visibility", "PUBLIC",
        "author_user_id", UUID.randomUUID()));
    BusinessException error = assertThrows(BusinessException.class,
        () -> new CommunityAccessPolicy(repository).requireCanInteract(
            new AuthenticatedActor(UUID.randomUUID(), null, "reader@example.test", UserRole.LEARNER, AccountStatus.ACTIVE), contentId));
    assertEquals("COMMUNITY_CONTENT_NOT_FOUND", error.code());
  }
}
