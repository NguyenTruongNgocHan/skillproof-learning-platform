package com.skillproof.backend.course.api;

import com.skillproof.backend.course.api.model.CourseCreateRequest;
import com.skillproof.backend.course.api.model.CourseVersionCreateRequest;
import com.skillproof.backend.course.api.model.LessonCreateRequest;
import com.skillproof.backend.course.api.model.LessonResourceCreateRequest;
import com.skillproof.backend.course.api.model.ModuleCreateRequest;
import com.skillproof.backend.course.api.model.CourseSkillsRequest;
import com.skillproof.backend.course.application.CourseAuthoringService;
import com.skillproof.backend.course.application.CourseReviewService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CourseAuthoringController {
  private final CourseAuthoringService authoring;
  private final CourseReviewService review;

  public CourseAuthoringController(CourseAuthoringService authoring, CourseReviewService review) {
    this.authoring = authoring;
    this.review = review;
  }

  @PostMapping("/courses")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> create(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestBody CourseCreateRequest request) {
    return authoring.create(actor, request.toValues());
  }

  @PutMapping("/courses/{courseId}")
  public Map<String,Object> updateCourse(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID courseId, @RequestBody Map<String,Object> body) {
    authoring.updateCourse(actor, courseId, body);
    return Map.of("updated", true);
  }

  @PostMapping("/courses/{courseId}/archive")
  public Map<String,Object> archiveCourse(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID courseId) {
    authoring.archiveCourse(actor, courseId);
    return Map.of("courseId", courseId, "status", "ARCHIVED");
  }

  @PostMapping("/courses/{courseId}/versions")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> createVersion(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID courseId, @RequestBody CourseVersionCreateRequest request) {
    return authoring.createVersion(actor, courseId, request.toValues());
  }

  @PostMapping("/course-versions/{versionId}/modules")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> createModule(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID versionId, @RequestBody ModuleCreateRequest request) {
    return Map.of("id", authoring.createModule(actor, versionId, request.toValues()));
  }

  @PostMapping("/course-modules/{moduleId}/lessons")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> createLesson(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID moduleId, @RequestBody LessonCreateRequest request) {
    return authoring.createLesson(actor, moduleId, request.toValues());
  }

  @PostMapping("/course-lessons/{lessonId}/resources")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> addLessonResource(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID lessonId, @RequestBody LessonResourceCreateRequest request) {
    authoring.addResource(actor, lessonId, request.toValues());
    return Map.of("created", true);
  }

  @PostMapping("/course-versions/{versionId}/submit-review")
  public Map<String, Object> submitForReview(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID versionId) {
    review.submit(actor, versionId);
    return Map.of("status", "PENDING_REVIEW");
  }

  @GetMapping("/me/courses")
  public java.util.List<Map<String,Object>> myCourses(@AuthenticationPrincipal AuthenticatedActor actor) {
    return authoring.myCourses(actor);
  }

  @GetMapping("/courses/{courseId}/authoring")
  public Map<String,Object> authoringDetail(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID courseId) {
    return authoring.authoringDetail(actor,courseId);
  }

  @PutMapping("/course-versions/{versionId}")
  public Map<String,Object> updateVersion(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID versionId,@RequestBody Map<String,Object> body) {
    authoring.updateVersion(actor,versionId,body); return Map.of("updated",true);
  }

  @DeleteMapping("/course-versions/{versionId}")
  public Map<String,Object> deleteDraftVersion(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID versionId) {
    authoring.deleteDraftVersion(actor,versionId); return Map.of("deleted",true);
  }

  @PutMapping("/course-modules/{moduleId}")
  public Map<String,Object> updateModule(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID moduleId,@RequestBody Map<String,Object> body) {
    authoring.updateModule(actor,moduleId,body); return Map.of("updated",true);
  }

  @DeleteMapping("/course-modules/{moduleId}")
  public Map<String,Object> deleteModule(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID moduleId) {
    authoring.deleteModule(actor,moduleId); return Map.of("deleted",true);
  }

  @PutMapping("/course-lessons/{lessonId}")
  public Map<String,Object> updateLesson(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID lessonId,@RequestBody Map<String,Object> body) {
    authoring.updateLesson(actor,lessonId,body); return Map.of("updated",true);
  }

  @DeleteMapping("/course-lessons/{lessonId}")
  public Map<String,Object> deleteLesson(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID lessonId) {
    authoring.deleteLesson(actor,lessonId); return Map.of("deleted",true);
  }

  @PutMapping("/course-lesson-resources/{resourceLinkId}")
  public Map<String,Object> updateLessonResource(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID resourceLinkId,@RequestBody Map<String,Object> body) {
    authoring.updateLessonResource(actor,resourceLinkId,body); return Map.of("updated",true);
  }

  @DeleteMapping("/course-lesson-resources/{resourceLinkId}")
  public Map<String,Object> deleteLessonResource(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID resourceLinkId) {
    authoring.deleteLessonResource(actor,resourceLinkId); return Map.of("deleted",true);
  }

  @PutMapping("/course-versions/{versionId}/module-order")
  public Map<String,Object> reorderModules(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID versionId,@RequestBody Map<String,List<UUID>> request) {
    authoring.reorderModules(actor,versionId,request.get("moduleIds")); return Map.of("updated",true);
  }

  @PutMapping("/course-versions/{versionId}/skills")
  public Map<String,Object> replaceVersionSkills(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID versionId, @RequestBody CourseSkillsRequest request) {
    return Map.of("skills", authoring.replaceVersionSkills(actor, versionId, request));
  }

  @GetMapping("/course-versions/{versionId}/skills")
  public Map<String,Object> versionSkills(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID versionId) {
    return Map.of("skills", authoring.versionSkills(actor, versionId));
  }

  @PutMapping("/course-modules/{moduleId}/lesson-order")
  public Map<String,Object> reorderLessons(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID moduleId,@RequestBody Map<String,List<UUID>> request) {
    authoring.reorderLessons(actor,moduleId,request.get("lessonIds")); return Map.of("updated",true);
  }

  @PutMapping("/course-lessons/{lessonId}/resource-order")
  public Map<String,Object> reorderLessonResources(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID lessonId,@RequestBody Map<String,List<UUID>> request) {
    authoring.reorderLessonResources(actor,lessonId,request.get("resourceLinkIds")); return Map.of("updated",true);
  }
}
