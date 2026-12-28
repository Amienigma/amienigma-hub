package com.amienigma.hub.repo;

import com.amienigma.hub.domain.ForumCategory;
import com.amienigma.hub.domain.ForumThread;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;

public interface ForumThreadRepository extends JpaRepository<ForumThread, Long> {
    @Query("select t from ForumThread t where t.category = ?1 and t.deleted = false order by t.pinned desc, t.lastPostAt desc")
    Page<ForumThread> listCategory(ForumCategory c, Pageable p);

    long countByCategoryAndDeletedFalse(ForumCategory c);

    List<ForumThread> findTop5ByDeletedFalseOrderByLastPostAtDesc();

    @Query("select t from ForumThread t join fetch t.category c where t.deleted = false and (lower(t.title) like lower(concat('%', ?1, '%')) or lower(c.name) like lower(concat('%', ?1, '%'))) order by t.lastPostAt desc")
    List<ForumThread> searchPublic(String query, Pageable p);
}
