package com.bprr.lms.assessment.internal;

import com.bprr.lms.shared.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@Tag(name = "Assessments & certificates")
class AssessmentController {
    private final AssessmentService service;

    AssessmentController(AssessmentService service) {
        this.service = service;
    }

    record AssessmentRequest(@NotBlank @Size(max = 200) String title, @Size(max = 5000) String description, @NotNull Assessment.Type type,
                             UUID lessonId, @Min(0) @Max(100) Integer passPercent, @Min(1) @Max(600) Integer timeLimitMinutes,
                             @Min(1) @Max(20) Integer maxAttempts, Boolean requiredForCompletion) {}

    record OptionInput(@NotBlank @Size(max = 1000) String text, boolean correct) {}

    record QuestionInput(@NotNull Question.Type type, @NotBlank @Size(max = 5000) String prompt, @Size(max = 5000) String explanation,
                         @Min(1) @Max(100) Integer points, @Size(max = 10) List<@Valid OptionInput> options) {}

    record QuestionsRequest(@NotNull @Size(max = 200) List<@Valid QuestionInput> questions) {}

    record StudioOption(UUID id, String text, boolean correct) {}

    record StudioQuestion(UUID id, String type, String prompt, String explanation, int points, List<StudioOption> options) {}

    record StudioAssessment(UUID id, UUID courseId, UUID lessonId, String title, String description, String type, int passPercent,
                            Integer timeLimitMinutes, int maxAttempts, boolean requiredForCompletion, boolean published, List<StudioQuestion> questions) {
        static StudioAssessment of(Assessment a) {
            return new StudioAssessment(a.getId(), a.courseId, a.lessonId, a.title, a.description, a.type.name(), a.passPercent, a.timeLimitMinutes,
                    a.maxAttempts, a.requiredForCompletion, a.published, a.questions.stream().map(q -> new StudioQuestion(q.getId(), q.type.name(), q.prompt,
                    q.explanation, q.points, q.options.stream().map(o -> new StudioOption(o.id, o.text, o.correct)).toList())).toList());
        }
    }

    record LearnerOption(UUID id, String text) {}

    record LearnerQuestion(UUID id, String type, String prompt, int points, List<LearnerOption> options) {}

    record LearnerAssessment(UUID id, UUID courseId, String title, String description, String type, int passPercent, Integer timeLimitMinutes,
                             int maxAttempts, List<LearnerQuestion> questions) {}

    record LearnerAssessmentSummary(UUID id, UUID lessonId, String title, String type, int passPercent, int maxAttempts, int attemptsUsed,
                                    Integer bestPercent, boolean passed, boolean required) {}

    /** answers: questionId -> selected option ids (choice questions) or a single free-text answer. */
    record SubmitRequest(@NotNull @Size(max = 200) Map<UUID, @Size(max = 10) List<@Size(max = 10000) String>> answers) {}

    record SubmissionView(UUID id, UUID assessmentId, UUID userId, int attemptNo, String status, Integer score, Integer maxScore, Integer percent,
                          Boolean passed, String feedback, Instant submittedAt, Instant gradedAt, String answers) {}

    record GradeRequest(@Min(0) int score, @Size(max = 5000) String feedback) {}

    record CertificateView(UUID id, String serial, UUID courseId, String learnerName, String courseTitle, String instructorName,
                           Instant issuedAt, boolean valid) {}

    // studio
    @GetMapping("/api/v1/studio/courses/{courseId}/assessments")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    List<StudioAssessment> list(@PathVariable UUID courseId, @AuthenticationPrincipal AuthenticatedUser user) {
        return service.forCourseStudio(courseId, user).stream().map(StudioAssessment::of).toList();
    }

    @PostMapping("/api/v1/studio/courses/{courseId}/assessments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    StudioAssessment create(@PathVariable UUID courseId, @Valid @RequestBody AssessmentRequest req, @AuthenticationPrincipal AuthenticatedUser user) {
        return StudioAssessment.of(service.create(courseId, user, req));
    }

    @PutMapping("/api/v1/studio/assessments/{id}")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    StudioAssessment update(@PathVariable UUID id, @Valid @RequestBody AssessmentRequest req, @AuthenticationPrincipal AuthenticatedUser user) {
        return StudioAssessment.of(service.update(id, user, req));
    }

    @PutMapping("/api/v1/studio/assessments/{id}/questions")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    StudioAssessment questions(@PathVariable UUID id, @Valid @RequestBody QuestionsRequest req, @AuthenticationPrincipal AuthenticatedUser user) {
        return StudioAssessment.of(service.replaceQuestions(id, user, req.questions()));
    }

    @PostMapping("/api/v1/studio/assessments/{id}/publish")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    StudioAssessment publish(@PathVariable UUID id, @RequestParam(defaultValue = "true") boolean published, @AuthenticationPrincipal AuthenticatedUser user) {
        return StudioAssessment.of(service.publish(id, user, published));
    }

    @DeleteMapping("/api/v1/studio/assessments/{id}")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    ResponseEntity<Void> delete(@PathVariable UUID id, @AuthenticationPrincipal AuthenticatedUser user) {
        service.delete(id, user);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/studio/assessments/{id}/submissions")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    List<SubmissionView> pending(@PathVariable UUID id, @AuthenticationPrincipal AuthenticatedUser user) {
        return service.pendingReview(id, user);
    }

    @PostMapping("/api/v1/studio/submissions/{id}/grade")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    SubmissionView grade(@PathVariable UUID id, @Valid @RequestBody GradeRequest req, @AuthenticationPrincipal AuthenticatedUser user) {
        return service.grade(id, user, req.score(), req.feedback());
    }

    // learner
    @GetMapping("/api/v1/learn/courses/{courseId}/assessments")
    List<LearnerAssessmentSummary> forCourse(@PathVariable UUID courseId, @AuthenticationPrincipal AuthenticatedUser user) {
        return service.forCourse(user, courseId);
    }

    @GetMapping("/api/v1/learn/assessments/{id}")
    LearnerAssessment take(@PathVariable UUID id, @AuthenticationPrincipal AuthenticatedUser user) {
        return service.take(user, id);
    }

    @PostMapping("/api/v1/learn/assessments/{id}/submissions")
    @ResponseStatus(HttpStatus.CREATED)
    SubmissionView submit(@PathVariable UUID id, @Valid @RequestBody SubmitRequest req, @AuthenticationPrincipal AuthenticatedUser user) {
        return service.submit(user, id, req.answers());
    }

    @GetMapping("/api/v1/learn/assessments/{id}/submissions")
    List<SubmissionView> mine(@PathVariable UUID id, @AuthenticationPrincipal AuthenticatedUser user) {
        return service.mySubmissions(user, id);
    }

    @GetMapping("/api/v1/me/certificates")
    List<CertificateView> certificates(@AuthenticationPrincipal AuthenticatedUser user) {
        return service.myCertificates(user.id());
    }

    @GetMapping("/api/v1/certificates/verify/{serial}")
    CertificateView verify(@PathVariable String serial) {
        return service.verify(serial);
    }
}
