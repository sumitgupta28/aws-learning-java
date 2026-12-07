package com.example.redissentinel.user.service;

import com.example.redissentinel.user.domain.User;
import com.example.redissentinel.user.dto.UserDtos;
import com.example.redissentinel.user.exception.DuplicateUserException;
import com.example.redissentinel.user.exception.UserNotFoundException;
import com.example.redissentinel.user.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Slf4j
@Service
public class UserService {
    private final UserRepository repository;
    private final UserCacheService cache;

    public UserService(UserRepository repository, UserCacheService cache) {
        this.repository = repository;
        this.cache = cache;
    }

    @Transactional
    public UserDtos.UserResponse create(UserDtos.CreateUserRequest request) {
        Optional<User> existing = repository.findByEmail(request.email());
        if (existing.isPresent()) {
            log.warn("PostgreSQL: create rejected because email already exists");
            throw new DuplicateUserException(request.email());
        }

        User user = repository.save(new User(request.name(), request.email()));
        log.debug("PostgreSQL: created user id={} email={}", user.getId(), user.getEmail());
        cache.put(user);
        return UserDtos.UserResponse.from(user, true);
    }

    @Transactional(readOnly = true)
    public UserDtos.UserResponse get(Long id) {
        Optional<User> cached = cache.get(id);
        if (cached.isPresent()) {
            log.debug("Source: Redis cache used for GET user id={}", id);
            return UserDtos.UserResponse.from(cached.get(), true);
        }

        log.debug("Source: Redis miss for GET user id={}; querying PostgreSQL", id);
        User user = repository.findById(id).orElseThrow(() -> new UserNotFoundException(id));
        log.debug("Source: PostgreSQL used for GET user id={}; refreshing Redis cache", id);
        cache.put(user);
        return UserDtos.UserResponse.from(user, false);
    }

    @Transactional
    public UserDtos.UserResponse update(Long id, UserDtos.UpdateUserRequest request) {
        User user = repository.findById(id).orElseThrow(() -> new UserNotFoundException(id));

        Optional<User> existing = repository.findByEmail(request.email());
        if (existing.isPresent() && !existing.get().getId().equals(id)) {
            throw new DuplicateUserException(request.email());
        }

        user.update(request.name(), request.email());
        User updated = repository.save(user);
        log.debug("PostgreSQL: updated user id={}; refreshing Redis cache", updated.getId());
        cache.put(updated);
        return UserDtos.UserResponse.from(updated, true);
    }

    @Transactional
    public void delete(Long id) {
        if (!repository.existsById(id)) {
            throw new UserNotFoundException(id);
        }
        repository.deleteById(id);
        log.debug("PostgreSQL: deleted user id={}; evicting Redis cache", id);
        cache.delete(id);
    }
}
