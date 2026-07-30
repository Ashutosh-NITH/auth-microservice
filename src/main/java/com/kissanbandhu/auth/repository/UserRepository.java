package com.kissanbandhu.auth.repository;

import com.kissanbandhu.auth.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User , Long> { // ( entity , primary key type)


     Optional<User> findByEmail(String email);
}
