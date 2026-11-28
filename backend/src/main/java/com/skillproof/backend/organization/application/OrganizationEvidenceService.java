package com.skillproof.backend.organization.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.organization.domain.OrganizationAuthority;
import com.skillproof.backend.organization.infrastructure.OrganizationJdbcRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Evidence links are scoped to one organization revision and never copied to another revision. */
@Service
public class OrganizationEvidenceService {
  private static final Set<String> TYPES = Set.of("COMPANY_IMAGE", "LEGAL_IDENTITY", "REPRESENTATIVE", "SUPPORTING_DOCUMENT");
  private final OrganizationJdbcRepository repository;
  private final PermissionService permissions;

  public OrganizationEvidenceService(OrganizationJdbcRepository repository, PermissionService permissions) {
    this.repository = repository;
    this.permissions = permissions;
  }

  @Transactional(readOnly = true)
  public List<Map<String,Object>> list(AuthenticatedActor actor, UUID organizationId, UUID revisionId) {
    Map<String,Object> revision = revision(revisionId);
    if (!organizationId.equals(revision.get("organization_id"))) throw BusinessException.notFound("REVISION_NOT_FOUND", "Organization revision was not found");
    if (actor.role() == UserRole.ADMIN) {
      if (!"PENDING".equals(revision.get("status")) || !revisionId.equals(revision.get("current_revision_id"))) {
        throw BusinessException.notFound("PENDING_REVISION_NOT_FOUND", "Only the current pending revision is available in the review queue");
      }
      permissions.requireAdmin(actor);
    } else {
      permissions.requireOrganizationAuthority(actor, organizationId, OrganizationAuthority.MANAGE_PROFILE);
    }
    return repository.revisionEvidence(revisionId);
  }

  @Transactional
  public UUID attach(AuthenticatedActor actor, UUID organizationId, UUID revisionId, Map<String,Object> body) {
    permissions.requireOrganizationAuthority(actor, organizationId, OrganizationAuthority.MANAGE_PROFILE);
    Map<String,Object> revision = revision(revisionId);
    assertCurrentDraft(organizationId, revisionId, revision);
    UUID mediaId = RequestValues.uuid(body, "mediaAssetId", true);
    String type = RequestValues.requiredText(body, "evidenceType", 40).toUpperCase(java.util.Locale.ROOT);
    if (!TYPES.contains(type)) throw BusinessException.badRequest("INVALID_EVIDENCE_TYPE", "Unsupported organization evidence type");
    if (!repository.usableEvidenceMedia(mediaId, actor.userId())) throw BusinessException.forbidden("EVIDENCE_MEDIA_NOT_USABLE", "Evidence must be an available media asset uploaded by your account");
    if ("COMPANY_IMAGE".equals(type) && !repository.isImage(mediaId)) throw BusinessException.badRequest("COMPANY_EVIDENCE_MUST_BE_IMAGE", "Company evidence must be an image");
    return repository.attachEvidence(revisionId, mediaId, type);
  }

  @Transactional
  public void remove(AuthenticatedActor actor, UUID organizationId, UUID revisionId, UUID evidenceId) {
    permissions.requireOrganizationAuthority(actor, organizationId, OrganizationAuthority.MANAGE_PROFILE);
    Map<String,Object> revision = revision(revisionId);
    assertCurrentDraft(organizationId, revisionId, revision);
    if (repository.removeEvidence(evidenceId, revisionId) != 1) throw BusinessException.notFound("EVIDENCE_NOT_FOUND", "Evidence item was not found");
  }

  private Map<String,Object> revision(UUID revisionId) {
    try { return repository.revisionContext(revisionId); }
    catch (org.springframework.dao.EmptyResultDataAccessException ex) { throw BusinessException.notFound("REVISION_NOT_FOUND", "Organization revision was not found"); }
  }

  private void assertCurrentDraft(UUID organizationId, UUID revisionId, Map<String,Object> revision) {
    if (!organizationId.equals(revision.get("organization_id")) || !revisionId.equals(revision.get("current_revision_id"))) {
      throw BusinessException.conflict("REVISION_NOT_CURRENT", "Evidence can only be changed on the current revision");
    }
    if (!"DRAFT".equals(revision.get("status"))) throw BusinessException.conflict("REVISION_NOT_EDITABLE", "Evidence can only be changed while the revision is a draft");
  }
}
