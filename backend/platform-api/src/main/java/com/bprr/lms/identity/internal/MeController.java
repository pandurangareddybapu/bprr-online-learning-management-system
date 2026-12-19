package com.bprr.lms.identity.internal;

import com.bprr.lms.shared.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "Identity")
class MeController {
    private final IdentityService identity;

    MeController(IdentityService identity) {
        this.identity = identity;
    }

    record MeResponse(UUID id, String email, String displayName, String avatarUrl, String phone, String locale, String timeZone,
                      Set<String> roles, Set<String> permissions, String headline, List<String> interests, boolean marketingConsent) {}

    record UpdateMeRequest(@Size(min = 1, max = 150) String displayName,
                           @Size(max = 500) @Pattern(regexp = "^https://.*", message = "must be an https URL") String avatarUrl,
                           @Pattern(regexp = "^\\+?[0-9]{8,15}$", message = "must be E.164 format") String phone,
                           @Size(max = 16) String locale, @Size(max = 64) String timeZone,
                           @Size(max = 200) String headline, @Size(max = 20) List<@Size(max = 50) String> interests,
                           Boolean marketingConsent) {}

    @GetMapping
    MeResponse me(@AuthenticationPrincipal AuthenticatedUser principal) {
        User u = identity.load(principal.id());
        LearnerProfile p = identity.profile(u.getId());
        return new MeResponse(u.getId(), u.getEmail(), u.getDisplayName(), u.getAvatarUrl(), u.getPhone(), u.getLocale(), u.getTimeZone(),
                principal.roles(), principal.permissions(), p.getHeadline(), p.getInterests(), p.isMarketingConsent());
    }

    @PatchMapping
    MeResponse update(@AuthenticationPrincipal AuthenticatedUser principal, @Valid @RequestBody UpdateMeRequest req) {
        identity.updateMe(principal.id(), req);
        return me(principal);
    }

    /** Self-service account deletion (right to erasure). Financial records are retained in anonymized form. */
    @DeleteMapping
    ResponseEntity<Void> delete(@AuthenticationPrincipal AuthenticatedUser principal) {
        identity.deleteMe(principal.id());
        return ResponseEntity.noContent().build();
    }
}
