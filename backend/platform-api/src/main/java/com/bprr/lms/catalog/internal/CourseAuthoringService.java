package com.bprr.lms.catalog.internal;

import com.bprr.lms.catalog.*;
import com.bprr.lms.catalog.internal.CatalogViews.*;
import com.bprr.lms.governance.GovernanceApi;
import com.bprr.lms.instructor.InstructorApi;
import com.bprr.lms.media.*;
import com.bprr.lms.shared.audit.Auditor;
import com.bprr.lms.shared.domain.Ids;
import com.bprr.lms.shared.domain.Slugs;
import com.bprr.lms.shared.error.ApiException;
import com.bprr.lms.shared.security.AuthenticatedUser;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional
class CourseAuthoringService {
    static final long MIN_PAID_PRICE_MINOR = 4_900;    // INR 49
    static final long MAX_PRICE_MINOR = 5_000_000;     // INR 50,000

    private final CourseRepository courses;
    private final SectionRepository sections;
    private final LessonRepository lessons;
    private final CategoryRepository categories;
    private final CourseResourceRepository resources;
    private final CourseVersionRepository versions;
    private final InstructorApi instructors;
    private final MediaApi media;
    private final GovernanceApi governance;
    private final CatalogService catalog;
    private final ApplicationEventPublisher events;
    private final Auditor auditor;
    private final ObjectMapper json;

    CourseAuthoringService(CourseRepository courses, SectionRepository sections, LessonRepository lessons, CategoryRepository categories,
                           CourseResourceRepository resources, CourseVersionRepository versions, InstructorApi instructors, MediaApi media,
                           GovernanceApi governance, CatalogService catalog, ApplicationEventPublisher events, Auditor auditor, ObjectMapper json) {
        this.courses = courses;
        this.sections = sections;
        this.lessons = lessons;
        this.categories = categories;
        this.resources = resources;
        this.versions = versions;
        this.instructors = instructors;
        this.media = media;
        this.governance = governance;
        this.catalog = catalog;
        this.events = events;
        this.auditor = auditor;
        this.json = json;
    }

    // ------------------------------------------------------------------ helpers

    Course editable(UUID courseId, AuthenticatedUser user) {
        Course c = courses.findById(courseId).orElseThrow(() -> ApiException.notFound("Course", courseId));
        if (!user.isAdmin() && !c.getInstructorId().equals(user.id())) throw ApiException.notFound("Course", courseId);
        return c;
    }

    private void changed(Course c) {
        events.publishEvent(new CourseChanged(c.getId()));
    }

    private static void validatePrice(Long price) {
        if (price == null) return;
        if (price != 0 && (price < MIN_PAID_PRICE_MINOR || price > MAX_PRICE_MINOR))
            throw ApiException.badRequest("invalid_price", "Price must be 0 (free) or between " + MIN_PAID_PRICE_MINOR + " and " + MAX_PRICE_MINOR + " minor units");
    }

    private void validateCategory(UUID categoryId) {
        if (categoryId != null && !categories.existsById(categoryId)) throw ApiException.badRequest("invalid_category", "Unknown category");
    }

    // ------------------------------------------------------------------ courses

    Course create(AuthenticatedUser user, StudioCourseController.CreateCourseRequest req) {
        if (!instructors.isApproved(user.id())) throw ApiException.forbidden("Only approved instructors can create courses");
        validateCategory(req.categoryId());
        validatePrice(req.priceMinor());
        String slug = Slugs.slugify(req.title());
        if (courses.existsBySlug(slug)) slug = slug + "-" + Ids.newId().toString().substring(30);
        Course c = new Course(user.id(), slug, req.title());
        c.edit(null, req.subtitle(), req.description(), req.language(), req.level(), req.categoryId(), req.priceMinor(), req.subscriptionEligible(), null, null);
        courses.save(c);
        sections.save(new CourseSection(c.getId(), "Introduction", 0));
        auditor.record("course.created", "course", c.getId(), c.getTitle());
        return c;
    }

