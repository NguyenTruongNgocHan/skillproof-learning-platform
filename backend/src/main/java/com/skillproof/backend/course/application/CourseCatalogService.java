package com.skillproof.backend.course.application;

import com.skillproof.backend.commerce.domain.ProductType;
import com.skillproof.backend.common.exception.NotFoundException;
import com.skillproof.backend.course.infrastructure.CourseContextRepository;
import com.skillproof.backend.course.infrastructure.CourseEntity;
import com.skillproof.backend.course.infrastructure.CourseJpaRepository;
import com.skillproof.backend.course.infrastructure.CourseModuleJpaRepository;
import com.skillproof.backend.course.infrastructure.CourseVersionEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CourseCatalogService {

  private final com.skillproof.backend.certification.contract.CertificationOfferingQuery
      certifications;
  private final CourseModuleJpaRepository modules;
  private final com.skillproof.backend.course.infrastructure.persistence.LessonRepository lessons;
  private final CourseJpaRepository courses;
  private final CourseContextRepository versions;

  @org.springframework.beans.factory.annotation.Autowired
  private org.springframework.beans.factory.ObjectProvider<
          com.skillproof.backend.access.contract.AccessPolicyQuery>
      accessPolicies;

  private final CourseOfferService offers;

  public boolean discoverable(UUID version) {
    var offer = offers.offer(ProductType.COURSE, version);
    String mode =
        accessPolicies == null ? null : accessPolicies.getObject().mode("COURSE", version);
    return offer.available() && offer.purchasable() && !"INVITE_ONLY".equals(mode);
  }

  public CourseCatalogService(
      CourseJpaRepository courses,
      CourseContextRepository versions,
      CourseOfferService offers,
      CourseModuleJpaRepository modules,
      com.skillproof.backend.course.infrastructure.persistence.LessonRepository lessons,
      com.skillproof.backend.certification.contract.CertificationOfferingQuery certifications) {
    this.certifications = certifications;
    this.modules = modules;
    this.lessons = lessons;
    this.courses = courses;
    this.versions = versions;
    this.offers = offers;
  }

  public record Summary(
      UUID id,
      UUID versionId,
      int versionNo,
      UUID organizationId,
      String slug,
      String title,
      String summary,
      long priceVnd,
      long certificationPriceVnd,
      UUID certificationProgramId,
      String domainTag,
      String difficulty,
      List<String> skills,
      String prerequisiteText) {}

  private Summary summary(CourseEntity course, CourseVersionEntity version) {
    return new Summary(
        course.getId(),
        version.getId(),
        version.getVersionNo(),
        course.getOrganizationId(),
        course.getSlug(),
        version.getPublishedTitle(),
        version.getPublishedSummary(),
        offers.offer(ProductType.COURSE, version.getId()).priceVnd(),
        0, // Certificate issuance is bundled with course access.
        certifications.offeringForVersion(version.getId()).map(o -> o.programId()).orElse(null),
        version.getDomainTag(),
        version.getDifficulty(),
        version.getSkills(),
        version.getPrerequisiteText());
  }

  public List<Summary> discover(int page, int size) {
    return search("", "", "", page, size).content();
  }

  public com.skillproof.backend.common.api.PageResult<Summary> search(
      String query, String domain, String difficulty, int page, int size) {
    var normalized = query.trim().toLowerCase(java.util.Locale.ROOT);
    var publicRows =
        courses
            .findAll(
                org.springframework.data.domain.Sort.by("createdAt")
                    .descending()
                    .and(org.springframework.data.domain.Sort.by("id")))
            .stream()
            .flatMap(
                course ->
                    versions
                        .findFirstByCourseIdAndStatusOrderByVersionNoDesc(
                            course.getId(), "PUBLISHED")
                        .stream()
                        .filter(
                            v -> {
                              var offer = offers.offer(ProductType.COURSE, v.getId());
                              return discoverable(v.getId());
                            })
                        .map(v -> summary(course, v)))
            .filter(
                c ->
                    (c.title() + " " + c.summary() + " " + String.join(" ", c.skills()))
                        .toLowerCase(java.util.Locale.ROOT)
                        .contains(normalized))
            .filter(c -> domain.isBlank() || domain.equals(c.domainTag()))
            .filter(c -> difficulty.isBlank() || difficulty.equals(c.difficulty()))
            .toList();
    return com.skillproof.backend.common.api.PageResult.of(publicRows, page, size);
  }

  public List<Summary> organization(UUID organization, int page, int size) {
    return courses.findByOrganizationIdOrderByCreatedAtDesc(organization).stream()
        .flatMap(
            c ->
                versions
                    .findFirstByCourseIdAndStatusOrderByVersionNoDesc(c.getId(), "PUBLISHED")
                    .stream()
                    .filter(
                        v -> {
                          var offer = offers.offer(ProductType.COURSE, v.getId());
                          return discoverable(v.getId());
                        })
                    .map(v -> summary(c, v)))
        .skip((long) Math.max(0, page) * Math.min(100, Math.max(1, size)))
        .limit(Math.min(100, Math.max(1, size)))
        .toList();
  }

  public Summary publicDetail(UUID id) {
    var course =
        courses
            .findById(id)
            .orElseThrow(
                () -> new NotFoundException("COURSE_NOT_FOUND", "Published course not found"));
    var version =
        versions
            .findFirstByCourseIdAndStatusOrderByVersionNoDesc(id, "PUBLISHED")
            .orElseThrow(
                () -> new NotFoundException("COURSE_NOT_FOUND", "Published course not found"));
    var offer = offers.offer(ProductType.COURSE, version.getId());
    if (!discoverable(version.getId())) {
      throw new NotFoundException("COURSE_NOT_FOUND", "Published course not found");
    }
    return summary(course, version);
  }

  public record LessonSummary(UUID id, int position, String title) {}

  public record ModuleSummary(UUID id, int position, String title, List<LessonSummary> lessons) {}

  public List<ModuleSummary> syllabus(UUID courseId) {
    UUID version = publicDetail(courseId).versionId();
    return modules.findByVersionIdOrderByPosition(version).stream()
        .map(
            m ->
                new ModuleSummary(
                    m.getId(),
                    m.getPosition(),
                    m.getTitle(),
                    lessons.findByModuleIdOrderByPosition(m.getId()).stream()
                        .map(l -> new LessonSummary(l.getId(), l.getPosition(), l.getTitle()))
                        .toList()))
        .toList();
  }
}
