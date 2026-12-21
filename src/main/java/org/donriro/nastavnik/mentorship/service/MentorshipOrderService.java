package org.donriro.nastavnik.mentorship.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.mentorship.entity.AcademicYear;
import org.donriro.nastavnik.mentorship.entity.Mentorship;
import org.donriro.nastavnik.mentorship.pdf.MentorshipOrderPdfGenerator;
import org.donriro.nastavnik.mentorship.repository.AcademicYearRepository;
import org.donriro.nastavnik.mentorship.repository.MentorshipRepository;
import org.donriro.nastavnik.mentorship.status.MentorshipStatus;
import org.donriro.nastavnik.security.principal.CustomUserDetails;
import org.donriro.nastavnik.user.entity.User;
import org.donriro.nastavnik.user.role.RoleCode;
import org.donriro.nastavnik.user.repository.UserRepository;
import org.donriro.nastavnik.user.status.AccountStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MentorshipOrderService {

    private final Clock clock;
    private final AcademicYearRepository academicYearRepository;
    private final MentorshipRepository mentorshipRepository;
    private final MentorshipOrderPdfGenerator pdfGenerator;
    private final UserRepository userRepository;

    public byte[] generateOrder(Long academicYearId) {
        User admin = getCurrentUser();
        if (admin.getRole() == null || admin.getRole().getCode() != RoleCode.OO_ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Формировать приказ может только администратор ОО.");
        }
        if (admin.isBlocked() || admin.getAccountStatus() != AccountStatus.ACCEPTED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Учётная запись должна быть подтверждена и не заблокирована.");
        }
        if (admin.getEducationalOrganization() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У администратора не указана образовательная организация.");
        }

        AcademicYear academicYear;
        if (academicYearId == null) {
            academicYear = academicYearRepository.findByDate(LocalDate.now(clock))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                            "На текущую дату не найден действующий учебный год."));
        } else {
            academicYear = academicYearRepository.findById(academicYearId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Учебный год не найден."));
        }

        List<Mentorship> pairs = mentorshipRepository.findAllForOrganization(
                        admin.getEducationalOrganization().getId(),
                        academicYear.getId(),
                        null,
                        "",
                        Pageable.unpaged())
                .getContent()
                .stream()
                .filter(pair -> pair.getStatus() == MentorshipStatus.ACCEPTED || pair.getStatus() == MentorshipStatus.ENDED)
                .toList();

        if (pairs.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "В выбранном учебном году нет сформированных наставнических пар для приказа.");
        }

        String curatorName = fullName(admin);
        return pdfGenerator.generate(
                admin.getEducationalOrganization().getName(),
                academicYear.getStartDate().getYear(),
                academicYear.getEndDate().getYear(),
                admin.getPosition(),
                curatorName,
                pairs);
    }

    private User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof CustomUserDetails details)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Необходимо авторизоваться.");
        }
        return userRepository.findById(details.getUser().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Пользователь не найден."));
    }

    private String fullName(User user) {
        return String.join(" ", List.of(user.getLastName(), user.getFirstName(),
                        user.getMiddleName() == null ? "" : user.getMiddleName())
                .stream().filter(value -> value != null && !value.isBlank()).toList());
    }
}