    Course update(UUID courseId, AuthenticatedUser user, StudioCourseController.UpdateCourseRequest req) {
        Course c = editable(courseId, user);
        validateCategory(req.categoryId());
        validatePrice(req.priceMinor());
        if (c.getStatus() == Course.Status.PUBLISHED && req.priceMinor() != null && req.priceMinor() != c.getPriceMinor())
            auditor.record("course.price_changed", "course", courseId, c.getPriceMinor() + " -> " + req.priceMinor());
        c.edit(req.title(), req.subtitle(), req.description(), req.language(), req.level(), req.categoryId(), req.priceMinor(),
                req.subscriptionEligible(), req.requirements(), req.outcomes());
        changed(c);
        return c;
    }

    void delete(UUID courseId, AuthenticatedUser user) {
        Course c = editable(courseId, user);
        if (c.getPublishedVersion() > 0 || c.getStatus() == Course.Status.PUBLISHED || c.getEnrollmentCount() > 0)
            throw ApiException.rule("course_has_history", "Published courses cannot be deleted; unpublish (archive) instead");
        lessons.findByCourseId(courseId).stream().map(Lesson::getMediaAssetId).filter(Objects::nonNull).forEach(media::retire);
        courses.delete(c);
        auditor.record("course.deleted", "course", courseId, c.getTitle());
    }

    @Transactional(readOnly = true)
    Page<Course> mine(UUID instructorId, Course.Status status, Pageable pageable) {
        return status == null ? courses.findByInstructorId(instructorId, pageable) : courses.findByInstructorIdAndStatus(instructorId, status, pageable);
    }

    @Transactional(readOnly = true)
    StudioCourse studioView(Course c) {
        Map<UUID, List<Lesson>> bySection = lessons.findByCourseId(c.getId()).stream().collect(Collectors.groupingBy(Lesson::getSectionId));
        Map<UUID, List<CourseResource>> resByLesson = resources.findByCourseId(c.getId()).stream()
                .filter(r -> r.getLessonId() != null).collect(Collectors.groupingBy(CourseResource::getLessonId));
        List<StudioSection> secs = sections.findByCourseIdOrderByPositionAsc(c.getId()).stream().map(s -> new StudioSection(s.getId(), s.getTitle(),
                s.getPosition(), bySection.getOrDefault(s.getId(), List.of()).stream().sorted(Comparator.comparingInt(Lesson::getPosition))
                .map(l -> new StudioLesson(l.getId(), l.getTitle(), l.getType().name(), l.getPosition(), l.isPreview(), l.getMediaAssetId(),
                        l.getStatus().name(), l.getDurationSeconds(), l.getArticleBody(),
                        resByLesson.getOrDefault(l.getId(), List.of()).stream().map(r -> new StudioResource(r.getId(), r.getMediaAssetId(), r.getTitle())).toList()))
                .toList())).toList();
        return new StudioCourse(c.getId(), c.getSlug(), c.getTitle(), c.getSubtitle(), c.getDescription(), c.getLanguage(), c.getLevel().name(),
                c.getCategoryId(), c.getPriceMinor(), c.getCurrency(), c.isSubscriptionEligible(), c.getStatus().name(), c.getRejectionReason(),
                c.getThumbnailAssetId(), catalog.thumbnail(c), c.getPromoAssetId(), c.getRequirements(), c.getOutcomes(), c.getPublishedVersion(),
                c.getSubmittedAt(), c.getPublishedAt(), c.getEnrollmentCount(), c.getRatingAvg().doubleValue(), c.getDurationSeconds(),
                c.getUpdatedAt(), secs);
    }

    // ------------------------------------------------------------------ curriculum

    CourseSection addSection(UUID courseId, AuthenticatedUser user, String title) {
        Course c = editable(courseId, user);
        if (c.getStatus() == Course.Status.IN_REVIEW) throw ApiException.rule("in_review", "Course is under review");
        CourseSection s = sections.save(new CourseSection(courseId, title, (int) sections.countByCourseId(courseId)));
        changed(c);
        return s;
    }

    CourseSection section(UUID sectionId, AuthenticatedUser user) {
        CourseSection s = sections.findById(sectionId).orElseThrow(() -> ApiException.notFound("Section", sectionId));
        editable(s.getCourseId(), user);
        return s;
    }

