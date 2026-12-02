package com.amienigma.hub.repo;

import com.amienigma.hub.domain.ForumCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ForumCategoryRepository extends JpaRepository<ForumCategory, Long> {
    List<ForumCategory> findAllByOrderByPositionAsc();
    Optional<ForumCategory> findBySlug(String slug);
}
