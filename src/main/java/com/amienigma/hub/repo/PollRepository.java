package com.amienigma.hub.repo;

import com.amienigma.hub.domain.Poll;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PollRepository extends JpaRepository<Poll, Long> {
    List<Poll> findAllByOrderByCreatedAtDesc();
    List<Poll> findTop1ByClosedFalseOrderByCreatedAtDesc();
}
