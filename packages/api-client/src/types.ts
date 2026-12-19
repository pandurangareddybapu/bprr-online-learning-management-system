// Contracts mirroring the platform API (OpenAPI at /v3/api-docs). Money is always integer minor units (paise).
export type UUID = string;
export type ISODate = string;

export interface Page<T> { items: T[]; page: number; size: number; totalItems: number; totalPages: number }

export interface Problem { type?: string; title?: string; status: number; detail?: string; code?: string; correlationId?: string; errors?: Record<string, string> }

export interface Me {
  id: UUID; email: string; displayName: string; avatarUrl?: string; phone?: string; locale: string; timeZone: string;
  roles: string[]; permissions: string[]; headline?: string; interests: string[]; marketingConsent: boolean;
}

export interface Category { id: UUID; slug: string; name: string; parentId?: UUID }

export type Level = "BEGINNER" | "INTERMEDIATE" | "ADVANCED" | "ALL_LEVELS";

export interface CourseCard {
  id: UUID; slug: string; title: string; subtitle?: string; instructorId: UUID; instructorName: string; thumbnailUrl?: string;
  priceMinor: number; currency: string; level: Level; language: string; ratingAvg: number; ratingCount: number;
  enrollmentCount: number; durationSeconds: number; subscriptionEligible: boolean;
}

export interface LessonOutline { id: UUID; title: string; type: LessonType; durationSeconds: number; preview: boolean }
export interface SectionOutline { id: UUID; title: string; lessons: LessonOutline[] }

export interface CourseDetail {
  id: UUID; slug: string; title: string; subtitle?: string; description?: string; language: string; level: Level; priceMinor: number;
  currency: string; subscriptionEligible: boolean; thumbnailUrl?: string; promoAssetId?: UUID; category?: Category;
  instructor: { userId: UUID; displayName: string; headline?: string; avatarUrl?: string }; requirements: string[]; outcomes: string[];
  ratingAvg: number; ratingCount: number; enrollmentCount: number; durationSeconds: number; lessonCount: number;
  publishedAt?: ISODate; updatedAt: ISODate; sections: SectionOutline[];
}

export interface CourseSearchParams {
  q?: string; category?: string; level?: Level; language?: string; free?: boolean; minRating?: number; subscription?: boolean;
  instructorId?: UUID; sort?: "relevance" | "newest" | "popular" | "rating" | "price_asc" | "price_desc"; page?: number; size?: number;
}

export type LessonType = "VIDEO" | "ARTICLE" | "QUIZ" | "RESOURCE";

export interface Enrollment {
  id: UUID; userId: UUID; courseId: UUID; source: string; status: "ACTIVE" | "COMPLETED" | "REVOKED"; progressPercent: number;
  lastLessonId?: UUID; lastAccessedAt?: ISODate; completedAt?: ISODate; enrolledAt: ISODate;
}

export interface MyCourse { enrollment: Enrollment; slug?: string; title: string; thumbnailUrl?: string; durationSeconds: number; accessible: boolean }

export interface PlayerLesson {
  id: UUID; sectionId: UUID; title: string; type: LessonType; durationSeconds: number; preview: boolean; locked: boolean;
  completed: boolean; positionSeconds: number;
}

export interface CoursePlayer {
  courseId: UUID; slug: string; title: string; thumbnailUrl?: string; hasAccess: boolean; progressPercent: number;
  enrollmentStatus?: string; resumeLessonId?: UUID; lessons: PlayerLesson[];
}

export interface PlaybackGrant {
  assetId: UUID; manifestUrl: string; thumbnailUrl?: string; expiresAt: ISODate; durationSeconds: number;
  captions: { language: string; label: string; url: string; isDefault: boolean }[];
}

export interface LessonContent {
  id: UUID; courseId: UUID; title: string; type: LessonType; durationSeconds: number; playback?: PlaybackGrant; articleBody?: string;
  resources: { assetId: UUID; filename: string; sizeBytes: number }[];
}

