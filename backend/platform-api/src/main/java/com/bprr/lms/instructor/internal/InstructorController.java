package com.bprr.lms.instructor.internal;

import com.bprr.lms.instructor.PayoutAccountRegistrar;
import com.bprr.lms.shared.error.ApiException;
import com.bprr.lms.shared.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@Tag(name = "Instructors")
class InstructorController {
    private final InstructorService service;

    InstructorController(InstructorService service) {
        this.service = service;
    }

    record ProfileRequest(@Size(min = 2, max = 150) String displayName, @Size(max = 200) String headline,
                          @Size(max = 5000) String bio, @Size(max = 15) List<@NotBlank @Size(max = 50) String> expertise,
                          @Size(max = 500) @Pattern(regexp = "^https://.*", message = "must be an https URL") String websiteUrl,
                          @Size(max = 500) @Pattern(regexp = "^https://.*", message = "must be an https URL") String avatarUrl,
                          @Pattern(regexp = "^$|^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$", message = "invalid GSTIN") String gstin) {}

    record PayoutRequest(@NotNull @Pattern(regexp = "UPI|BANK") String method,
                         @Pattern(regexp = "^[\\w.\\-]{2,256}@[a-zA-Z]{2,64}$", message = "invalid UPI id") String upiId,
                         @Pattern(regexp = "^[0-9]{9,18}$", message = "invalid account number") String accountNumber,
                         @Pattern(regexp = "^[A-Z]{4}0[A-Z0-9]{6}$", message = "invalid IFSC") String ifsc,
                         @Size(max = 120) String accountHolderName) {
        @AssertTrue(message = "UPI requires upiId; BANK requires accountNumber, ifsc and accountHolderName")
        boolean isComplete() {
            if ("UPI".equals(method)) return upiId != null;
            return accountNumber != null && ifsc != null && accountHolderName != null;
        }
    }

    record MyProfileView(UUID userId, String displayName, String headline, String bio, List<String> expertise, String websiteUrl,
                         String avatarUrl, String status, String rejectionReason, String kycStatus, String payoutMethod,
                         String payoutAccountMasked, String gstin, Instant approvedAt) {
        static MyProfileView of(InstructorProfile p) {
            return new MyProfileView(p.getUserId(), p.getDisplayName(), p.getHeadline(), p.getBio(), p.getExpertise(), p.getWebsiteUrl(),
                    p.getAvatarUrl(), p.getStatus().name(), p.getRejectionReason(), p.getKycStatus(), p.getPayoutMethod(),
                    p.getPayoutAccountMasked(), p.getGstin(), p.getApprovedAt());
        }
    }

    record PublicProfileView(UUID userId, String displayName, String headline, String bio, List<String> expertise, String websiteUrl, String avatarUrl) {}

    @PostMapping("/api/v1/instructor/apply")
    @ResponseStatus(HttpStatus.CREATED)
    MyProfileView apply(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody ProfileRequest req) {
        return MyProfileView.of(service.apply(user.id(), req));
    }

    @GetMapping("/api/v1/instructor/me")
    MyProfileView mine(@AuthenticationPrincipal AuthenticatedUser user) {
        return MyProfileView.of(service.mine(user.id()));
    }

    @PutMapping("/api/v1/instructor/me")
    MyProfileView update(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody ProfileRequest req) {
        return MyProfileView.of(service.update(user.id(), req));
    }

    @PutMapping("/api/v1/instructor/me/payout-account")
    MyProfileView payout(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody PayoutRequest req) {
        return MyProfileView.of(service.setPayout(user.id(), new PayoutAccountRegistrar.PayoutDetails(req.method(), req.upiId(),
                req.accountNumber(), req.ifsc(), req.accountHolderName())));
    }

    @GetMapping("/api/v1/instructors/{userId}")
    PublicProfileView publicProfile(@PathVariable UUID userId) {
        InstructorProfile p = service.mine(userId);
        if (p.getStatus() != InstructorProfile.Status.APPROVED) throw ApiException.notFound("Instructor", userId);
        return new PublicProfileView(p.getUserId(), p.getDisplayName(), p.getHeadline(), p.getBio(), p.getExpertise(), p.getWebsiteUrl(), p.getAvatarUrl());
    }
}
