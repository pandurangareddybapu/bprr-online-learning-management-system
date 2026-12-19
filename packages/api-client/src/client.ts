import type * as T from "./types";

export class ApiError extends Error {
  constructor(public readonly status: number, public readonly problem: T.Problem) {
    super(problem.detail ?? problem.title ?? `HTTP ${status}`);
  }
  get code() { return this.problem.code; }
}

export interface ClientOptions {
  baseUrl: string;
  getToken?: () => Promise<string | null | undefined> | string | null | undefined;
  onUnauthorized?: () => void;
  fetchImpl?: typeof fetch;
}

type Query = Record<string, string | number | boolean | string[] | undefined | null>;

function qs(q?: Query) {
  if (!q) return "";
  const p = new URLSearchParams();
  for (const [k, v] of Object.entries(q)) {
    if (v === undefined || v === null || v === "") continue;
    if (Array.isArray(v)) v.forEach((x) => p.append(k, x));
    else p.set(k, String(v));
  }
  const s = p.toString();
  return s ? `?${s}` : "";
}

export function newIdempotencyKey() {
  return globalThis.crypto?.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(36).slice(2)}`;
}

/** Typed client for the platform REST API. Shared by web (Next.js) and mobile (Expo). */
export function createApiClient(opts: ClientOptions) {
  const f = opts.fetchImpl ?? fetch;
  const base = opts.baseUrl.replace(/\/+$/, "");

  async function request<R>(method: string, path: string, body?: unknown, headers: Record<string, string> = {}): Promise<R> {
    const token = await opts.getToken?.();
    const res = await f(base + path, {
      method,
      headers: {
        Accept: "application/json",
        ...(body !== undefined ? { "Content-Type": "application/json" } : {}),
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...headers,
      },
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
    if (res.status === 401) opts.onUnauthorized?.();
    if (res.status === 204) return undefined as R;
    const text = await res.text();
    const data = text ? JSON.parse(text) : undefined;
    if (!res.ok) throw new ApiError(res.status, data ?? { status: res.status, title: res.statusText });
    return data as R;
  }

  const get = <R>(p: string, q?: Query) => request<R>("GET", p + qs(q));
  const post = <R>(p: string, b?: unknown, h?: Record<string, string>) => request<R>("POST", p, b ?? {}, h);
  const put = <R>(p: string, b?: unknown) => request<R>("PUT", p, b ?? {});
  const patch = <R>(p: string, b?: unknown) => request<R>("PATCH", p, b ?? {});
  const del = <R = void>(p: string) => request<R>("DELETE", p);

  return {
    raw: { get, post, put, patch, del },
    me: {
      get: () => get<T.Me>("/api/v1/me"),
      update: (b: Partial<T.Me>) => patch<T.Me>("/api/v1/me", b),
      delete: () => del("/api/v1/me"),
      notifications: (page = 0) => get<T.Page<T.Notification>>("/api/v1/me/notifications", { page }),
      unread: () => get<{ unread: number }>("/api/v1/me/notifications/unread-count"),
      markRead: (id: T.UUID) => post<void>(`/api/v1/me/notifications/${id}/read`),
      markAllRead: () => post<{ updated: number }>("/api/v1/me/notifications/read-all"),
      registerDevice: (token: string, platform: "ios" | "android" | "web") => post<void>("/api/v1/me/devices", { token, platform }),
      orders: (page = 0) => get<T.Page<T.Order>>("/api/v1/me/orders", { page }),
      order: (id: T.UUID) => get<T.Order>(`/api/v1/me/orders/${id}`),
      requestRefund: (orderId: T.UUID, reason: string, itemIds?: T.UUID[]) => post<T.Refund>(`/api/v1/me/orders/${orderId}/refunds`, { reason, itemIds }),
      enrollments: (page = 0, size = 50) => get<T.Page<T.MyCourse>>("/api/v1/me/enrollments", { page, size }),
      enrollment: (courseId: T.UUID) => get<T.Enrollment>(`/api/v1/me/enrollments/${courseId}`),
      certificates: () => get<T.Certificate[]>("/api/v1/me/certificates"),
    },
    catalog: {
      categories: () => get<T.Category[]>("/api/v1/categories"),
      search: (p: T.CourseSearchParams = {}) => get<T.Page<T.CourseCard>>("/api/v1/courses", p as Query),
      course: (slug: string) => get<T.CourseDetail>(`/api/v1/courses/${encodeURIComponent(slug)}`),
      related: (slug: string) => get<T.CourseCard[]>(`/api/v1/courses/${encodeURIComponent(slug)}/related`),
      reviews: (courseId: T.UUID, page = 0) => get<T.Page<T.Review>>(`/api/v1/courses/${courseId}/reviews`, { page }),
      submitReview: (courseId: T.UUID, rating: number, comment?: string) => put<T.Review>(`/api/v1/courses/${courseId}/reviews/mine`, { rating, comment }),
      preview: (courseId: T.UUID, lessonId: T.UUID) => get<T.PlaybackGrant>(`/api/v1/courses/${courseId}/preview/${lessonId}`),
      instructor: (id: T.UUID) => get<{ userId: T.UUID; displayName: string; headline?: string; bio?: string; expertise: string[]; avatarUrl?: string; websiteUrl?: string }>(`/api/v1/instructors/${id}`),
      instructorCourses: (id: T.UUID) => get<T.Page<T.CourseCard>>(`/api/v1/instructors/${id}/courses`),
      plans: () => get<T.Plan[]>("/api/v1/subscription-plans"),
      verifyCertificate: (serial: string) => get<T.Certificate>(`/api/v1/certificates/verify/${encodeURIComponent(serial)}`),
      report: (resourceType: string, resourceId: T.UUID, reason: string, details?: string) => post<{ caseId: T.UUID }>("/api/v1/reports", { resourceType, resourceId, reason, details }),
    },
    learn: {
      enroll: (courseId: T.UUID) => post<T.Enrollment>("/api/v1/enrollments", { courseId }),
      player: (courseId: T.UUID) => get<T.CoursePlayer>(`/api/v1/learn/courses/${courseId}`),
      lesson: (lessonId: T.UUID) => get<T.LessonContent>(`/api/v1/learn/lessons/${lessonId}`),
      resourceLink: (lessonId: T.UUID, assetId: T.UUID) => get<{ url: string }>(`/api/v1/learn/lessons/${lessonId}/resources/${assetId}`),
      progress: (lessonId: T.UUID, positionSeconds: number, watchedSecondsDelta: number, completed = false) =>
        put<T.ProgressView>(`/api/v1/learn/lessons/${lessonId}/progress`, { positionSeconds, watchedSecondsDelta, completed }),
      watchEvents: (events: { lessonId: T.UUID; sessionId: string; type: string; positionSeconds: number; watchedSeconds: number; occurredAt: string }[]) =>
        post<{ accepted: number }>("/api/v1/learn/watch-events", { events }),
      bookmarks: (courseId: T.UUID) => get<T.Bookmark[]>(`/api/v1/learn/courses/${courseId}/bookmarks`),
      addBookmark: (lessonId: T.UUID, positionSeconds: number, note?: string) => post<T.Bookmark>("/api/v1/learn/bookmarks", { lessonId, positionSeconds, note }),
      deleteBookmark: (id: T.UUID) => del(`/api/v1/learn/bookmarks/${id}`),
      assessments: (courseId: T.UUID) => get<T.AssessmentSummary[]>(`/api/v1/learn/courses/${courseId}/assessments`),
      assessment: (id: T.UUID) => get<T.LearnerAssessment>(`/api/v1/learn/assessments/${id}`),
      submit: (id: T.UUID, answers: Record<T.UUID, string[]>) => post<T.Submission & { answers?: string }>(`/api/v1/learn/assessments/${id}/submissions`, { answers }),
      announcements: (courseId: T.UUID) => get<T.Page<{ id: T.UUID; title: string; body: string; createdAt: string }>>(`/api/v1/learn/courses/${courseId}/announcements`),
    },
    commerce: {
      cart: (couponCode?: string) => get<T.Cart>("/api/v1/cart", { couponCode }),
      addToCart: (item: { courseId?: T.UUID; bundleId?: T.UUID }) => post<T.Cart>("/api/v1/cart/items", item),
      removeFromCart: (ref: T.UUID) => del<T.Cart>(`/api/v1/cart/items/${ref}`),
      quote: (courseIds: T.UUID[], couponCode?: string) => get<T.Quote>("/api/v1/pricing/quote", { courseIds, couponCode }),
      checkout: (b: { courseIds?: T.UUID[]; bundleIds?: T.UUID[]; fromCart?: boolean; couponCode?: string }, idempotencyKey: string) =>
        post<T.CheckoutResult>("/api/v1/checkout", b, { "Idempotency-Key": idempotencyKey }),
      confirmPayment: (paymentId: T.UUID, providerPaymentId: string, signature: string) =>
        post<T.Payment>(`/api/v1/payments/${paymentId}/confirm`, { providerPaymentId, signature }),
      payment: (paymentId: T.UUID) => get<T.Payment>(`/api/v1/payments/${paymentId}`),
      simulateSandboxPayment: (paymentId: T.UUID, success: boolean) =>
        post<{ providerPaymentId: string; signature?: string; status: string }>(`/api/v1/payments/sandbox/${paymentId}/simulate`, { success }),
      subscription: () => get<T.Subscription | undefined>("/api/v1/subscriptions/me"),
      subscribe: (planCode: string) => post<T.ChargeResult>("/api/v1/subscriptions", { planCode }),
      renew: () => post<T.ChargeResult>("/api/v1/subscriptions/me/renew"),
      changePlan: (planCode: string) => post<T.ChargeResult>("/api/v1/subscriptions/me/change-plan", { planCode }),
      cancel: () => post<T.Subscription>("/api/v1/subscriptions/me/cancel"),
      resume: () => post<T.Subscription>("/api/v1/subscriptions/me/resume"),
    },
    instructor: {
      apply: (b: Partial<T.InstructorProfile>) => post<T.InstructorProfile>("/api/v1/instructor/apply", b),
      me: () => get<T.InstructorProfile>("/api/v1/instructor/me"),
      update: (b: Partial<T.InstructorProfile>) => put<T.InstructorProfile>("/api/v1/instructor/me", b),
      payoutAccount: (b: { method: "UPI" | "BANK"; upiId?: string; accountNumber?: string; ifsc?: string; accountHolderName?: string }) =>
        put<T.InstructorProfile>("/api/v1/instructor/me/payout-account", b),
    },
    studio: {
      courses: () => get<T.Page<T.StudioCourse>>("/api/v1/studio/courses", { size: 100 }),
      course: (id: T.UUID) => get<T.StudioCourse>(`/api/v1/studio/courses/${id}`),
      create: (b: { title: string; categoryId?: T.UUID; priceMinor?: number; level?: T.Level }) => post<T.StudioCourse>("/api/v1/studio/courses", b),
      update: (id: T.UUID, b: Partial<T.StudioCourse>) => patch<T.StudioCourse>(`/api/v1/studio/courses/${id}`, b),
      remove: (id: T.UUID) => del(`/api/v1/studio/courses/${id}`),
      readiness: (id: T.UUID) => get<T.Readiness>(`/api/v1/studio/courses/${id}/readiness`),
      submit: (id: T.UUID) => post<T.StudioCourse>(`/api/v1/studio/courses/${id}/submit`),
      unpublish: (id: T.UUID, reason: string) => post<T.StudioCourse>(`/api/v1/studio/courses/${id}/unpublish`, { reason }),
      reopen: (id: T.UUID) => post<T.StudioCourse>(`/api/v1/studio/courses/${id}/reopen`),
      addSection: (courseId: T.UUID, title: string) => post<{ id: T.UUID }>(`/api/v1/studio/courses/${courseId}/sections`, { title }),
      renameSection: (id: T.UUID, title: string) => patch<void>(`/api/v1/studio/sections/${id}`, { title }),
      deleteSection: (id: T.UUID) => del(`/api/v1/studio/sections/${id}`),
      addLesson: (sectionId: T.UUID, title: string, type: T.LessonType) => post<{ id: T.UUID }>(`/api/v1/studio/sections/${sectionId}/lessons`, { title, type }),
      updateLesson: (id: T.UUID, b: { title?: string; preview?: boolean; articleBody?: string; durationSeconds?: number }) => patch<void>(`/api/v1/studio/lessons/${id}`, b),
      deleteLesson: (id: T.UUID) => del(`/api/v1/studio/lessons/${id}`),
      reorderLessons: (sectionId: T.UUID, orderedIds: T.UUID[]) => put<void>(`/api/v1/studio/sections/${sectionId}/lessons/order`, { orderedIds }),
      createUpload: (courseId: T.UUID, b: { purpose: T.UploadPurpose; lessonId?: T.UUID; filename: string; contentType: string; sizeBytes: number }) =>
        post<T.UploadSession>(`/api/v1/studio/courses/${courseId}/uploads`, b),
      uploadStatus: (sessionId: T.UUID) => get<{ session: T.UploadSession; uploadedParts: number[] }>(`/api/v1/studio/uploads/${sessionId}`),
      presignParts: (sessionId: T.UUID, partNumbers: number[]) => post<{ partNumber: number; url: string }[]>(`/api/v1/studio/uploads/${sessionId}/parts`, { partNumbers }),
      completeUpload: (sessionId: T.UUID) => post<T.MediaAsset>(`/api/v1/studio/uploads/${sessionId}/complete`),
      abortUpload: (sessionId: T.UUID) => del(`/api/v1/studio/uploads/${sessionId}`),
      media: (assetId: T.UUID) => get<{ asset: T.MediaAsset; jobStatus?: string; lastError?: string; renditions: string[] }>(`/api/v1/studio/media/${assetId}`),
      previewMedia: (assetId: T.UUID) => get<T.PlaybackGrant>(`/api/v1/studio/media/${assetId}/preview`),
      assessments: (courseId: T.UUID) => get<any[]>(`/api/v1/studio/courses/${courseId}/assessments`),
      createAssessment: (courseId: T.UUID, b: { title: string; type: string; lessonId?: T.UUID; passPercent?: number }) => post<any>(`/api/v1/studio/courses/${courseId}/assessments`, b),
      saveQuestions: (id: T.UUID, questions: unknown[]) => put<any>(`/api/v1/studio/assessments/${id}/questions`, { questions }),
      publishAssessment: (id: T.UUID, published = true) => post<any>(`/api/v1/studio/assessments/${id}/publish?published=${published}`),
      announce: (courseId: T.UUID, title: string, body: string) => post<unknown>(`/api/v1/studio/courses/${courseId}/announcements`, { title, body }),
      earnings: () => get<T.Earnings>("/api/v1/studio/earnings"),
      ledger: (page = 0) => get<T.Page<T.LedgerEntry>>("/api/v1/studio/earnings/ledger", { page }),
      payouts: () => get<T.Page<T.Payout>>("/api/v1/studio/payouts"),
      analytics: () => get<T.InstructorAnalytics>("/api/v1/studio/analytics"),
      coupons: () => get<T.Coupon[]>("/api/v1/studio/coupons"),
      createCoupon: (b: { code: string; discountType: "PERCENT" | "FIXED"; discountValue: number; courseId?: T.UUID; maxRedemptions?: number }) => post<T.Coupon>("/api/v1/studio/coupons", b),
    },
    admin: {
      overview: () => get<T.AdminOverview>("/api/v1/admin/analytics/overview"),
      daily: (days = 30) => get<T.DailyPoint[]>("/api/v1/admin/analytics/daily", { days }),
      users: (q?: string, page = 0) => get<T.Page<T.AdminUser>>("/api/v1/admin/users", { q, page }),
      suspendUser: (id: T.UUID, reason: string) => post<void>(`/api/v1/admin/users/${id}/suspend`, { reason }),
      reinstateUser: (id: T.UUID) => post<void>(`/api/v1/admin/users/${id}/reinstate`),
      instructors: (status = "PENDING") => get<T.Page<T.InstructorProfile>>("/api/v1/admin/instructors", { status }),
      approveInstructor: (id: T.UUID) => post<void>(`/api/v1/admin/instructors/${id}/approve`),
      rejectInstructor: (id: T.UUID, reason: string) => post<void>(`/api/v1/admin/instructors/${id}/reject`, { reason }),
      courses: (status = "IN_REVIEW") => get<T.Page<T.StudioCourse>>("/api/v1/admin/courses", { status }),
      course: (id: T.UUID) => get<T.StudioCourse>(`/api/v1/admin/courses/${id}`),
      approveCourse: (id: T.UUID) => post<T.StudioCourse>(`/api/v1/admin/courses/${id}/approve`),
      rejectCourse: (id: T.UUID, reason: string) => post<T.StudioCourse>(`/api/v1/admin/courses/${id}/reject`, { reason }),
      refunds: (status = "REQUESTED") => get<T.Page<T.Refund>>("/api/v1/admin/refunds", { status }),
      decideRefund: (id: T.UUID, approve: boolean, note: string) => post<T.Refund>(`/api/v1/admin/refunds/${id}/decision`, { approve, note }),
      commissionRules: () => get<T.CommissionRule[]>("/api/v1/admin/commission-rules"),
      createCommissionRule: (b: Partial<T.CommissionRule>) => post<T.CommissionRule>("/api/v1/admin/commission-rules", b),
      endCommissionRule: (id: T.UUID) => post<void>(`/api/v1/admin/commission-rules/${id}/end`),
      payouts: (status = "PROCESSING") => get<T.Page<T.Payout>>("/api/v1/admin/payouts", { status }),
      runPayouts: (runKey: string) => post<T.Payout[]>("/api/v1/admin/payouts/run", { runKey }),
      moderation: (status = "OPEN") => get<T.Page<T.ModerationCase>>("/api/v1/admin/moderation-cases", { status }),
      resolveCase: (id: T.UUID, status: "RESOLVED" | "DISMISSED", resolution: string) => post<T.ModerationCase>(`/api/v1/admin/moderation-cases/${id}/resolve`, { status, resolution }),
      auditLogs: (q: { resourceType?: string; action?: string; page?: number }) => get<T.Page<T.AuditLog>>("/api/v1/admin/audit-logs", q),
      coupons: () => get<T.Page<T.Coupon>>("/api/v1/admin/coupons"),
      createCoupon: (b: Record<string, unknown>) => post<T.Coupon>("/api/v1/admin/coupons", b),
      createPromotion: (b: Record<string, unknown>) => post<unknown>("/api/v1/admin/promotions", b),
      promotions: () => get<{ id: T.UUID; name: string; discountPercent: number; startsAt: string; endsAt: string; active: boolean }[]>("/api/v1/admin/promotions"),
      createCategory: (b: { slug: string; name: string; parentId?: T.UUID; sortOrder: number }) => post<T.Category>("/api/v1/admin/categories", b),
      createPlan: (b: Record<string, unknown>) => post<T.Plan>("/api/v1/admin/subscription-plans", b),
      updatePlan: (id: T.UUID, b: Record<string, unknown>) => patch<T.Plan>(`/api/v1/admin/subscription-plans/${id}`, b),
    },
  };
}

export type ApiClient = ReturnType<typeof createApiClient>;
