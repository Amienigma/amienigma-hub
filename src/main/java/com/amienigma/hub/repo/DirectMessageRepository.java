package com.amienigma.hub.repo;

import com.amienigma.hub.domain.Conversation;
import com.amienigma.hub.domain.DirectMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import java.time.Instant;
import java.util.List;

public interface DirectMessageRepository extends JpaRepository<DirectMessage, Long> {
    @Query("select m from DirectMessage m where m.conversation = ?1 and m.id > ?2 order by m.id asc")
    List<DirectMessage> after(Conversation c, Long afterId);

    List<DirectMessage> findTop100ByConversationOrderByIdDesc(Conversation c);

    @Query("select count(m) from DirectMessage m where (m.conversation.userA.id = ?1 or m.conversation.userB.id = ?1) and m.sender.id <> ?1 and m.readAt is null")
    long unreadFor(Long userId);

    @Query("select count(m) from DirectMessage m where m.conversation = ?1 and m.sender.id <> ?2 and m.readAt is null")
    long unreadIn(Conversation c, Long userId);

    @Modifying
    @Query("update DirectMessage m set m.readAt = ?3 where m.conversation = ?1 and m.sender.id <> ?2 and m.readAt is null")
    int markRead(Conversation c, Long readerId, Instant at);
}
