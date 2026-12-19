package com.bprr.lms.assessment.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "assessments")
class Assessment extends BaseEntity {
    enum Type { QUIZ, EXAM, ASSIGNMENT }

    @Column(name = "course_id") UUID courseId;
    @Column(name = "lesson_id") UUID lessonId;
    String title;
    String description;
    @Enumerated(EnumType.STRING) Type type;
    @Column(name = "pass_percent") int passPercent = 70;
    @Column(name = "time_limit_minutes") Integer timeLimitMinutes;
    @Column(name = "max_attempts") int maxAttempts = 3;
    @Column(name = "required_for_completion") boolean requiredForCompletion = true;
    boolean published;

    @OneToMany(mappedBy = "assessment", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    List<Question> questions = new ArrayList<>();

    protected Assessment() {}

    Assessment(UUID courseId, UUID lessonId, String title, Type type) {
        this.courseId = courseId;
        this.lessonId = lessonId;
        this.title = title;
        this.type = type;
    }

    int maxScore() { return questions.stream().mapToInt(q -> q.points).sum(); }

    boolean autoGradable() {
        return type != Type.ASSIGNMENT && questions.stream().allMatch(q -> q.type != Question.Type.SHORT_TEXT);
    }
}

@Entity
@Table(name = "questions")
class Question extends BaseEntity {
    enum Type { SINGLE_CHOICE, MULTIPLE_CHOICE, TRUE_FALSE, SHORT_TEXT }

    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "assessment_id") Assessment assessment;
    @Enumerated(EnumType.STRING) Type type;
    String prompt;
    String explanation;
    int points = 1;
    int position;

    @OneToMany(mappedBy = "question", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    List<AnswerOption> options = new ArrayList<>();

    protected Question() {}

    Question(Assessment a, Type type, String prompt, String explanation, int points, int position) {
        this.assessment = a;
        this.type = type;
        this.prompt = prompt;
        this.explanation = explanation;
        this.points = points;
        this.position = position;
    }
}

@Entity
@Table(name = "answer_options")
class AnswerOption {
    @Id UUID id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "question_id") Question question;
    String text;
    boolean correct;
    int position;

    protected AnswerOption() {}

    AnswerOption(UUID id, Question q, String text, boolean correct, int position) {
        this.id = id;
        this.question = q;
        this.text = text;
        this.correct = correct;
        this.position = position;
    }
}

@Entity
@Table(name = "submissions")
class Submission extends BaseEntity {
    enum Status { GRADED, PENDING_REVIEW }

    @Column(name = "assessment_id") UUID assessmentId;
    @Column(name = "user_id") UUID userId;
    @Column(name = "course_id") UUID courseId;
    @Column(name = "attempt_no") int attemptNo;
    @JdbcTypeCode(SqlTypes.JSON) String answers;
    Integer score;
    @Column(name = "max_score") Integer maxScore;
    Integer percent;
    Boolean passed;
    @Enumerated(EnumType.STRING) Status status;
    String feedback;
    @Column(name = "graded_by") UUID gradedBy;
    @Column(name = "submitted_at") Instant submittedAt;
    @Column(name = "graded_at") Instant gradedAt;

    protected Submission() {}

    Submission(UUID assessmentId, UUID userId, UUID courseId, int attemptNo, String answers) {
        this.assessmentId = assessmentId;
        this.userId = userId;
        this.courseId = courseId;
        this.attemptNo = attemptNo;
        this.answers = answers;
        this.submittedAt = Instant.now();
        this.status = Status.PENDING_REVIEW;
    }

    void grade(int score, int maxScore, int passPercent, String feedback, UUID gradedBy) {
        this.score = score;
        this.maxScore = maxScore;
        this.percent = maxScore == 0 ? 100 : (int) Math.floor(score * 100.0 / maxScore);
        this.passed = this.percent >= passPercent;
        this.feedback = feedback;
        this.gradedBy = gradedBy;
        this.status = Status.GRADED;
        this.gradedAt = Instant.now();
    }
}

@Entity
@Table(name = "certificates")
class Certificate extends BaseEntity {
    String serial;
    @Column(name = "user_id") UUID userId;
    @Column(name = "course_id") UUID courseId;
    @Column(name = "learner_name") String learnerName;
    @Column(name = "course_title") String courseTitle;
    @Column(name = "instructor_name") String instructorName;
    @Column(name = "issued_at") Instant issuedAt;
    @Column(name = "revoked_at") Instant revokedAt;

    protected Certificate() {}

    Certificate(String serial, UUID userId, UUID courseId, String learnerName, String courseTitle, String instructorName) {
        this.serial = serial;
        this.userId = userId;
        this.courseId = courseId;
        this.learnerName = learnerName;
        this.courseTitle = courseTitle;
        this.instructorName = instructorName;
        this.issuedAt = Instant.now();
    }
}
