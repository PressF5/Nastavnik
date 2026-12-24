package org.donriro.nastavnik.user.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.user.entity.User;
import org.donriro.nastavnik.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PersonalDataConsentService {

    public static final String CURRENT_VERSION = "2026-12-24-v1";

    private final UserRepository userRepository;

    public ConsentStatus getStatus(Long userId) {
        User user = getUser(userId);
        boolean accepted = user.isPersonalDataConsentGiven()
                && CURRENT_VERSION.equals(user.getPersonalDataConsentVersion());
        return new ConsentStatus(!accepted, accepted ? user.getPersonalDataConsentAt() : null,
                accepted ? user.getPersonalDataConsentVersion() : CURRENT_VERSION);
    }

    @Transactional
    public ConsentStatus accept(Long userId) {
        User user = getUser(userId);
        if (!user.isPersonalDataConsentGiven()
                || !CURRENT_VERSION.equals(user.getPersonalDataConsentVersion())) {
            user.setPersonalDataConsentGiven(true);
            user.setPersonalDataConsentAt(Instant.now());
            user.setPersonalDataConsentVersion(CURRENT_VERSION);
            userRepository.save(user);
        }
        return getStatus(userId);
    }

    private User getUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Пользователь не найден."));
    }

    public record ConsentStatus(boolean required, Instant acceptedAt, String version) {
    }
}
