package com.bprr.lms.assessment.internal;

import com.bprr.lms.assessment.CertificateIssued;
import com.bprr.lms.assessment.SubmissionGraded;
import com.bprr.lms.catalog.CatalogApi;
import com.bprr.lms.catalog.CourseInfo;
import com.bprr.lms.identity.IdentityApi;
import com.bprr.lms.instructor.InstructorApi;
import com.bprr.lms.instructor.InstructorInfo;
import com.bprr.lms.learning.CourseLessonsCompleted;
import com.bprr.lms.learning.LearningApi;
import com.bprr.lms.shared.audit.Auditor;
import com.bprr.lms.shared.domain.Ids;
import com.bprr.lms.shared.error.ApiException;
import com.bprr.lms.shared.security.AuthenticatedUser;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.security.SecureRandom;
import java.util.*;
import java.util.stream.Collectors;

import static com.bprr.lms.assessment.internal.AssessmentController.*;

@Service
@Transactional
class AssessmentService {
    private static final char[] SERIAL_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AssessmentRepository assessments;
    private final SubmissionRepository submissions;
    private final CertificateRepository certificates;
    private final CatalogApi catalog;
    private final LearningApi learning;
    private final IdentityApi identity;
    private final InstructorApi instructors;
    private final ApplicationEventPublisher events;
    private final Auditor auditor;
    private final ObjectMapper json;

    AssessmentService(AssessmentRepository assessments, SubmissionRepository submissions, CertificateRepository certificates, CatalogApi catalog,
                      LearningApi learning, IdentityApi identity, InstructorApi instructors, ApplicationEventPublisher events, Auditor auditor,
                      ObjectMapper json) {
        this.assessments = assessments;
        this.submissions = submissions;
        this.certificates = certificates;
        this.catalog = catalog;
        this.learning = learning;
        this.identity = identity;
        this.instructors = instructors;
        this.events = events;
        this.auditor = auditor;
        this.json = json;
    }

    // ------------------------------------------------------------------ authoring

    Assessment editable(UUID assessmentId, AuthenticatedUser user) {
        Assessment a = assessments.findById(assessmentId).orElseThrow(() -> ApiException.notFound("Assessment", assessmentId));
        catalog.assertCanEdit(a.courseId, user.id(), user.isAdmin());
        return a;
    }

    Assessment create(UUID courseId, AuthenticatedUser user, AssessmentRequest req) {
        catalog.assertCanEdit(courseId, user.id(), user.isAdmin());
        if (req.lessonId() != null && catalog.findLesson(req.lessonId()).filter(l -> l.courseId().equals(courseId)).isEmpty())
            throw ApiException.badRequest("invalid_lesson", "Lesson does not belong to this course");
        Assessment a = new Assessment(courseId, req.lessonId(), req.title(), req.type());
        apply(a, req);
        return assessments.save(a);
    }

    Assessment update(UUID id, AuthenticatedUser user, AssessmentRequest req) {
        Assessment a = editable(id, user);
        a.title = req.title();
        apply(a, req);
        return a;
    }

    private static void apply(Assessment a, AssessmentRequest req) {
        a.description = req.description();
        if (req.passPercent() != null) a.passPercent = req.passPercent();
        a.timeLimitMinutes = req.timeLimitMinutes();
        if (req.maxAttempts() != null) a.maxAttempts = req.maxAttempts();
        if (req.requiredForCompletion() != null) a.requiredForCompletion = req.requiredForCompletion();
    }

    Assessment replaceQuestions(UUID id, AuthenticatedUser user, List<QuestionInput> input) {
        Assessment a = editable(id, user);
        a.questions.clear();
        assessments.flush();
        for (int i = 0; i < input.size(); i++) {
            QuestionInput qi = input.get(i);
            Question q = new Question(a, qi.type(), qi.prompt(), qi.explanation(), qi.points() == null ? 1 : qi.points(), i);
            if (qi.type() != Question.Type.SHORT_TEXT) {
                List<OptionInput> opts = qi.options() == null ? List.of() : qi.options();
                long correct = opts.stream().filter(OptionInput::correct).count();
                if (opts.size() < 2) throw ApiException.badRequest("invalid_question", "Question " + (i + 1) + " needs at least two options");
                if (correct == 0) throw ApiException.badRequest("invalid_question", "Question " + (i + 1) + " needs a correct option");
                if (qi.type() != Question.Type.MULTIPLE_CHOICE && correct != 1)
                    throw ApiException.badRequest("invalid_question", "Question " + (i + 1) + " must have exactly one correct option");
                for (int j = 0; j < opts.size(); j++) q.options.add(new AnswerOption(Ids.newId(), q, opts.get(j).text(), opts.get(j).correct(), j));
            }
            a.questions.add(q);
        }
        return a;
    }