    void renameSection(UUID sectionId, AuthenticatedUser user, String title) {
        CourseSection s = section(sectionId, user);
        s.rename(title);
        events.publishEvent(new CourseChanged(s.getCourseId()));
    }

    void deleteSection(UUID sectionId, AuthenticatedUser user) {
        CourseSection s = section(sectionId, user);
        if (lessons.countBySectionId(sectionId) > 0) throw ApiException.rule("section_not_empty", "Move or delete the section's lessons first");
        sections.delete(s);
        events.publishEvent(new CourseChanged(s.getCourseId()));
    }

    void reorderSections(UUID courseId, AuthenticatedUser user, List<UUID> orderedIds) {
        Course c = editable(courseId, user);
        List<CourseSection> current = sections.findByCourseIdOrderByPositionAsc(courseId);
        if (current.size() != orderedIds.size() || !current.stream().map(CourseSection::getId).collect(Collectors.toSet()).equals(new HashSet<>(orderedIds)))
            throw ApiException.badRequest("invalid_order", "Order must list every section exactly once");
        Map<UUID, CourseSection> byId = current.stream().collect(Collectors.toMap(CourseSection::getId, s -> s));
        for (int i = 0; i < orderedIds.size(); i++) byId.get(orderedIds.get(i)).moveTo(i);
        changed(c);
    }

    Lesson addLesson(UUID sectionId, AuthenticatedUser user, String title, Lesson.Type type) {
        CourseSection s = section(sectionId, user);
        Lesson l = lessons.save(new Lesson(s.getCourseId(), sectionId, title, type, (int) lessons.countBySectionId(sectionId)));
        events.publishEvent(new CourseChanged(s.getCourseId()));
        return l;
    }

    Lesson lesson(UUID lessonId, AuthenticatedUser user) {
        Lesson l = lessons.findById(lessonId).orElseThrow(() -> ApiException.notFound("Lesson", lessonId));
        editable(l.getCourseId(), user);
        return l;
    }

    Lesson updateLesson(UUID lessonId, AuthenticatedUser user, StudioCourseController.UpdateLessonRequest req) {
        Lesson l = lesson(lessonId, user);
        if (req.articleBody() != null && l.getType() != Lesson.Type.ARTICLE)
            throw ApiException.badRequest("not_article", "Only ARTICLE lessons have a body");
        l.edit(req.title(), req.preview(), req.articleBody(), req.durationSeconds());
        recomputeDuration(l.getCourseId());
        events.publishEvent(new CourseChanged(l.getCourseId()));
        return l;
    }

    void deleteLesson(UUID lessonId, AuthenticatedUser user) {
        Lesson l = lesson(lessonId, user);
        if (l.getMediaAssetId() != null) media.retire(l.getMediaAssetId());
        resources.findByLessonId(lessonId).forEach(r -> media.retire(r.getMediaAssetId()));
        lessons.delete(l);
        lessons.flush();
        renumber(l.getSectionId());
        recomputeDuration(l.getCourseId());
        events.publishEvent(new CourseChanged(l.getCourseId()));
    }

    void reorderLessons(UUID sectionId, AuthenticatedUser user, List<UUID> orderedIds) {
        CourseSection s = section(sectionId, user);
        for (int i = 0; i < orderedIds.size(); i++) {
            Lesson l = lessons.findById(orderedIds.get(i)).orElseThrow(() -> ApiException.badRequest("invalid_order", "Unknown lesson"));
            if (!l.getCourseId().equals(s.getCourseId())) throw ApiException.badRequest("invalid_order", "Lesson belongs to another course");
            UUID oldSection = l.getSectionId();
            l.moveTo(sectionId, i);
            if (!oldSection.equals(sectionId)) {
                lessons.flush();
                renumber(oldSection);
            }
        }
        if (lessons.findBySectionIdOrderByPositionAsc(sectionId).size() != orderedIds.size())
            throw ApiException.badRequest("invalid_order", "Order must list every lesson of the section");
        events.publishEvent(new CourseChanged(s.getCourseId()));
    }

    private void renumber(UUID sectionId) {
        List<Lesson> ls = lessons.findBySectionIdOrderByPositionAsc(sectionId);
        for (int i = 0; i < ls.size(); i++) ls.get(i).moveTo(sectionId, i);
    }

