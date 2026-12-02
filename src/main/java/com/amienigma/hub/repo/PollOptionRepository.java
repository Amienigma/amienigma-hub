package com.amienigma.hub.repo;

import com.amienigma.hub.domain.PollOption;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PollOptionRepository extends JpaRepository<PollOption, Long> {
    List<PollOption> findByPollIdOrderByPositionAsc(Long pollId);
}
