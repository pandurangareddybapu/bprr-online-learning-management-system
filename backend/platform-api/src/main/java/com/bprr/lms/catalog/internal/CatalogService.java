package com.bprr.lms.catalog.internal;

import com.bprr.lms.catalog.*;
import com.bprr.lms.catalog.internal.CatalogViews.*;
import com.bprr.lms.catalog.internal.search.CourseSearch;
import com.bprr.lms.instructor.InstructorApi;
import com.bprr.lms.instructor.InstructorInfo;
import com.bprr.lms.media.MediaApi;
import com.bprr.lms.shared.error.ApiException;
import com.bprr.lms.shared.web.PageResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
class CatalogService implements CatalogApi {
    private static final Logger log = LoggerFactory.getLogger(CatalogService.class);
    static final String DETAIL_CACHE = "course-detail";
    static final String CATEGORY_CACHE = "categories";

    private final CourseRepository courses;
    private final SectionRepository sections;
    private final LessonRepository lessons;
    private final CategoryRepository categories;
    private final CourseResourceRepository resources;
    private final CourseSearch search;
    private final InstructorApi instructors;
    private final MediaApi media;
    private final CacheManager caches;

    CatalogService(CourseRepository courses, SectionRepository sections, LessonRepository lessons, CategoryRepository categories,
                   CourseResourceRepository resources, CourseSearch search, InstructorApi instructors, MediaApi media, CacheManager caches) {
        this.courses = courses;
        this.sections = sections;
        this.lessons = lessons;
        this.categories = categories;
        this.resources = resources;
        this.search = search;
        this.instructors = instructors;
        this.media = media;
        this.caches = caches;
    }

    // ------------------------------------------------------------------ CatalogApi

    CourseInfo info(Course c) {
        return new CourseInfo(c.getId(), c.getSlug(), c.getTitle(), c.getInstructorId(), c.getCategoryId(), c.getPriceMinor(), c.getCurrency(),
                c.getStatus().name(), c.isSubscriptionEligible(), thumbnail(c), c.getLevel().name(), c.getLanguage(), c.getDurationSeconds(),
                c.getPublishedAt());
    }

    String thumbnail(Course c) {
        return c.getThumbnailAssetId() == null ? null : media.publicImageUrl(c.getThumbnailAssetId());
    }

    @Override
    public Optional<CourseInfo> findCourse(UUID courseId) {
        return courses.findById(courseId).map(this::info);
    }

    @Override
    public CourseInfo getCourse(UUID courseId) {
        return findCourse(courseId).orElseThrow(() -> ApiException.notFound("Course", courseId));
    }

    @Override
    public Map<UUID, CourseInfo> findCourses(Collection<UUID> ids) {
        if (ids.isEmpty()) return Map.of();
        return courses.findByIdIn(new HashSet<>(ids)).stream().map(this::info).collect(Collectors.toMap(CourseInfo::id, Function.identity()));
    }

    @Override
    public Optional<LessonInfo> findLesson(UUID lessonId) {
        return lessons.findById(lessonId).flatMap(l -> lessons(l.getCourseId(), false).stream().filter(i -> i.id().equals(lessonId)).findFirst());
    }

    @Override
    public List<LessonInfo> lessons(UUID courseId, boolean readyOnly) {
        List<LessonInfo> out = new ArrayList<>();
        Map<UUID, List<Lesson>> bySection = lessons.findByCourseId(courseId).stream().collect(Collectors.groupingBy(Lesson::getSectionId));
        int ordinal = 0;
        for (CourseSection s : sections.findByCourseIdOrderByPositionAsc(courseId)) {
            List<Lesson> ls = bySection.getOrDefault(s.getId(), List.of()).stream().sorted(Comparator.comparingInt(Lesson::getPosition)).toList();
            for (Lesson l : ls) {
                if (readyOnly && l.getStatus() != Lesson.Status.READY) continue;
                out.add(new LessonInfo(l.getId(), courseId, s.getId(), l.getTitle(), l.getType().name(), ordinal++, l.isPreview(),
                        l.getMediaAssetId(), l.getDurationSeconds(), l.getStatus().name()));
            }
        }
        return out;
    }

