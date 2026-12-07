package com.example.nodus.service;

import com.example.nodus.entity.User;
import com.example.nodus.exception.NotFoundException;
import com.example.nodus.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class CurrentUserService {

    private static final String DEFAULT_USER_NAME = "default_user";
    private static final String DEFAULT_USER_EMAIL = "default@nodus.local";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public CurrentUserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional
    public User resolveCurrentUser(Long userIdHeader) {
        if (userIdHeader != null) {
            return userRepository.findByIdAndDeletedAtIsNull(userIdHeader)
                    .orElseThrow(() -> new NotFoundException("User dengan id " + userIdHeader + " tidak ditemukan"));
        }
        return userRepository.findFirstByDeletedAtIsNullOrderByIdAsc()
                .orElseGet(this::createDefaultUserSafely);
    }

    @Transactional
    public User resolveCurrentUserForUpdate(Long userIdHeader) {
        User resolved = resolveCurrentUser(userIdHeader);
        return userRepository.findActiveByIdForUpdate(resolved.getId())
                .orElseThrow(() -> new NotFoundException("User dengan id " + resolved.getId() + " tidak ditemukan"));
    }

    private User createDefaultUserSafely() {
        User defaultUser = new User();
        defaultUser.setName(DEFAULT_USER_NAME);
        defaultUser.setEmail(DEFAULT_USER_EMAIL);
        defaultUser.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        try {
            return userRepository.saveAndFlush(defaultUser);
        } catch (DataIntegrityViolationException ex) {
            return userRepository.findByNameAndDeletedAtIsNull(DEFAULT_USER_NAME)
                    .or(() -> userRepository.findFirstByDeletedAtIsNullOrderByIdAsc())
                    .orElseThrow(() -> ex);
        }
    }
}
