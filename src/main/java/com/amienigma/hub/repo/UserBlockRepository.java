package com.amienigma.hub.repo;

import com.amienigma.hub.domain.UserBlock;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface UserBlockRepository extends JpaRepository<UserBlock, UserBlock.Key> {
    boolean existsByBlockerIdAndBlockedId(Long blockerId, Long blockedId);
    List<UserBlock> findByBlockerId(Long blockerId);
}