    private void recomputeDuration(UUID courseId) {
        int total = lessons.findByCourseId(courseId).stream().mapToInt(Lesson::getDurationSeconds).sum();
        courses.findById(courseId).ifPresent(c -> c.setDuration(total));
    }

    // ------------------------------------------------------------------ uploads (ownership verified here, storage handled by media)

    UploadSessionView createUpload(UUID courseId, AuthenticatedUser user, StudioCourseController.UploadRequest req) {
        Course c = editable(courseId, user);
        MediaKind kind = switch (req.purpose()) {
            case LESSON_VIDEO, PROMO_VIDEO -> MediaKind.VIDEO;
            case THUMBNAIL -> MediaKind.IMAGE;
            case RESOURCE -> MediaKind.DOCUMENT;
            case SUBTITLE -> MediaKind.SUBTITLE;
        };
        Lesson lesson = null;
        if (req.purpose() == StudioCourseController.UploadPurpose.LESSON_VIDEO || req.purpose() == StudioCourseController.UploadPurpose.RESOURCE) {
            if (req.lessonId() == null) throw ApiException.badRequest("lesson_required", "lessonId is required for " + req.purpose());
            lesson = lessons.findById(req.lessonId()).filter(l -> l.getCourseId().equals(courseId))
                    .orElseThrow(() -> ApiException.notFound("Lesson", req.lessonId()));
            if (req.purpose() == StudioCourseController.UploadPurpose.LESSON_VIDEO && lesson.getType() != Lesson.Type.VIDEO)
                throw ApiException.badRequest("not_video_lesson", "Lesson is not a VIDEO lesson");
        }
        UploadSessionView session = media.createUploadSession(c.getInstructorId(), courseId, kind, req.filename(), req.contentType(), req.sizeBytes());
        switch (req.purpose()) {
            case LESSON_VIDEO -> {
                UUID previous = lesson.attachMedia(session.assetId());
                if (previous != null) media.retire(previous);
            }
            case RESOURCE -> resources.save(new CourseResource(courseId, lesson.getId(), session.assetId(), req.filename()));
            case THUMBNAIL -> c.setThumbnail(session.assetId());
            case PROMO_VIDEO -> c.setPromo(session.assetId());
            case SUBTITLE -> { /* attached to a video via the media subtitles endpoint once READY */ }
        }
        changed(c);
        return session;
    }

    void removeResource(UUID resourceId, AuthenticatedUser user) {
        CourseResource r = resources.findById(resourceId).orElseThrow(() -> ApiException.notFound("Resource", resourceId));
        editable(r.getCourseId(), user);
        media.retire(r.getMediaAssetId());
        resources.delete(r);
    }

    @ApplicationModuleListener
    void on(MediaAssetReady e) {
        lessons.findByMediaAssetId(e.assetId()).ifPresent(l -> {
            l.mediaReady(e.durationSeconds());
            recomputeDuration(l.getCourseId());
            events.publishEvent(new CourseChanged(l.getCourseId()));
        });
        resources.findByMediaAssetId(e.assetId()).ifPresent(r -> lessons.findById(r.getLessonId())
                .filter(l -> l.getType() == Lesson.Type.RESOURCE).ifPresent(l -> l.mediaReady(0)));
        if (e.kind() == MediaKind.IMAGE && e.courseId() != null) events.publishEvent(new CourseChanged(e.courseId()));
    }

    @ApplicationModuleListener
    void on(MediaAssetFailed e) {
        lessons.findByMediaAssetId(e.assetId()).ifPresent(Lesson::mediaFailed);
    }

    // ------------------------------------------------------------------ review workflow

    @Transactional(readOnly = true)
    Readiness readiness(UUID courseId, AuthenticatedUser user) {
        return readiness(editable(courseId, user));
    }

