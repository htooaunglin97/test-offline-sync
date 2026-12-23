package com.fieldsync.auth.infrastructure;

import java.util.Optional;
import java.util.UUID;

import com.fieldsync.auth.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, UUID> {

	Optional<User> findByEmailIgnoreCase(String email);

	boolean existsByEmailIgnoreCase(String email);

}
