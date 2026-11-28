package com.skillproof.backend.organization.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class OrganizationJdbcRepository {
  private final JdbcTemplate jdbc;

  public OrganizationJdbcRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public UUID create(UUID owner, Map<String, Object> profile) {
    UUID organization = jdbc.queryForObject(
        "insert into organization(owner_user_id,status) values(?,'DRAFT') returning id",
        UUID.class, owner);
    jdbc.update(
        "insert into organization_membership(organization_id,user_id,status) values(?,?,'ACTIVE')",
        organization, owner);
    UUID revision = insertRevision(organization, 1, profile);
    jdbc.update("update organization set current_revision_id=? where id=?", revision, organization);
    return organization;
  }

  public UUID insertRevision(UUID organization, int number, Map<String, Object> profile) {
    return jdbc.queryForObject(
        "insert into organization_revision(organization_id,revision_no,status,legal_name,display_name,website_url,industry,country_code,registration_number,contact_name,contact_email,contact_phone) values(?,?,'DRAFT',?,?,?,?,?,?,?,?,?) returning id",
        UUID.class, organization, number, profile.get("legalName"), profile.get("displayName"),
        profile.get("websiteUrl"), profile.get("industry"), profile.get("countryCode"),
        profile.get("registrationNumber"), profile.get("contactName"),
        profile.get("contactEmail"), profile.get("contactPhone"));
  }

  public Map<String, Object> organization(UUID id) {
    return jdbc.queryForMap(
        "select o.*,r.revision_no,r.status revision_status,r.legal_name,r.display_name,r.website_url,r.industry,r.country_code,r.registration_number,r.contact_name,r.contact_email,r.contact_phone,r.decision_reason from organization o left join organization_revision r on r.id=o.current_revision_id where o.id=?",
        id);
  }

  public UUID owner(UUID id) {
    return jdbc.queryForObject("select owner_user_id from organization where id=?", UUID.class, id);
  }

  public UUID currentRevision(UUID id) {
    return jdbc.queryForObject("select current_revision_id from organization where id=? for update", UUID.class, id);
  }

  public int updateDraft(UUID revision, Map<String, Object> profile) {
    return jdbc.update(
        "update organization_revision set legal_name=?,display_name=?,website_url=?,industry=?,country_code=?,registration_number=?,contact_name=?,contact_email=?,contact_phone=? where id=? and status='DRAFT'",
        profile.get("legalName"), profile.get("displayName"), profile.get("websiteUrl"),
        profile.get("industry"), profile.get("countryCode"), profile.get("registrationNumber"),
        profile.get("contactName"), profile.get("contactEmail"), profile.get("contactPhone"), revision);
  }

  public int nextRevisionNumber(UUID organization) {
    return jdbc.queryForObject(
        "select coalesce(max(revision_no),0)+1 from organization_revision where organization_id=?",
        Integer.class, organization);
  }

  public void pointToRevision(UUID organization, UUID revision) {
    jdbc.update("update organization set current_revision_id=? where id=?", revision, organization);
  }

  public int submit(UUID organization, UUID revision) {
    int changed = jdbc.update(
        "update organization_revision set status='PENDING',submitted_at=now() where id=? and organization_id=? and status='DRAFT'",
        revision, organization);
    if (changed == 1) jdbc.update("update organization set status='PENDING' where id=?", organization);
    return changed;
  }

  public int decide(UUID organization, UUID revision, UUID reviewer, boolean approved, String reason) {
    int changed = jdbc.update(
        "update organization_revision set status=?,reviewer_user_id=?,decision_reason=?,decided_at=now() where id=? and organization_id=? and status='PENDING'",
        approved ? "APPROVED" : "REJECTED", reviewer, reason, revision, organization);
    if (changed == 1) jdbc.update("update organization set status=? where id=? and status='PENDING'",
        approved ? "APPROVED" : "REJECTED", organization);
    return changed;
  }

  public List<Map<String, Object>> reviewQueue() {
    return jdbc.queryForList(
        "select o.id org_id,o.owner_user_id,r.* from organization o join organization_revision r on r.id=o.current_revision_id where o.status='PENDING' and r.status='PENDING' order by r.submitted_at");
  }

  public List<Map<String,Object>> revisions(UUID organizationId) {
    return jdbc.queryForList("""
        select r.id,r.organization_id,r.revision_no,r.status,r.legal_name,r.display_name,r.website_url,
          r.industry,r.country_code,r.registration_number,r.contact_name,r.contact_email,r.contact_phone,
          r.submitted_at,r.decided_at,r.reviewer_user_id,r.decision_reason,r.created_at
        from organization_revision r where r.organization_id=?
        order by r.revision_no desc
        """, organizationId);
  }

  public List<Map<String, Object>> revisionEvidence(UUID revisionId) {
    return jdbc.queryForList("""
        select e.id evidence_id,e.revision_id,e.media_asset_id,e.evidence_type,e.created_at,
          a.original_filename,a.media_type,o.checksum_sha256,o.byte_size,o.content_type,o.status object_status
        from organization_revision_evidence e
        join media_asset a on a.id=e.media_asset_id
        join media_storage_object o on o.id=a.storage_object_id
        where e.revision_id=? order by e.evidence_type,e.created_at,e.id
        """, revisionId);
  }

  public Map<String,Object> revisionContext(UUID revisionId) {
    return jdbc.queryForMap("select r.id,r.organization_id,r.status,o.owner_user_id,o.current_revision_id "
        + "from organization_revision r join organization o on o.id=r.organization_id where r.id=?", revisionId);
  }

  public boolean usableEvidenceMedia(UUID mediaAssetId, UUID uploaderId) {
    return Boolean.TRUE.equals(jdbc.queryForObject("""
        select exists(select 1 from media_asset a join media_storage_object o on o.id=a.storage_object_id
          where a.id=? and a.uploaded_by_user_id=? and o.status='AVAILABLE')
        """, Boolean.class, mediaAssetId, uploaderId));
  }

  public boolean isImage(UUID mediaAssetId) {
    return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from media_asset where id=? and media_type='IMAGE')", Boolean.class, mediaAssetId));
  }

  public UUID attachEvidence(UUID revisionId, UUID mediaAssetId, String evidenceType) {
    return jdbc.queryForObject("insert into organization_revision_evidence(revision_id,media_asset_id,evidence_type) "
        + "values(?,?,?) returning id", UUID.class, revisionId, mediaAssetId, evidenceType);
  }

  public int removeEvidence(UUID evidenceId, UUID revisionId) {
    return jdbc.update("delete from organization_revision_evidence where id=? and revision_id=?", evidenceId, revisionId);
  }

  public int distinctCompanyImageCount(UUID revisionId) {
    Integer count = jdbc.queryForObject("""
        select count(distinct o.checksum_sha256) from organization_revision_evidence e
        join media_asset a on a.id=e.media_asset_id join media_storage_object o on o.id=a.storage_object_id
        where e.revision_id=? and e.evidence_type='COMPANY_IMAGE' and a.media_type='IMAGE' and o.status='AVAILABLE'
        """, Integer.class, revisionId);
    return count == null ? 0 : count;
  }

  public List<Map<String, Object>> mine(UUID user) {
    return jdbc.queryForList(
        "select distinct o.id,o.owner_user_id,o.status,o.current_revision_id,o.created_at,m.status membership_status,r.revision_no,r.display_name,r.legal_name from organization o left join organization_membership m on m.organization_id=o.id and m.user_id=? left join organization_revision r on r.id=o.current_revision_id where o.owner_user_id=? or m.user_id=? order by o.created_at desc",
        user, user, user);
  }

  public List<Map<String, Object>> members(UUID organization) {
    return jdbc.queryForList(
        "select m.id membership_id,m.user_id,m.status,m.joined_at,u.email,u.display_name,u.role from organization_membership m join user_account u on u.id=m.user_id where m.organization_id=? order by m.joined_at",
        organization);
  }

  public UUID invitation(UUID organization, UUID invitedBy, String email, String tokenHash, Instant expiresAt) {
    return jdbc.queryForObject(
        "insert into organization_invitation(organization_id,invited_by_user_id,invitee_email,token_hash,expires_at) values(?,?,?,?,?) returning id",
        UUID.class, organization, invitedBy, email, tokenHash, expiresAt);
  }

  public int revokePendingInvitations(UUID organization, String email) {
    return jdbc.update("update organization_invitation set status='REVOKED',responded_at=now() where organization_id=? and lower(invitee_email)=lower(?) and status='PENDING'", organization, email);
  }

  public Map<String, Object> invitation(String hash) {
    return jdbc.queryForMap("select i.*,o.status organization_status from organization_invitation i join organization o on o.id=i.organization_id where i.token_hash=? for update", hash);
  }

  public Map<String,Object> invitationPreview(String hash) {
    return jdbc.queryForMap("select i.id,i.organization_id,o.status organization_status,r.display_name organization_name,i.status,i.expires_at from organization_invitation i join organization o on o.id=i.organization_id left join organization_revision r on r.id=o.current_revision_id where i.token_hash=?", hash);
  }

  public List<Map<String,Object>> invitations(UUID organization) {
    return jdbc.queryForList("select id,organization_id,invitee_email email,case when status='PENDING' and expires_at<=now() then 'EXPIRED' else status end status,created_at,expires_at,responded_at from organization_invitation where organization_id=? order by created_at desc", organization);
  }

  public int revokeInvitation(UUID organization, UUID invitation) {
    return jdbc.update("update organization_invitation set status='REVOKED',responded_at=now() where id=? and organization_id=? and status='PENDING' and expires_at>now()", invitation, organization);
  }

  public Map<String,Object> invitationForResend(UUID organization, UUID invitation) {
    return jdbc.queryForMap("select id,invitee_email,status from organization_invitation where id=? and organization_id=? for update", invitation, organization);
  }

  public int rotateInvitation(UUID organization, UUID invitation, String tokenHash, Instant expiresAt) {
    return jdbc.update("update organization_invitation set token_hash=?,status='PENDING',created_at=now(),expires_at=?,responded_at=null where id=? and organization_id=? and status in ('PENDING','REVOKED','EXPIRED')", tokenHash, expiresAt, invitation, organization);
  }

  public int leaveMembership(UUID organization, UUID membership) {
    Integer changed = jdbc.queryForObject("select count(*) from organization_membership m join organization o on o.id=m.organization_id where m.id=? and m.organization_id=? and o.owner_user_id<>m.user_id and m.status='ACTIVE'", Integer.class, membership, organization);
    if (changed == null || changed != 1) return 0;
    jdbc.update("update organization_authority_grant set active=false,revoked_at=now() where membership_id=? and active", membership);
    jdbc.update("update organization_course_permission set active=false,revoked_at=now() where membership_id=? and active", membership);
    return jdbc.update("update organization_membership set status='LEFT' where id=? and organization_id=? and status='ACTIVE'", membership, organization);
  }

  public int acceptInvitation(UUID invitation, UUID user, UUID organization) {
    int changed = jdbc.update(
        "update organization_invitation set status='ACCEPTED',accepted_by_user_id=?,responded_at=now() where id=? and status='PENDING' and expires_at>now()",
        user, invitation);
    if (changed == 1) jdbc.update(
        "insert into organization_membership(organization_id,user_id,status) values(?,?,'ACTIVE') on conflict(organization_id,user_id) do update set status='ACTIVE',joined_at=now()",
        organization, user);
    return changed;
  }

  public List<Map<String, Object>> authorities(UUID membership) {
    return jdbc.queryForList(
        "select id,authority,active,granted_by_user_id,granted_at,revoked_at from organization_authority_grant where membership_id=? order by authority",
        membership);
  }

  public UUID memberUser(UUID membership) {
    return jdbc.queryForObject("select user_id from organization_membership where id=?", UUID.class, membership);
  }

  public UUID membership(UUID organization, UUID user) {
    return jdbc.queryForObject(
        "select id from organization_membership where organization_id=? and user_id=? and status='ACTIVE'",
        UUID.class, organization, user);
  }

  public int grantAuthority(UUID membership, String authority, UUID grantedBy) {
    return jdbc.update(
        "insert into organization_authority_grant(membership_id,authority,granted_by_user_id,active,revoked_at) values(?,?,?,true,null) on conflict(membership_id,authority) do update set granted_by_user_id=excluded.granted_by_user_id,active=true,granted_at=now(),revoked_at=null",
        membership, authority, grantedBy);
  }

  public int revokeAuthority(UUID membership, String authority) {
    return jdbc.update(
        "update organization_authority_grant set active=false,revoked_at=now() where membership_id=? and authority=? and active",
        membership, authority);
  }

  public int grantCourse(UUID organization, UUID membership, UUID course, String permission, UUID grantedBy) {
    return jdbc.update(
        "insert into organization_course_permission(organization_id,membership_id,course_id,permission,granted_by_user_id,active,revoked_at) values(?,?,?,?,?,true,null) on conflict(membership_id,course_id,permission) do update set granted_by_user_id=excluded.granted_by_user_id,active=true,granted_at=now(),revoked_at=null",
        organization, membership, course, permission, grantedBy);
  }

  public int revokeCourse(UUID membership, UUID course, String permission) {
    return jdbc.update(
        "update organization_course_permission set active=false,revoked_at=now() where membership_id=? and course_id=? and permission=? and active",
        membership, course, permission);
  }

  public UUID courseOrganization(UUID course) {
    return jdbc.queryForObject("select organization_id from course where id=?", UUID.class, course);
  }

  public UUID invitationOrganization(UUID invitation) {
    return jdbc.queryForObject("select organization_id from organization_invitation where id=?", UUID.class, invitation);
  }
}
