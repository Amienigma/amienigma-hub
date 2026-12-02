package com.amienigma.hub.repo;

import com.amienigma.hub.domain.WallPost;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WallPostRepository extends JpaRepository<WallPost, Long> {
    Page<WallPost> findByHiddenFalseOrderByCreatedAtDesc(Pageable p);
}