export interface ProgressView { lessonId: UUID; positionSeconds: number; completed: boolean; courseProgressPercent: number; courseCompleted: boolean }

export interface Bookmark { id: UUID; lessonId: UUID; positionSeconds: number; note?: string; createdAt: ISODate }

export interface QuoteLine { courseId: UUID; bundleId?: UUID; title: string; listPriceMinor: number; discountMinor: number; finalPriceMinor: number; taxMinor: number; promotion?: string }
export interface Quote { lines: QuoteLine[]; subtotalMinor: number; discountMinor: number; taxMinor: number; totalMinor: number; couponCode?: string; couponError?: string }
export interface Cart { courseIds: UUID[]; bundleIds: UUID[]; quote?: Quote }

export interface CheckoutSession { paymentId: UUID; provider: "razorpay" | "sandbox"; providerOrderId: string; publicKey: string; amountMinor: number; currency: string }

export interface OrderItem { id: UUID; courseId: UUID; bundleId?: UUID; title: string; listPriceMinor: number; discountMinor: number; finalPriceMinor: number; taxMinor: number; refunded: boolean }
export interface Refund { id: UUID; orderId: UUID; userId: UUID; amountMinor: number; itemIds: UUID[]; reason: string; status: string; note?: string; createdAt: ISODate; processedAt?: ISODate }
export interface Order {
  id: UUID; orderNumber: string; status: string; subtotalMinor: number; discountMinor: number; taxMinor: number; totalMinor: number;
  refundedMinor: number; currency: string; couponCode?: string; paymentId?: UUID; createdAt: ISODate; paidAt?: ISODate; items: OrderItem[]; refunds: Refund[];
}
export interface CheckoutResult { order: Order; payment?: CheckoutSession }
export interface Payment { id: UUID; status: string; amountMinor: number; providerOrderId: string; provider: string }

export interface Plan { id: UUID; code: string; name: string; description?: string; billingPeriod: "MONTHLY" | "ANNUAL"; priceMinor: number; currency: string; tier: number; active: boolean }
export interface Subscription {
  id: UUID; userId: UUID; planCode: string; planName: string; billingPeriod: string; priceMinor: number; status: string;
  currentPeriodStart?: ISODate; currentPeriodEnd?: ISODate; graceUntil?: ISODate; cancelAtPeriodEnd: boolean; pendingPlanCode?: string;
}
export interface ChargeResult { subscription: Subscription; checkout?: CheckoutSession }

export interface AssessmentSummary { id: UUID; lessonId?: UUID; title: string; type: string; passPercent: number; maxAttempts: number; attemptsUsed: number; bestPercent?: number; passed: boolean; required: boolean }
export interface LearnerAssessment { id: UUID; courseId: UUID; title: string; description?: string; type: string; passPercent: number; timeLimitMinutes?: number; maxAttempts: number;
  questions: { id: UUID; type: "SINGLE_CHOICE" | "MULTIPLE_CHOICE" | "TRUE_FALSE" | "SHORT_TEXT"; prompt: string; points: number; options: { id: UUID; text: string }[] }[] }
export interface Submission { id: UUID; assessmentId: UUID; attemptNo: number; status: string; score?: number; maxScore?: number; percent?: number; passed?: boolean; feedback?: string; submittedAt: ISODate }
export interface Certificate { id: UUID; serial: string; courseId: UUID; learnerName: string; courseTitle: string; instructorName: string; issuedAt: ISODate; valid: boolean }

export interface Review { id: UUID; courseId: UUID; authorName: string; rating: number; comment?: string; instructorReply?: string; createdAt: ISODate }
export interface Notification { id: UUID; type: string; title: string; body: string; link?: string; read: boolean; createdAt: ISODate }

export interface InstructorProfile {
  userId: UUID; displayName: string; headline?: string; bio?: string; expertise: string[]; websiteUrl?: string; avatarUrl?: string; status: string;
  rejectionReason?: string; kycStatus: string; payoutMethod?: string; payoutAccountMasked?: string; gstin?: string; approvedAt?: ISODate;
}