    @Override
    public Optional<String> articleBody(UUID lessonId) {
        return lessons.findById(lessonId).map(Lesson::getArticleBody);
    }

    @Override
    public List<UUID> lessonResources(UUID lessonId) {
        return resources.findByLessonId(lessonId).stream().map(CourseResource::getMediaAssetId).toList();
    }

    @Override
    public boolean isOwner(UUID courseId, UUID userId) {
        return courses.findById(courseId).map(c -> c.getInstructorId().equals(userId)).orElse(false);
    }

    @Override
    public void assertCanEdit(UUID courseId, UUID userId, boolean admin) {
        Course c = courses.findById(courseId).orElseThrow(() -> ApiException.notFound("Course", courseId));
        if (!admin && !c.getInstructorId().equals(userId)) throw ApiException.notFound("Course", courseId);
    }

    @Override
    @Transactional
    public void applyRatingStats(UUID courseId, double average, int count) {
        courses.updateRating(courseId, BigDecimal.valueOf(average).setScale(2, RoundingMode.HALF_UP), count);
        reindex(courseId);
    }

    @Override
    @Transactional
    public void adjustEnrollmentCount(UUID courseId, int delta) {
        courses.adjustEnrollments(courseId, delta);
    }

    // ------------------------------------------------------------------ public queries

    @Cacheable(CATEGORY_CACHE)
    public List<CategoryView> categories() {
        return categories.findAllByOrderBySortOrderAscNameAsc().stream()
                .map(c -> new CategoryView(c.getId(), c.getSlug(), c.getName(), c.getParentId())).toList();
    }

    PageResponse<CourseCard> search(CourseSearch.Query q) {
        CourseSearch.Result r = search.search(q);
        Map<UUID, Course> byId = courses.findByIdIn(r.ids()).stream().collect(Collectors.toMap(Course::getId, Function.identity()));
        List<Course> ordered = r.ids().stream().map(byId::get).filter(Objects::nonNull).toList();
        int totalPages = (int) Math.ceil(r.total() / (double) q.size());
        return new PageResponse<>(cards(ordered), q.page(), q.size(), r.total(), totalPages);
    }

    List<CourseCard> cards(List<Course> list) {
        Map<UUID, InstructorInfo> names = instructors.findAll(list.stream().map(Course::getInstructorId).collect(Collectors.toSet()));
        return list.stream().map(c -> new CourseCard(c.getId(), c.getSlug(), c.getTitle(), c.getSubtitle(), c.getInstructorId(),
                Optional.ofNullable(names.get(c.getInstructorId())).map(InstructorInfo::displayName).orElse("Instructor"), thumbnail(c),
                c.getPriceMinor(), c.getCurrency(), c.getLevel().name(), c.getLanguage(), c.getRatingAvg().doubleValue(), c.getRatingCount(),
                c.getEnrollmentCount(), c.getDurationSeconds(), c.isSubscriptionEligible())).toList();
    }

    List<CourseCard> cardsById(Collection<UUID> ids) {
        return cards(courses.findByIdIn(ids).stream().filter(c -> c.getStatus() == Course.Status.PUBLISHED).toList());
    }

    @Cacheable(cacheNames = DETAIL_CACHE, key = "#slug")
    public CourseDetail detail(String slug) {
        Course c = courses.findBySlug(slug).filter(x -> x.getStatus() == Course.Status.PUBLISHED)
                .orElseThrow(() -> ApiException.notFound("Course", slug));
        return detail(c, true);
    }

