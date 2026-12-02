package com.amienigma.hub.service;

import com.amienigma.hub.domain.Poll;
import com.amienigma.hub.domain.PollOption;
import com.amienigma.hub.domain.PollVote;
import com.amienigma.hub.domain.User;
import com.amienigma.hub.repo.PollOptionRepository;
import com.amienigma.hub.repo.PollRepository;
import com.amienigma.hub.repo.PollVoteRepository;
import com.amienigma.hub.security.HubPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.*;

@Service
public class PollService {
    private final PollRepository polls;
    private final PollOptionRepository options;
    private final PollVoteRepository votes;
    private final UserService userService;
    private final RateLimiter limiter;

    public PollService(PollRepository polls, PollOptionRepository options, PollVoteRepository votes,
                       UserService userService, RateLimiter limiter) {
        this.polls = polls; this.options = options; this.votes = votes; this.userService = userService; this.limiter = limiter;
    }

    public record OptionResult(PollOption option, long votes, int percent) {}
    public record PollView(Poll poll, List<OptionResult> results, long total, Long myOptionId) {
        public boolean voted() { return myOptionId != null; }
    }

    @Transactional(readOnly = true)
    public PollView view(Long pollId, HubPrincipal viewer) {
        Poll poll = polls.findById(pollId).orElseThrow(Errors.NotFound::new);
        Map<Long, Long> tally = new HashMap<>();
        for (Object[] row : votes.tally(pollId)) tally.put((Long) row[0], (Long) row[1]);
        long total = tally.values().stream().mapToLong(Long::longValue).sum();
        List<OptionResult> results = options.findByPollIdOrderByPositionAsc(pollId).stream().map(o -> {
            long n = tally.getOrDefault(o.id, 0L);
            return new OptionResult(o, n, total == 0 ? 0 : (int) Math.round(100.0 * n / total));
        }).toList();
        Long mine = viewer == null ? null : votes.findByPollIdAndUserId(pollId, viewer.getId()).map(v -> v.optionId).orElse(null);
        return new PollView(poll, results, total, mine);
    }

    @Transactional(readOnly = true)
    public List<PollView> all(HubPrincipal viewer) {
        return polls.findAllByOrderByCreatedAtDesc().stream().map(p -> view(p.id, viewer)).toList();
    }

    @Transactional(readOnly = true)
    public Optional<PollView> current(HubPrincipal viewer) {
        return polls.findTop1ByClosedFalseOrderByCreatedAtDesc().stream().findFirst().map(p -> view(p.id, viewer));
    }

    /** One vote per user per poll; voting again changes your vote. */
    @Transactional
    public void vote(HubPrincipal p, Long pollId, Long optionId) {
        User u = userService.require(p);
        Poll poll = polls.findById(pollId).orElseThrow(Errors.NotFound::new);
        if (poll.closed) throw new Errors.Invalid("This poll is closed.");
        limiter.check("vote:" + u.id, 20, Duration.ofMinutes(1));
        PollOption opt = options.findById(optionId == null ? -1L : optionId).orElseThrow(() -> new Errors.Invalid("Pick an option."));
        if (!opt.pollId.equals(poll.id)) throw new Errors.Invalid("Pick an option.");
        PollVote v = votes.findByPollIdAndUserId(poll.id, u.id).orElseGet(PollVote::new);
        v.pollId = poll.id; v.userId = u.id; v.optionId = opt.id;
        votes.save(v);
    }

    @Transactional
    public Poll create(HubPrincipal p, String question, List<String> labels) {
        User u = userService.require(p);
        if (!u.isMod()) throw new Errors.Forbidden("Moderators create polls.");
        question = Text.clean(question);
        if (question.length() < 3 || question.length() > 200) throw new Errors.Invalid("Question: 3–200 characters.");
        List<String> clean = labels == null ? List.of() : labels.stream().map(Text::clean).filter(s -> !s.isEmpty()).distinct().toList();
        if (clean.size() < 2 || clean.size() > 8) throw new Errors.Invalid("Give 2–8 options.");
        if (clean.stream().anyMatch(s -> s.length() > 100)) throw new Errors.Invalid("Options are 100 characters max.");
        Poll poll = new Poll();
        poll.question = question; poll.createdBy = u;
        poll = polls.save(poll);
        for (int i = 0; i < clean.size(); i++) {
            PollOption o = new PollOption();
            o.pollId = poll.id; o.label = clean.get(i); o.position = i;
            options.save(o);
        }
        return poll;
    }

    @Transactional
    public void setClosed(HubPrincipal p, Long pollId, boolean closed) {
        User u = userService.require(p);
        if (!u.isMod()) throw new Errors.Forbidden("Moderators only.");
        Poll poll = polls.findById(pollId).orElseThrow(Errors.NotFound::new);
        poll.closed = closed;
        polls.save(poll);
    }
}