    Assessment publish(UUID id, AuthenticatedUser user, boolean published) {
        Assessment a = editable(id, user);
        if (published && a.type != Assessment.Type.ASSIGNMENT && a.questions.isEmpty())
            throw ApiException.rule("no_questions", "Add questions before publishing");
        a.published = published;
        return a;
    }

    @Transactional(readOnly = true)
    List<Assessment> forCourseStudio(UUID courseId, AuthenticatedUser user) {
        catalog.assertCanEdit(courseId, user.id(), user.isAdmin());
        List<Assessment> list = assessments.findByCourseIdOrderByCreatedAtAsc(courseId);
        list.forEach(a -> a.questions.forEach(q -> q.options.size()));
        return list;
    }

    void delete(UUID id, AuthenticatedUser user) {
        assessments.delete(editable(id, user));
    }

    // ------------------------------------------------------------------ learner

    @Transactional(readOnly = true)
    List<LearnerAssessmentSummary> forCourse(AuthenticatedUser user, UUID courseId) {
        requireAccess(user, courseId);
        return assessments.findByCourseIdOrderByCreatedAtAsc(courseId).stream().filter(a -> a.published).map(a -> {
            var attempts = submissions.findByAssessmentIdAndUserIdOrderByAttemptNoDesc(a.getId(), user.id());
            Integer best = attempts.stream().map(s -> s.percent).filter(Objects::nonNull).max(Integer::compare).orElse(null);
            boolean passed = attempts.stream().anyMatch(s -> Boolean.TRUE.equals(s.passed));
            return new LearnerAssessmentSummary(a.getId(), a.lessonId, a.title, a.type.name(), a.passPercent, a.maxAttempts, attempts.size(),
                    best, passed, a.requiredForCompletion);
        }).toList();
    }

    private void requireAccess(AuthenticatedUser user, UUID courseId) {
        CourseInfo c = catalog.getCourse(courseId);
        if (!user.isAdmin() && !c.instructorId().equals(user.id()) && !learning.hasAccess(user.id(), courseId))
            throw ApiException.forbidden("Enrollment required");
    }

    @Transactional(readOnly = true)
    LearnerAssessment take(AuthenticatedUser user, UUID assessmentId) {
        Assessment a = assessments.findById(assessmentId).filter(x -> x.published).orElseThrow(() -> ApiException.notFound("Assessment", assessmentId));
        requireAccess(user, a.courseId);
        return new LearnerAssessment(a.getId(), a.courseId, a.title, a.description, a.type.name(), a.passPercent, a.timeLimitMinutes, a.maxAttempts,
                a.questions.stream().map(q -> new LearnerQuestion(q.getId(), q.type.name(), q.prompt, q.points,
                        q.options.stream().map(o -> new LearnerOption(o.id, o.text)).toList())).toList()); // never expose correct flags
    }

    SubmissionView submit(AuthenticatedUser user, UUID assessmentId, Map<UUID, List<String>> answers) {
        Assessment a = assessments.findById(assessmentId).filter(x -> x.published).orElseThrow(() -> ApiException.notFound("Assessment", assessmentId));
        if (!learning.hasAccess(user.id(), a.courseId)) throw ApiException.forbidden("Enrollment required");
        var previous = submissions.findByAssessmentIdAndUserIdOrderByAttemptNoDesc(assessmentId, user.id());
        if (previous.stream().anyMatch(s -> Boolean.TRUE.equals(s.passed))) throw ApiException.rule("already_passed", "Assessment already passed");
        if (previous.size() >= a.maxAttempts) throw ApiException.rule("attempts_exhausted", "No attempts remaining");
        Submission s = submissions.save(new Submission(assessmentId, user.id(), a.courseId, previous.size() + 1, json.writeValueAsString(answers)));
        if (a.autoGradable()) {
            int score = 0;
            for (Question q : a.questions) {
                Set<String> correct = q.options.stream().filter(o -> o.correct).map(o -> o.id.toString()).collect(Collectors.toSet());
                Set<String> given = new HashSet<>(answers.getOrDefault(q.getId(), List.of()));
                if (correct.equals(given)) score += q.points; // all-or-nothing per question
            }
            s.grade(score, a.maxScore(), a.passPercent, null, null);
            afterGrading(a, s);
        }
        return view(a, s, true);
    }