    CourseDetail detail(Course c, boolean readyOnly) {
        CategoryView cat = c.getCategoryId() == null ? null : categories.findById(c.getCategoryId())
                .map(x -> new CategoryView(x.getId(), x.getSlug(), x.getName(), x.getParentId())).orElse(null);
        InstructorBrief instr = instructors.find(c.getInstructorId())
                .map(i -> new InstructorBrief(i.userId(), i.displayName(), i.headline(), i.avatarUrl()))
                .orElse(new InstructorBrief(c.getInstructorId(), "Instructor", null, null));
        Map<UUID, List<LessonInfo>> bySection = lessons(c.getId(), readyOnly).stream().collect(Collectors.groupingBy(LessonInfo::sectionId));
        List<SectionOutline> outline = sections.findByCourseIdOrderByPositionAsc(c.getId()).stream()
                .map(s -> new SectionOutline(s.getId(), s.getTitle(), bySection.getOrDefault(s.getId(), List.of()).stream()
                        .map(l -> new LessonOutline(l.id(), l.title(), l.type(), l.durationSeconds(), l.preview())).toList()))
                .filter(s -> !s.lessons().isEmpty() || !readyOnly).toList();
        int lessonCount = outline.stream().mapToInt(s -> s.lessons().size()).sum();
        return new CourseDetail(c.getId(), c.getSlug(), c.getTitle(), c.getSubtitle(), c.getDescription(), c.getLanguage(), c.getLevel().name(),
                c.getPriceMinor(), c.getCurrency(), c.isSubscriptionEligible(), thumbnail(c), c.getPromoAssetId(), cat, instr,
                List.copyOf(c.getRequirements()), List.copyOf(c.getOutcomes()), c.getRatingAvg().doubleValue(), c.getRatingCount(),
                c.getEnrollmentCount(), c.getDurationSeconds(), lessonCount, c.getPublishedAt(), c.getUpdatedAt(), outline);
    }

    List<CourseCard> related(String slug, int limit) {
        Course c = courses.findBySlug(slug).orElseThrow(() -> ApiException.notFound("Course", slug));
        var r = search.search(new CourseSearch.Query(null, c.getCategoryId(), null, null, null, null, null, null, "popular", 0, limit + 1));
        return cardsById(r.ids().stream().filter(id -> !id.equals(c.getId())).limit(limit).toList());
    }

    // ------------------------------------------------------------------ cache & index maintenance

    @ApplicationModuleListener
    void on(CourseChanged e) {
        evictDetails();
        reindex(e.courseId());
    }

    void evictDetails() {
        var cache = caches.getCache(DETAIL_CACHE);
        if (cache != null) cache.clear();
    }

    void evictCategories() {
        var cache = caches.getCache(CATEGORY_CACHE);
        if (cache != null) cache.clear();
    }

    void reindex(UUID courseId) {
        try {
            Course c = courses.findById(courseId).orElse(null);
            if (c == null || c.getStatus() != Course.Status.PUBLISHED) {
                search.remove(courseId);
                return;
            }
            String name = instructors.find(c.getInstructorId()).map(InstructorInfo::displayName).orElse(null);
            search.index(new CourseSearch.Document(c.getId(), c.getTitle(), c.getSubtitle(), c.getDescription(), c.getCategoryId(),
                    c.getInstructorId(), name, c.getLevel().name(), c.getLanguage(), c.getPriceMinor(), c.isSubscriptionEligible(),
                    c.getRatingAvg().doubleValue(), c.getRatingCount(), c.getEnrollmentCount(),
                    c.getPublishedAt() == null ? 0 : c.getPublishedAt().toEpochMilli()));
        } catch (RuntimeException ex) {
            // Search is a derived read model; failures must not break transactional flows. Admin reindex repairs drift.
            log.warn("Search indexing failed for course {}: {}", courseId, ex.getMessage());
        }
    }

    int reindexAll() {
        int n = 0;
        for (Course c : courses.findAll()) {
            reindex(c.getId());
            n++;
        }
        return n;
    }
}
