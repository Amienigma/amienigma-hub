package com.amienigma.hub.repo;

import com.amienigma.hub.domain.ImagoSubscriber;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImagoSubscriberRepository extends JpaRepository<ImagoSubscriber, Long> {
    boolean existsByEmail(String email);
}
