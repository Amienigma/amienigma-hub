package com.amienigma.hub.repo;

import com.amienigma.hub.domain.UserBookmark;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface UserBookmarkRepository extends JpaRepository<UserBookmark, UserBookmark.Key> {
    List<UserBookmark> findByUserIdOrderByCreatedAtDesc(Long userId);
    void deleteByUserIdAndTopicSlug(Long userId, String topicSlug);
}
