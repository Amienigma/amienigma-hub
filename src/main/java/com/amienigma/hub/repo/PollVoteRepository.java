package com.amienigma.hub.repo;

import com.amienigma.hub.domain.PollVote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;

public interface PollVoteRepository extends JpaRepository<PollVote, PollVote.Key> {
    Optional<PollVote> findByPollIdAndUserId(Long pollId, Long userId);

    @Query("select v.optionId, count(v) from PollVote v where v.pollId = ?1 group by v.optionId")
    List<Object[]> tally(Long pollId);
}
