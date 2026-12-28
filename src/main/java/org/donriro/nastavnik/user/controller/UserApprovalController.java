package org.donriro.nastavnik.user.controller;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.mentorship.dto.AdminMentorshipProfileResponse;
import org.donriro.nastavnik.mentorship.service.AdminMentorshipProfileService;
import org.donriro.nastavnik.security.principal.CustomUserDetails;
import org.donriro.nastavnik.user.dto.request.ChangeUserRoleRequest;
import org.donriro.nastavnik.user.dto.response.AdminUserAuditLogResponse;
import org.donriro.nastavnik.user.dto.response.DuplicateUserGroupResponse;
import org.donriro.nastavnik.user.dto.response.RegistrationResponse;
import org.donriro.nastavnik.user.dto.response.UserProfileResponse;
import org.donriro.nastavnik.user.entity.User;
import org.donriro.nastavnik.user.role.RoleCode;
import org.donriro.nastavnik.user.service.UserApprovalService;
import org.donriro.nastavnik.user.status.AccountStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class UserApprovalController {
    private final UserApprovalService userApprovalService;
    private final AdminMentorshipProfileService adminMentorshipProfileService;

    @GetMapping
    public Page<RegistrationResponse> getUsers(
            @RequestParam(required = false) RoleCode role,
            @RequestParam(required = false) AccountStatus status,
            @RequestParam(required = false) Boolean blocked,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long msuId,
            @RequestParam(required = false) Long educationalOrganizationId,
            @RequestParam(defaultValue = "false") boolean passwordResetRequestsOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {

        if (page < 0) {
            throw new IllegalArgumentException("Номер страницы не может быть отрицательным.");
        }

        if (size < 1 || size > 100) {
            throw new IllegalArgumentException("Размер страницы должен быть от 1 до 100.");
        }

        CustomUserDetails principal = (CustomUserDetails) authentication.getPrincipal();
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "id"));

        return userApprovalService
                .getUsers(principal.getUser().getId(), role, status, blocked, search, msuId, educationalOrganizationId, passwordResetRequestsOnly, pageable)
                .map(user -> RegistrationResponse.from(
                        user,
                        userApprovalService.hasActivePasswordResetRequest(user.getId()),
                        principal.getUser().getRole().getCode() == RoleCode.REGION_ADMIN
                ));
    }

    @GetMapping("/duplicates")
    public Page<DuplicateUserGroupResponse> getDuplicateGroups(
            @RequestParam(required = false) RoleCode role,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long msuId,
            @RequestParam(required = false) Long educationalOrganizationId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @AuthenticationPrincipal CustomUserDetails principal) {

        if (page < 0) {
            throw new IllegalArgumentException("Номер страницы не может быть отрицательным.");
        }
        if (size < 1 || size > 50) {
            throw new IllegalArgumentException("Размер страницы должен быть от 1 до 50.");
        }

        Pageable pageable = PageRequest.of(page, size, Sort.unsorted());
        return userApprovalService.getDuplicateGroups(
                        principal.getUser().getId(), role, search, msuId, educationalOrganizationId, pageable
                )
                .map(group -> {
                    User first = group.get(0);
                    String fullName = String.join(" ",
                            first.getLastName(),
                            first.getFirstName(),
                            first.getMiddleName() == null ? "" : first.getMiddleName()
                    ).trim();
                    boolean highConfidence = group.stream().allMatch(candidate -> candidate.getBirthDate() != null)
                            && group.stream().map(User::getBirthDate).distinct().count() == 1;
                    List<RegistrationResponse> users = group.stream()
                            .map(candidate -> RegistrationResponse.from(
                                    candidate,
                                    userApprovalService.hasActivePasswordResetRequest(candidate.getId()),
                                    true
                            ))
                            .toList();
                    return new DuplicateUserGroupResponse(fullName, users, highConfidence);
                });
    }

    @PatchMapping("/{id}/approve")
    public ResponseEntity<RegistrationResponse> approve(@AuthenticationPrincipal CustomUserDetails principal, @PathVariable Long id) {
        User user = userApprovalService.approve(principal.getUser().getId(), id);
        return ResponseEntity.ok(RegistrationResponse.from(user));
    }

    @PatchMapping("/{id}/reject")
    public ResponseEntity<RegistrationResponse> reject(@AuthenticationPrincipal CustomUserDetails principal, @PathVariable Long id) {
        User user = userApprovalService.reject(principal.getUser().getId(), id);
        return ResponseEntity.ok(RegistrationResponse.from(user));
    }

    @PatchMapping("/{id}/restore-approval")
    public ResponseEntity<RegistrationResponse> restoreApproval(@AuthenticationPrincipal CustomUserDetails principal, @PathVariable Long id) {
        User user = userApprovalService.restoreApproval(principal.getUser().getId(), id);
        return ResponseEntity.ok(RegistrationResponse.from(user));
    }

    @PatchMapping("/{id}/role")
    public ResponseEntity<RegistrationResponse> changeRole(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable Long id,
            @RequestBody ChangeUserRoleRequest request) {
        User user = userApprovalService.changeUserRole(principal.getUser().getId(), id, request);
        return ResponseEntity.ok(RegistrationResponse.from(user));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteUser(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable Long id) {
        userApprovalService.deleteUser(principal.getUser().getId(), id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/block")
    public ResponseEntity<RegistrationResponse> block(@AuthenticationPrincipal CustomUserDetails principal, @PathVariable Long id) {
        User user = userApprovalService.blockUser(principal.getUser().getId(), id);
        return ResponseEntity.ok(RegistrationResponse.from(user));
    }

    @PatchMapping("/{id}/unblock")
    public ResponseEntity<RegistrationResponse> unblock(@AuthenticationPrincipal CustomUserDetails principal, @PathVariable Long id) {
        User user = userApprovalService.unblockUser(principal.getUser().getId(), id);
        return ResponseEntity.ok(RegistrationResponse.from(user));
    }

    @GetMapping("/{id}/profile")
    public ResponseEntity<UserProfileResponse> getUserProfile(@AuthenticationPrincipal CustomUserDetails principal, @PathVariable Long id) {
        return ResponseEntity.ok(userApprovalService.getUserProfile(principal.getUser().getId(), id));
    }

    @GetMapping("/{id}/mentorships")
    public ResponseEntity<List<AdminMentorshipProfileResponse>> getUserMentorships(@PathVariable Long id) {
        return ResponseEntity.ok(adminMentorshipProfileService.getUserMentorships(id));
    }

    @PostMapping("/{id}/reset-password")
    public ResponseEntity<Void> resetPassword(@AuthenticationPrincipal CustomUserDetails principal, @PathVariable Long id) {
        userApprovalService.resetPassword(principal.getUser().getId(), id);

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/audit-history")
    public ResponseEntity<List<AdminUserAuditLogResponse>> getUserAuditHistory(@AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable Long id) {
        return ResponseEntity.ok(userApprovalService.getUserAuditHistory(principal.getUser().getId(), id));
    }
}
