package com.skillproof.backend.certification.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.organization.contract.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CertificateTemplateService {
  private final JdbcTemplate db;
  private final ScopedAuthorityQuery rights;
  private final IdentityAccessQuery users;
  private final OrganizationAuthorityQuery orgs;

  public CertificateTemplateService(
      JdbcTemplate d, ScopedAuthorityQuery r, IdentityAccessQuery u, OrganizationAuthorityQuery o) {
    db = d;
    rights = r;
    users = u;
    orgs = o;
  }

  public record Template(String name, String title, String bodyText, UUID logoMediaId) {}

  @Transactional
  public UUID create(UUID actor, UUID org, Template t) {
    rights.require(actor, org, "CERTIFICATE_ISSUE", "ORGANIZATION", null);
    db.queryForMap("select id from organization where id=? for update", org);
    String name = text(t.name(), 180),
        title = text(t.title(), 180),
        body = text(t.bodyText(), 20000);
    String logoHash = "";
    if (t.logoMediaId() != null) {
      var logo =
          db.queryForMap(
              "select sha256 from media_asset where id=? and organization_id=? and scope='BRAND'"
                  + " and mime_type like 'image/%'",
              t.logoMediaId(), org);
      logoHash = (String) logo.get("sha256");
    }
    int version =
        db.queryForObject(
            "select coalesce(max(version_no),0)+1 from certificate_template_version where"
                + " organization_id=? and name=?",
            Integer.class,
            org,
            name);
    UUID id = UUID.randomUUID();
    String digest =
        hash(
            name.length()
                + ":"
                + name
                + title.length()
                + ":"
                + title
                + body.length()
                + ":"
                + body
                + ":"
                + logoHash);
    db.update(
        "insert into"
            + " certificate_template_version(id,organization_id,name,version_no,title,body_text,logo_media_id,template_hash,created_by)"
            + " values(?,?,?,?,?,?,?,?,?)",
        id,
        org,
        name,
        version,
        title,
        body,
        t.logoMediaId(),
        digest,
        actor);
    return id;
  }

  public List<Map<String, Object>> list(UUID actor, UUID org) {
    allow(users.isActiveOrganizer(actor) && orgs.activeMember(org, actor));
    return db.queryForList(
        "select * from certificate_template_version where organization_id=? order by"
            + " name,version_no desc",
        org);
  }
}