    Readiness readiness(Course c) {
        List<String> problems = new ArrayList<>();
        if (c.getTitle() == null || c.getTitle().length() < 5) problems.add("Title must be at least 5 characters");
        if (c.getDescription() == null || c.getDescription().length() < 100) problems.add("Description must be at least 100 characters");
        if (c.getCategoryId() == null) problems.add("Choose a category");
        if (c.getOutcomes().isEmpty()) problems.add("Add at least one learning outcome");
        if (c.getThumbnailAssetId() == null) problems.add("Upload a course thumbnail");
        List<Lesson> ls = lessons.findByCourseId(c.getId());
        if (ls.isEmpty()) problems.add("Add at least one lesson");
        long videoMinutes = ls.stream().filter(l -> l.getType() == Lesson.Type.VIDEO).count();
        if (videoMinutes == 0) problems.add("Add at least one video lesson");
        ls.stream().filter(l -> l.getStatus() != Lesson.Status.READY)
                .forEach(l -> problems.add("Lesson '" + l.getTitle() + "' is not ready (" + l.getStatus() + ")"));
        if (c.getThumbnailAssetId() != null && media.find(c.getThumbnailAssetId()).map(a -> !a.ready()).orElse(true))
            problems.add("Thumbnail is still processing or failed");
        return new Readiness(problems.isEmpty(), problems);
    }

    Course submit(UUID courseId, AuthenticatedUser user) {
        Course c = editable(courseId, user);
        Readiness r = readiness(c);
        if (!r.ready()) throw ApiException.rule("course_not_ready", String.join("; ", r.problems()));
        c.submit();
        auditor.record("course.submitted", "course", courseId, null);
        events.publishEvent(new CourseSubmittedForReview(c.getId(), c.getInstructorId(), c.getTitle()));
        changed(c);
        return c;
    }

    Course approve(UUID courseId, UUID adminId) {
        Course c = courses.findById(courseId).orElseThrow(() -> ApiException.notFound("Course", courseId));
        c.approve();
        versions.save(new CourseVersion(Ids.newId(), c.getId(), c.getPublishedVersion(), json.writeValueAsString(catalog.detail(c, false)), adminId));
        governance.resolveCasesFor("COURSE", courseId, "Approved v" + c.getPublishedVersion(), adminId);
        auditor.record("course.approved", "course", courseId, "v" + c.getPublishedVersion());
        events.publishEvent(new CoursePublished(c.getId(), c.getInstructorId(), c.getTitle(), c.getPublishedVersion()));
        changed(c);
        return c;
    }

    Course reject(UUID courseId, UUID adminId, String reason) {
        Course c = courses.findById(courseId).orElseThrow(() -> ApiException.notFound("Course", courseId));
        c.reject(reason);
        governance.openCase("COURSE", courseId, "REVIEW_REJECTED", reason, adminId);
        auditor.record("course.rejected", "course", courseId, reason);
        events.publishEvent(new CourseRejected(c.getId(), c.getInstructorId(), c.getTitle(), reason));
        changed(c);
        return c;
    }

    Course unpublish(UUID courseId, AuthenticatedUser user, String reason) {
        Course c = editable(courseId, user);
        c.unpublish(reason);
        auditor.record("course.unpublished", "course", courseId, reason);
        events.publishEvent(new CourseUnpublished(c.getId(), c.getInstructorId(), c.getTitle(), reason));
        changed(c);
        return c;
    }

    Course reopen(UUID courseId, AuthenticatedUser user) {
        Course c = editable(courseId, user);
        c.reopen();
        changed(c);
        return c;
    }

    @Transactional(readOnly = true)
    List<VersionView> versions(UUID courseId, AuthenticatedUser user) {
        editable(courseId, user);
        return versions.findByCourseIdOrderByVersionNoDesc(courseId).stream().map(v -> new VersionView(v.getVersionNo(), v.getPublishedAt())).toList();
    }

    // ------------------------------------------------------------------ categories (admin)

    Category createCategory(String slug, String name, UUID parentId, int sortOrder) {
        if (categories.findBySlug(slug).isPresent()) throw ApiException.conflict("slug_taken", "Category slug already exists");
        if (parentId != null) validateCategory(parentId);
        Category cat = categories.save(new Category(slug, name, parentId, sortOrder));
        catalog.evictCategories();
        return cat;
    }

    Category updateCategory(UUID id, String name, int sortOrder) {
        Category cat = categories.findById(id).orElseThrow(() -> ApiException.notFound("Category", id));
        cat.update(name, sortOrder);
        catalog.evictCategories();
        return cat;
    }
}
