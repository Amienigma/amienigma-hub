package com.amienigma.hub.repo;

import com.amienigma.hub.domain.ForumPost;
import com.amienigma.hub.domain.ForumThread;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ForumPostRepository extends JpaRepository<ForumPost, Long> {
    @Query("select p from ForumPost p where p.thread = ?1 order by p.createdAt asc, p.id asc")
    Page<ForumPost> listThread(ForumThread t, Pageable p);

    long countByThread(ForumThread t);

    @Query("select count(p) from ForumPost p where p.thread = ?1 and p.id < ?2")
    long countBefore(ForumThread t, Long postId);
}
