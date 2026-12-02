package com.amienigma.hub.repo;

import com.amienigma.hub.domain.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {
    @Query("select c from Conversation c where c.userA.id = ?1 and c.userB.id = ?2")
    Optional<Conversation> findPair(Long lowId, Long highId);

    @Query("select c from Conversation c where c.userA.id = ?1 or c.userB.id = ?1 order by c.lastMessageAt desc")
    List<Conversation> forUser(Long userId);
}
