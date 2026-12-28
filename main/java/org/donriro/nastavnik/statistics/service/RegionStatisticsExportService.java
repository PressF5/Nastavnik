package org.donriro.nastavnik.statistics.service;

import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.donriro.nastavnik.mentorship.entity.Mentorship;
import org.donriro.nastavnik.mentorship.repository.MentorshipRepository;
import org.donriro.nastavnik.profile.value.entity.ProfileValue;
import org.donriro.nastavnik.profile.value.entity.ProfileValueOption;
import org.donriro.nastavnik.profile.value.repository.ProfileValueOptionRepository;
import org.donriro.nastavnik.profile.value.repository.ProfileValueRepository;
import org.donriro.nastavnik.user.entity.User;
import org.donriro.nastavnik.user.repository.UserRepository;
import org.donriro.nastavnik.user.role.RoleCode;
import org.donriro.nastavnik.user.status.AccountStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RegionStatisticsExportService {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final String[] PARTICIPANT_HEADERS = {
            "МСУ", "ФИО", "ОО", "Должность", "Предмет", "Роль", "С кем в паре", "Дата создания пары"
    };

    private final UserRepository userRepository;
    private final MentorshipRepository mentorshipRepository;
    private final ProfileValueRepository profileValueRepository;
    private final ProfileValueOptionRepository profileValueOptionRepository;

    public byte[] exportMentors(Long actorId) {
        User actor = getRegionAdmin(actorId);
        List<User> users = findUsers(actor, RoleCode.MENTOR);
        List<Mentorship> pairs = findPairs(actor);
        Map<Long, List<Mentorship>> pairsByUser = pairs.stream()
                .collect(Collectors.groupingBy(pair -> pair.getMentor().getId()));
        Map<Long, String> subjects = findSubjects(users);

        List<List<String>> rows = new ArrayList<>();
        for (User user : users) {
            List<Mentorship> userPairs = pairsByUser.getOrDefault(user.getId(), List.of());
            if (userPairs.isEmpty()) {
                rows.add(participantRow(user, subjects.get(user.getId()), "Наставник", null, true));
            } else {
                for (Mentorship pair : userPairs) {
                    rows.add(participantRow(user, subjects.get(user.getId()), "Наставник",
                            pair.getMentee(), false, pair.getCreatedAt()));
                }
            }
        }
        return createWorkbook("Наставники", PARTICIPANT_HEADERS, rows);
    }

    public byte[] exportMentees(Long actorId) {
        User actor = getRegionAdmin(actorId);
        List<User> users = findUsers(actor, RoleCode.MENTEE);
        List<Mentorship> pairs = findPairs(actor);
        Map<Long, List<Mentorship>> pairsByUser = pairs.stream()
                .collect(Collectors.groupingBy(pair -> pair.getMentee().getId()));
        Map<Long, String> subjects = findSubjects(users);

        List<List<String>> rows = new ArrayList<>();
        for (User user : users) {
            List<Mentorship> userPairs = pairsByUser.getOrDefault(user.getId(), List.of());
            if (userPairs.isEmpty()) {
                rows.add(participantRow(user, subjects.get(user.getId()), "Наставляемый", null, true));
            } else {
                for (Mentorship pair : userPairs) {
                    rows.add(participantRow(user, subjects.get(user.getId()), "Наставляемый",
                            pair.getMentor(), false, pair.getCreatedAt()));
                }
            }
        }
        return createWorkbook("Наставляемые", PARTICIPANT_HEADERS, rows);
    }

    public byte[] exportOoAdministrators(Long actorId) {
        User actor = getRegionAdmin(actorId);
        List<User> users = findUsers(actor, RoleCode.OO_ADMIN);
        List<List<String>> rows = users.stream()
                .map(user -> List.of(
                        msuName(user),
                        organizationName(user),
                        fullName(user)
                ))
                .toList();
        return createWorkbook("Администраторы ОО", new String[]{"МСУ", "ОО", "ФИО"}, rows);
    }

    public byte[] exportMsuAdministrators(Long actorId) {
        User actor = getRegionAdmin(actorId);
        List<User> users = findUsers(actor, RoleCode.MSU_ADMIN);
        List<List<String>> rows = users.stream()
                .map(user -> List.of(
                        msuName(user),
                        "",
                        fullName(user)
                ))
                .toList();
        return createWorkbook("Администраторы МСУ", new String[]{"МСУ", "ОО", "ФИО"}, rows);
    }

    private User getRegionAdmin(Long actorId) {
        User actor = userRepository.findByIdWithOrganizationContext(actorId)
                .orElseThrow(() -> new AccessDeniedException("Пользователь не найден."));
        if (actor.getRole() == null
                || actor.getRole().getCode() != RoleCode.REGION_ADMIN
                || actor.getAccountStatus() != AccountStatus.ACCEPTED
                || actor.isBlocked()
                || actor.getRegion() == null) {
            throw new AccessDeniedException("Выгрузки доступны только действующему администратору региона.");
        }
        return actor;
    }

    private List<User> findUsers(User actor, RoleCode role) {
        return userRepository.findAllByRegion_IdAndRole_CodeInOrderByLastNameAscFirstNameAscMiddleNameAsc(
                actor.getRegion().getId(), List.of(role));
    }

    private List<Mentorship> findPairs(User actor) {
        return mentorshipRepository.findAllForRegionStatistics(actor.getRegion().getId());
    }

    private Map<Long, String> findSubjects(List<User> users) {
        if (users.isEmpty()) {
            return Map.of();
        }
        List<Long> userIds = users.stream().map(User::getId).toList();
        List<ProfileValue> values = profileValueRepository.findAllByUser_IdIn(userIds);
        if (values.isEmpty()) {
            return Map.of();
        }

        Map<Long, List<ProfileValueOption>> optionsByValue = profileValueOptionRepository
                .findAllByProfileValue_IdIn(values.stream().map(ProfileValue::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(option -> option.getProfileValue().getId()));

        Map<Long, List<ProfileValue>> valuesByUser = values.stream()
                .collect(Collectors.groupingBy(value -> value.getUser().getId()));

        Map<Long, String> result = new HashMap<>();
        for (User user : users) {
            List<ProfileValue> userValues = valuesByUser.getOrDefault(user.getId(), List.of());
            ProfileValue subjectValue = userValues.stream()
                    .filter(value -> value.getProfileField().getName() != null
                            && value.getProfileField().getName().trim().equalsIgnoreCase("предмет"))
                    .findFirst()
                    .orElseGet(() -> userValues.stream()
                            .filter(value -> value.getProfileField().getName() != null
                                    && value.getProfileField().getName().toLowerCase(Locale.ROOT).contains("предмет"))
                            .findFirst()
                            .orElse(null));

            if (subjectValue == null) {
                continue;
            }

            List<String> selectedLabels = optionsByValue.getOrDefault(subjectValue.getId(), List.of())
                    .stream()
                    .map(option -> option.getProfileOption().getLabel())
                    .filter(Objects::nonNull)
                    .toList();

            String value = !selectedLabels.isEmpty()
                    ? String.join(", ", selectedLabels)
                    : firstNonBlank(
                            subjectValue.getValueText(),
                            subjectValue.getValueNumber() == null ? null : subjectValue.getValueNumber().toPlainString(),
                            subjectValue.getValueDate() == null ? null : subjectValue.getValueDate().format(DATE_FORMAT),
                            subjectValue.getValueBoolean() == null ? null : subjectValue.getValueBoolean().toString()
                    );
            if (value != null) {
                result.put(user.getId(), value);
            }
        }
        return result;
    }

    private List<String> participantRow(
            User user,
            String subject,
            String role,
            User partner,
            boolean emptyPair
    ) {
        return participantRow(user, subject, role, partner, emptyPair, null);
    }

    private List<String> participantRow(
            User user,
            String subject,
            String role,
            User partner,
            boolean emptyPair,
            java.time.Instant createdAt
    ) {
        return List.of(
                msuName(user),
                fullName(user),
                organizationName(user),
                nullToEmpty(user.getPosition()),
                nullToEmpty(subject),
                role,
                partner == null ? "" : fullName(partner),
                createdAt == null ? "" : DATE_FORMAT.format(createdAt.atZone(ZoneId.systemDefault()).toLocalDate())
        );
    }

    private String msuName(User user) {
        if (user.getMsu() != null && user.getMsu().getName() != null) {
            return user.getMsu().getName();
        }
        if (user.getEducationalOrganization() != null
                && user.getEducationalOrganization().getMsu() != null) {
            return nullToEmpty(user.getEducationalOrganization().getMsu().getName());
        }
        return "";
    }

    private String organizationName(User user) {
        return user.getEducationalOrganization() == null
                ? ""
                : nullToEmpty(user.getEducationalOrganization().getName());
    }

    private String fullName(User user) {
        return String.join(" ",
                nullToEmpty(user.getLastName()),
                nullToEmpty(user.getFirstName()),
                nullToEmpty(user.getMiddleName())
        ).trim().replaceAll("\\s+", " ");
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private byte[] createWorkbook(String sheetName, String[] headers, List<List<String>> rows) {
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(sheetName);
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.PALE_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row header = sheet.createRow(0);
            for (int column = 0; column < headers.length; column++) {
                Cell cell = header.createCell(column, CellType.STRING);
                cell.setCellValue(headers[column]);
                cell.setCellStyle(headerStyle);
            }

            for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
                Row row = sheet.createRow(rowIndex + 1);
                List<String> values = rows.get(rowIndex);
                for (int column = 0; column < headers.length; column++) {
                    row.createCell(column, CellType.STRING)
                            .setCellValue(column < values.size() ? nullToEmpty(values.get(column)) : "");
                }
            }

            sheet.createFreezePane(0, 1);
            if (!rows.isEmpty()) {
                sheet.setAutoFilter(new CellRangeAddress(0, rows.size(), 0, headers.length - 1));
            }
            for (int column = 0; column < headers.length; column++) {
                sheet.autoSizeColumn(column);
                if (sheet.getColumnWidth(column) > 14000) {
                    sheet.setColumnWidth(column, 14000);
                }
            }
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Не удалось сформировать Excel-файл.", exception);
        }
    }
}