    @Transactional(readOnly = true)
    List<SubmissionView> mySubmissions(AuthenticatedUser user, UUID assessmentId) {
        Assessment a = assessments.findById(assessmentId).orElseThrow(() -> ApiException.notFound("Assessment", assessmentId));
        return submissions.findByAssessmentIdAndUserIdOrderByAttemptNoDesc(assessmentId, user.id()).stream().map(s -> view(a, s, false)).toList();
    }

    SubmissionView grade(UUID submissionId, AuthenticatedUser user, int score, String feedback) {
        Submission s = submissions.findById(submissionId).orElseThrow(() -> ApiException.notFound("Submission", submissionId));
        Assessment a = editable(s.assessmentId, user);
        int max = Math.max(a.maxScore(), 1);
        if (score < 0 || score > max) throw ApiException.badRequest("invalid_score", "Score must be between 0 and " + max);
        s.grade(score, max, a.passPercent, feedback, user.id());
        afterGrading(a, s);
        return view(a, s, false);
    }

    @Transactional(readOnly = true)
    List<SubmissionView> pendingReview(UUID assessmentId, AuthenticatedUser user) {
        Assessment a = editable(assessmentId, user);
        return submissions.findByAssessmentIdAndStatus(assessmentId, Submission.Status.PENDING_REVIEW,
                org.springframework.data.domain.PageRequest.of(0, 100)).stream().map(s -> view(a, s, false)).toList();
    }

    private SubmissionView view(Assessment a, Submission s, boolean withAnswers) {
        return new SubmissionView(s.getId(), a.getId(), s.userId, s.attemptNo, s.status.name(), s.score, s.maxScore, s.percent, s.passed, s.feedback,
                s.submittedAt, s.gradedAt, withAnswers ? s.answers : null);
    }

    private void afterGrading(Assessment a, Submission s) {
        events.publishEvent(new SubmissionGraded(s.getId(), s.userId, s.courseId, a.title, Boolean.TRUE.equals(s.passed), s.percent));
        if (Boolean.TRUE.equals(s.passed)) tryIssueCertificate(s.userId, s.courseId);
    }

    // ------------------------------------------------------------------ certificates

    @ApplicationModuleListener
    void on(CourseLessonsCompleted e) {
        tryIssueCertificate(e.userId(), e.courseId());
    }

    void tryIssueCertificate(UUID userId, UUID courseId) {
        if (certificates.findByUserIdAndCourseId(userId, courseId).isPresent()) return;
        if (!learning.allLessonsCompleted(userId, courseId)) return;
        Set<UUID> passed = submissions.findByUserIdAndCourseId(userId, courseId).stream().filter(s -> Boolean.TRUE.equals(s.passed))
                .map(s -> s.assessmentId).collect(Collectors.toSet());
        boolean requiredPassed = assessments.findByCourseIdOrderByCreatedAtAsc(courseId).stream()
                .filter(a -> a.published && a.requiredForCompletion).allMatch(a -> passed.contains(a.getId()));
        if (!requiredPassed) return;
        CourseInfo course = catalog.getCourse(courseId);
        String learner = identity.getUser(userId).displayName();
        String instructor = instructors.find(course.instructorId()).map(InstructorInfo::displayName).orElse("Instructor");
        Certificate c = certificates.save(new Certificate(newSerial(), userId, courseId, learner, course.title(), instructor));
        auditor.record("certificate.issued", "certificate", c.getId(), c.serial);
        events.publishEvent(new CertificateIssued(c.getId(), userId, courseId, c.serial, course.title()));
    }

    private String newSerial() {
        for (int attempt = 0; attempt < 5; attempt++) {
            StringBuilder sb = new StringBuilder("LMS-");
            for (int i = 0; i < 12; i++) {
                if (i > 0 && i % 4 == 0) sb.append('-');
                sb.append(SERIAL_ALPHABET[RANDOM.nextInt(SERIAL_ALPHABET.length)]);
            }
            if (certificates.findBySerial(sb.toString()).isEmpty()) return sb.toString();
        }
        throw new IllegalStateException("Could not allocate certificate serial");
    }

    @Transactional(readOnly = true)
    List<CertificateView> myCertificates(UUID userId) {
        return certificates.findByUserIdOrderByIssuedAtDesc(userId).stream().map(AssessmentService::cert).toList();
    }

    @Transactional(readOnly = true)
    CertificateView verify(String serial) {
        return certificates.findBySerial(serial.toUpperCase(Locale.ROOT)).map(AssessmentService::cert)
                .orElseThrow(() -> ApiException.notFound("Certificate", serial));
    }

    static CertificateView cert(Certificate c) {
        return new CertificateView(c.getId(), c.serial, c.courseId, c.learnerName, c.courseTitle, c.instructorName, c.issuedAt, c.revokedAt == null);
    }
}