export interface StudioLesson { id: UUID; title: string; type: LessonType; position: number; preview: boolean; mediaAssetId?: UUID; status: string; durationSeconds: number; articleBody?: string;
  resources: { id: UUID; mediaAssetId: UUID; title: string }[] }
export interface StudioSection { id: UUID; title: string; position: number; lessons: StudioLesson[] }
export interface StudioCourse {
  id: UUID; slug: string; title: string; subtitle?: string; description?: string; language: string; level: Level; categoryId?: UUID; priceMinor: number;
  currency: string; subscriptionEligible: boolean; status: string; rejectionReason?: string; thumbnailAssetId?: UUID; thumbnailUrl?: string;
  requirements: string[]; outcomes: string[]; publishedVersion: number; submittedAt?: ISODate; publishedAt?: ISODate; enrollmentCount: number;
  ratingAvg: number; durationSeconds: number; updatedAt: ISODate; sections: StudioSection[];
}
export interface Readiness { ready: boolean; problems: string[] }
export type UploadPurpose = "LESSON_VIDEO" | "PROMO_VIDEO" | "THUMBNAIL" | "RESOURCE" | "SUBTITLE";
export interface UploadSession { sessionId: UUID; assetId: UUID; kind: string; status: string; partSize: number; totalParts: number; sizeBytes: number; expiresAt: ISODate }
export interface MediaAsset { id: UUID; status: string; kind: string; originalFilename: string; durationSeconds: number; failureReason?: string }
export interface Earnings { availableMinor: number; pendingMinor: number; lifetimeEarnedMinor: number; paidOutMinor: number; currency: string; minPayoutMinor: number }
export interface LedgerEntry { id: UUID; type: string; amountMinor: number; grossMinor: number; platformFeeMinor: number; taxMinor: number; description: string; availableAt: ISODate; createdAt: ISODate }
export interface Payout { id: UUID; instructorId: UUID; amountMinor: number; currency: string; status: string; runKey: string; providerRef?: string; failureReason?: string; createdAt: ISODate; paidAt?: ISODate }
export interface InstructorAnalytics { courses: number; publishedCourses: number; learners: number; revenueMinor30d: number; watchMinutes30d: number; avgRating: number;
  topCourses: { courseId: UUID; title: string; status: string; enrollments: number; rating: number; ratingCount: number; revenueMinor: number; watchMinutes30d: number; completions: number }[] }

export interface AdminOverview {
  users: number; activeUsers30d: number; approvedInstructors: number; pendingInstructors: number; publishedCourses: number; coursesInReview: number;
  enrollments: number; enrollments30d: number; completions: number; completionRatePercent: number; grossSalesMinor30d: number; netRevenueMinor30d: number;
  platformFeesMinor30d: number; refundsMinor30d: number; activeSubscriptions: number; mrrMinor: number; watchMinutes30d: number; pendingRefunds: number; failedMediaJobs: number;
}
export interface DailyPoint { day: string; orders: number; grossMinor: number; enrollments: number }
export interface AdminUser { id: UUID; email: string; displayName: string; status: string; roles: string[]; createdAt: ISODate; lastSeenAt?: ISODate }
export interface ModerationCase { id: UUID; resourceType: string; resourceId: UUID; reason: string; details?: string; status: string; createdAt: ISODate; resolution?: string }
export interface AuditLog { id: UUID; actorId?: UUID; action: string; resourceType: string; resourceId?: string; details?: string; ipAddress?: string; correlationId?: string; occurredAt: ISODate }
export interface CommissionRule { id: UUID; scope: "DEFAULT" | "INSTRUCTOR" | "COURSE"; instructorId?: UUID; courseId?: UUID; platformPercent: number; validFrom: ISODate; validUntil?: ISODate }
export interface Coupon { id: UUID; code: string; discountType: "PERCENT" | "FIXED"; discountValue: number; maxRedemptions?: number; redemptionsCount: number; courseId?: UUID; validUntil?: ISODate; active: boolean }
