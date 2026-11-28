package com.skillproof.backend.course.api;

import com.skillproof.backend.course.application.CourseFeedbackService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CourseFeedbackController {
  private final CourseFeedbackService feedback;
  public CourseFeedbackController(CourseFeedbackService feedback){this.feedback=feedback;}

  @GetMapping("/courses/{courseId}/feedback")
  public Map<String,Object> publicFeedback(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID courseId,@RequestParam(defaultValue="20") int limit,
      @RequestParam(defaultValue="0") int offset){return feedback.publicFeedback(actor,courseId,limit,offset);}

  @PostMapping("/courses/{courseId}/reviews") @ResponseStatus(HttpStatus.CREATED)
  public Map<String,Object> createReview(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID courseId,@RequestBody Map<String,Object> body){return Map.of("reviewId",feedback.createReview(actor,courseId,body));}
  @PutMapping("/me/course-reviews/{reviewId}")
  public Map<String,Object> updateReview(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID reviewId,@RequestBody Map<String,Object> body){feedback.updateReview(actor,reviewId,body);return Map.of("updated",true);}
  @DeleteMapping("/me/course-reviews/{reviewId}") @ResponseStatus(HttpStatus.NO_CONTENT)
  public void deleteReview(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID reviewId){feedback.deleteReview(actor,reviewId);}

  @PostMapping("/courses/{courseId}/comments") @ResponseStatus(HttpStatus.CREATED)
  public Map<String,Object> createComment(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID courseId,@RequestBody Map<String,Object> body){return Map.of("commentId",feedback.createComment(actor,courseId,body));}
  @PutMapping("/me/course-comments/{commentId}")
  public Map<String,Object> updateComment(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID commentId,@RequestBody Map<String,Object> body){feedback.updateComment(actor,commentId,body);return Map.of("updated",true);}
  @DeleteMapping("/me/course-comments/{commentId}") @ResponseStatus(HttpStatus.NO_CONTENT)
  public void deleteComment(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID commentId){feedback.deleteComment(actor,commentId);}
  @PostMapping("/courses/{courseId}/feedback-reports") @ResponseStatus(HttpStatus.CREATED)
  public Map<String,Object> report(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID courseId,@RequestBody Map<String,Object> body){return Map.of("reportId",feedback.report(actor,courseId,body));}

  @GetMapping("/admin/course-feedback-reports")
  public List<Map<String,Object>> reportQueue(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestParam(required=false) String status,@RequestParam(defaultValue="50") int limit,
      @RequestParam(defaultValue="0") int offset){return feedback.reportQueue(actor,status,limit,offset);}
  @PostMapping("/admin/course-feedback-reports/{reportId}/decision")
  public Map<String,Object> decideReport(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID reportId,@RequestBody Map<String,Object> body){feedback.decideReport(actor,reportId,body);return Map.of("decided",true);}
}
